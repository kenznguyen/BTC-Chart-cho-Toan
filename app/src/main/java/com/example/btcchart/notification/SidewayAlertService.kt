package com.example.btcchart.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.btcchart.chart.lwc.AlertMode
import com.example.btcchart.chart.lwc.analyzeBreaksAndRetests
import com.example.btcchart.chart.lwc.rsiSeries
import com.example.btcchart.data.CandleStreamEvent
import com.example.btcchart.data.ConnectionState
import com.example.btcchart.data.binance.AppCandleStreams
import com.example.btcchart.domain.BtcUsdt
import com.example.btcchart.domain.Timeframe
import com.example.btcchart.ui.loadIndicatorSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Keeps the Binance stream and the break/retest detector alive in the background.
 * The service is independent of the Activity/ViewModel so it survives when the UI goes away.
 * It monitors the chart timeframe passed by the UI (M1 when the OS restarts it without an Intent).
 */
class SidewayAlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Shared with the chart so the process keeps one Binance connection per stream.
    private val repository = AppCandleStreams
    private var job: Job? = null
    private var activeInterval: Timeframe? = null

    // Written from onStartCommand (main) and read by the monitor coroutine (IO).
    @Volatile private var alertMode = AlertMode.OFF
    @Volatile private var rsiLength = 14
    @Volatile private var stale = false
    @Volatile private var latestPrice: Double? = null
    @Volatile private var latestRsi: Double? = null
    @Volatile private var muteUntil = 0L
    private val alertGate = AlertGate()

    // Monitor notification throttle; touched only from the monitor coroutine (IO).
    private var lastMonitorAt = 0L
    private var lastMonitorStale = false
    private var lastMonitorMuted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SidewayAlertNotifier.createChannels(this)
        muteUntil = loadMuteUntil(this)
        loadIndicatorSettings(this).let {
            alertMode = it.alertMode
            rsiLength = it.rsiLength
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            SidewayAlertNotifier.MONITOR_ID,
            SidewayAlertNotifier.monitorNotification(
                this,
                latestPrice,
                latestRsi,
                stale,
                System.currentTimeMillis() < muteUntil,
            ),
            type,
        )
        val interval = Timeframe.fromExchangeInterval(intent?.getStringExtra(EXTRA_INTERVAL))
            ?: activeInterval
            ?: Timeframe.M1
        if (intent?.action == ACTION_MUTE_1H) {
            muteUntil = System.currentTimeMillis() + MUTE_DURATION_MS
            saveMuteUntil(this, muteUntil)
            refreshMonitor(force = true)
            return START_STICKY
        }
        intent?.getStringExtra(EXTRA_MODE)?.let { name ->
            runCatching { AlertMode.valueOf(name) }.getOrNull()?.let { alertMode = it }
        }
        rsiLength = loadIndicatorSettings(this).rsiLength
        if (job == null || activeInterval != interval) {
            job?.cancel()
            activeInterval = interval
            latestRsi = null // RSI from another interval would be misleading
            job = scope.launch { monitor(interval) }
        }
        return START_STICKY
    }

    private suspend fun monitor(interval: Timeframe) {
        while (true) {
            streamOnce(interval)
            // The stream only ends on a terminal error; keep retrying while the service lives.
            delay(RETRY_FOREVER_DELAY_MS)
        }
    }

    private suspend fun streamOnce(interval: Timeframe) {
        repository.observeCandles(
            BtcUsdt.EXCHANGE_SYMBOL,
            interval,
            BtcUsdt.historyLimit,
        ).collect { event ->
            if (event is CandleStreamEvent.Connection) {
                stale = when (event.state) {
                    ConnectionState.CONNECTED -> false
                    ConnectionState.LOADING -> stale // not a disconnect, just no data yet
                    else -> true
                }
                refreshMonitor()
                return@collect
            }
            if (event !is CandleStreamEvent.Candles || event.candles.isEmpty()) return@collect
            // Keep price/RSI fresh in the background and on the lock screen.
            val rsi = rsiSeries(event.candles, rsiLength).lastOrNull { it.isFinite() }
            val price = event.candles.last().close
            latestPrice = price
            latestRsi = rsi
            stale = false
            refreshMonitor()

            val analysis = analyzeBreaksAndRetests(event.candles)
            val mode = alertMode
            val candidates = when (mode) {
                AlertMode.BREAKOUT -> analysis.breakoutAlerts
                AlertMode.RETEST -> analysis.alerts
                AlertMode.BOTH -> analysis.breakoutAlerts + analysis.alerts
                AlertMode.OFF -> emptyList()
            }
            val fresh = alertGate.select(
                mode = mode,
                candidates = candidates,
                oldestOpenTime = event.candles.first().openTime,
                reference = event.candles.maxOf { it.openTime },
            )
            fresh.forEach { alert ->
                if (System.currentTimeMillis() < muteUntil) return@forEach
                val shownRsi = rsi ?: latestRsi
                SidewayAlertNotifier.notifyAlert(this, alert, shownRsi)
                appendAlertHistory(this, alert, shownRsi)
            }
        }
    }

    /** Rebuilds the monitor notification at most once per second unless its state just changed. */
    private fun refreshMonitor(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val muted = System.currentTimeMillis() < muteUntil
        if (!force && muted == lastMonitorMuted && stale == lastMonitorStale &&
            now - lastMonitorAt < MONITOR_MIN_INTERVAL_MS
        ) {
            return
        }
        lastMonitorAt = now
        lastMonitorStale = stale
        lastMonitorMuted = muted
        SidewayAlertNotifier.updateMonitor(this, latestPrice, latestRsi, stale, muted)
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_MUTE_1H = "com.example.btcchart.action.MUTE_1H"
        private const val EXTRA_INTERVAL = "interval"
        private const val EXTRA_MODE = "alert_mode"
        private const val MONITOR_MIN_INTERVAL_MS = 1_000L
        private const val RETRY_FOREVER_DELAY_MS = 30_000L
        private const val MUTE_DURATION_MS = 60 * 60 * 1000L

        internal fun start(context: Context, interval: Timeframe, mode: AlertMode) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SidewayAlertService::class.java)
                    .putExtra(EXTRA_INTERVAL, interval.exchangeInterval)
                    .putExtra(EXTRA_MODE, mode.name),
            )
        }
    }
}
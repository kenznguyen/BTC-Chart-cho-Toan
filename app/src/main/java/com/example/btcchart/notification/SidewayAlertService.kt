package com.example.btcchart.notification

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.btcchart.chart.lwc.AlertDirection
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
    private var alertMode = AlertMode.OFF
    private var rsiLength = 14
    private var stale = false
    private var latestPrice: Double? = null
    private var latestRsi: Double? = null
    private val announced = mutableSetOf<AlertKey>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SidewayAlertNotifier.createChannels(this)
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
            ),
            type,
        )
        val interval = Timeframe.fromExchangeInterval(intent?.getStringExtra(EXTRA_INTERVAL))
            ?: activeInterval
            ?: Timeframe.M1
        intent?.getStringExtra(EXTRA_MODE)?.let { name ->
            runCatching { AlertMode.valueOf(name) }.getOrNull()?.let { mode ->
                if (mode != alertMode) announced.clear() // re-seeded on the next snapshot
                alertMode = mode
            }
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
        var newestTime = -1L
        var initialized = false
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
                SidewayAlertNotifier.updateMonitor(this, latestPrice, latestRsi, stale)
                return@collect
            }
            if (event !is CandleStreamEvent.Candles || event.candles.isEmpty()) return@collect
            // Keep price/RSI fresh in the background and on the lock screen.
            val rsi = rsiSeries(event.candles, rsiLength).lastOrNull { it.isFinite() }
            val price = event.candles.last().close
            latestPrice = price
            latestRsi = rsi
            stale = false
            SidewayAlertNotifier.updateMonitor(this, price, rsi)

            val reference = event.candles.maxOf { it.openTime }
            if (!initialized || reference < newestTime) {
                // First load or reconnect after a gap: never replay history as alerts.
                announced.clear()
                initialized = true
            }
            newestTime = reference
            val analysis = analyzeBreaksAndRetests(event.candles)
            val candidates = when (alertMode) {
                AlertMode.BREAKOUT -> analysis.breakoutAlerts
                AlertMode.RETEST -> analysis.alerts
                AlertMode.BOTH -> analysis.breakoutAlerts + analysis.alerts
                AlertMode.OFF -> emptyList()
            }
            val keys = candidates.map { AlertKey(it.openTime, it.direction, it.isBreakout) }.toSet()
            // Forget keys older than the retained history, then mark older ones as history.
            announced.removeAll { it.openTime < event.candles.first().openTime }
            // The current candle may still alert later, so only older keys are history.
            announced += keys.filter { it.openTime < reference }
            if (alertMode == AlertMode.OFF) return@collect
            val fresh = candidates
                .filter { AlertKey(it.openTime, it.direction, it.isBreakout) !in announced }
                .sortedBy { it.openTime }
            fresh.forEach { alert ->
                SidewayAlertNotifier.notifyAlert(this, alert, rsi ?: latestRsi)
                announced += AlertKey(alert.openTime, alert.direction, alert.isBreakout)
            }
        }
    }

    private data class AlertKey(
        val openTime: Long,
        val direction: AlertDirection,
        val isBreakout: Boolean,
    )

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_INTERVAL = "interval"
        private const val EXTRA_MODE = "alert_mode"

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
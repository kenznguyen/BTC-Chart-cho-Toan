package com.example.btcchart.data.binance

import com.example.btcchart.data.CandleRepository
import com.example.btcchart.data.CandleStreamEvent
import com.example.btcchart.domain.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.shareIn
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * One upstream connection per symbol/interval/limit. Subscribers share it instead of each
 * opening its own REST request and WebSocket. Every event carries a full snapshot, so a late
 * subscriber catches up on the next tick.
 */
internal class SharedCandleStreams(
    private val repository: CandleRepository,
    private val scope: CoroutineScope,
) : CandleRepository {
    private val streams = mutableMapOf<String, Flow<CandleStreamEvent>>()

    override fun observeCandles(
        symbol: String,
        interval: Timeframe,
        historyLimit: Int,
    ): Flow<CandleStreamEvent> {
        val key = "$symbol|${interval.exchangeInterval}|$historyLimit"
        return synchronized(streams) {
            streams.getOrPut(key) {
                repository.observeCandles(symbol, interval, historyLimit)
                    .onCompletion { cause ->
                        // A completed upstream leaves a permanently closed SharedFlow in this map.
                        // Evict it so the next subscriber gets a fresh connection. Cancellation
                        // (no subscribers left) is not a completion and keeps the entry.
                        if (cause == null) {
                            synchronized(streams) { streams.remove(key) }
                        }
                    }
                    .buffer(64, BufferOverflow.DROP_OLDEST)
                    .shareIn(
                        scope = scope,
                        started = SharingStarted.WhileSubscribed(5_000),
                        replay = 0,
                    )
            }
        }
    }
}

/** Process-wide instance used by the chart and the alert service. */
internal object AppCandleStreams : CandleRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val delegate: SharedCandleStreams by lazy {
        SharedCandleStreams(
            repository = BinanceFuturesCandleRepository(
                // OkHttp disables read timeouts for WebSocket readers; ping keeps silent
                // half-open sockets detectable so a dead connection surfaces as onFailure.
                OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build(),
            ),
            scope = scope,
        )
    }

    override fun observeCandles(
        symbol: String,
        interval: Timeframe,
        historyLimit: Int,
    ): Flow<CandleStreamEvent> = delegate.observeCandles(symbol, interval, historyLimit)
}

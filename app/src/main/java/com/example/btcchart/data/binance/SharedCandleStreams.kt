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
import kotlinx.coroutines.flow.shareIn
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * One Binance connection per symbol/interval/limit for the whole process. The chart and the
 * alert service share it instead of each opening its own REST request and WebSocket.
 * Every event carries a full snapshot, so a late subscriber catches up on the next tick.
 */
internal object SharedCandleStreams : CandleRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // OkHttp disables read timeouts for WebSocket readers; ping keeps silent half-open
    // sockets detectable so a dead connection surfaces as onFailure.
    private val repository by lazy {
        BinanceFuturesCandleRepository(
            OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build(),
        )
    }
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

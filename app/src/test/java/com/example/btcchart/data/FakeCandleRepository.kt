package com.example.btcchart.data

import com.example.btcchart.domain.Timeframe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Test-only [CandleRepository]. Records calls and can either emit into a shared flow or
 * delegate to a per-call flow supplied by the test. No production data or network.
 */
class FakeCandleRepository : CandleRepository {
    data class Call(val symbol: String, val interval: Timeframe, val historyLimit: Int)

    private val _events = MutableSharedFlow<CandleStreamEvent>(extraBufferCapacity = 128)

    val events: Flow<CandleStreamEvent> = _events.asSharedFlow()
    val calls = mutableListOf<Call>()
    var onObserve: ((String, Timeframe, Int) -> Flow<CandleStreamEvent>)? = null

    override fun observeCandles(
        symbol: String,
        interval: Timeframe,
        historyLimit: Int,
    ): Flow<CandleStreamEvent> {
        calls += Call(symbol, interval, historyLimit)
        return onObserve?.invoke(symbol, interval, historyLimit) ?: events
    }

    fun emit(event: CandleStreamEvent) {
        _events.tryEmit(event)
    }
}

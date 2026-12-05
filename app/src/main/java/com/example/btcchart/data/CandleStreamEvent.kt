package com.example.btcchart.data

import com.example.btcchart.domain.Candle

/** One event from a candle stream. No UI/Vico types cross this boundary. */
sealed interface CandleStreamEvent {
    /** Immutable full snapshot, emitted for history and after snapshot changes. */
    data class Candles(val candles: List<Candle>) : CandleStreamEvent

    /** Effective (already merged) current candle after a live kline. */
    data class CandleUpdate(val candle: Candle) : CandleStreamEvent

    data class Connection(val state: ConnectionState) : CandleStreamEvent

    /** Transport/parse failure reported to the collector; never thrown at it. */
    data class Error(val message: String, val retryable: Boolean) : CandleStreamEvent
}

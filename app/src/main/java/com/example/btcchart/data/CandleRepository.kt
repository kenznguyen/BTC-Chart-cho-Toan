package com.example.btcchart.data

import com.example.btcchart.domain.Timeframe
import kotlinx.coroutines.flow.Flow

/** History plus live klines for one exchange symbol and timeframe. */
fun interface CandleRepository {
    fun observeCandles(
        symbol: String,
        interval: Timeframe,
        historyLimit: Int,
    ): Flow<CandleStreamEvent>
}

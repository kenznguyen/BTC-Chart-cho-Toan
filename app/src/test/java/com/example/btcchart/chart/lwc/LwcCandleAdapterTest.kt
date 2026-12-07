package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LwcCandleAdapterTest {
    @Test
    fun ordersAndDedupesCandles() {
        val candles = listOf(
            candle(2_000, 10.0, 12.0, 9.0, 11.0),
            candle(1_000, 8.0, 9.0, 7.0, 8.5),
            candle(1_000, 8.0, 9.5, 7.5, 9.0),
        )
        val lwc = toLwcCandles(candles)
        assertEquals(listOf(1_000L, 2_000L), lwc.map { it.time })
        assertEquals(9.0, lwc[0].close, 0.0)
    }

    @Test
    fun validCandlesKeepsOrderAndDropsNonFinite() {
        val candles = listOf(
            candle(1_000, 8.0, 9.0, 7.0, Double.NaN),
            candle(2_000, 8.0, 9.0, 7.0, 8.0),
        )
        assertEquals(listOf(2_000L), validCandles(candles).map { it.openTime })
    }

    @Test
    fun emptyAndNonFinite() {
        assertNull(latestClose(emptyList()))
        val candles = listOf(
            candle(1_000, 8.0, 9.0, 7.0, Double.NaN),
            candle(2_000, 8.0, 9.0, 7.0, 8.0),
        )
        assertEquals(1, toLwcCandles(candles).size)
        assertEquals(8.0, latestClose(candles)!!, 0.0)
    }

    private fun candle(
        openTime: Long,
        open: Double,
        high: Double,
        low: Double,
        close: Double,
    ): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = openTime + 59_999,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = 1.0,
        isClosed = false,
    )
}
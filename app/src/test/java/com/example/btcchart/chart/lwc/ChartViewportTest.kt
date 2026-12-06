package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartViewportTest {
    @Test
    fun initialRangeShowsLatest500() {
        assertEquals(0 until 500, initialRange(500))
        assertEquals(100 until 600, initialRange(600))
        assertEquals(0 until 10, initialRange(10))
        assertEquals(IntRange.EMPTY, initialRange(0))
    }

    @Test
    fun followOnlyWhenPinnedAtEdge() {
        assertTrue(shouldFollowLatest(100.0, 100.0, true))
        assertFalse(shouldFollowLatest(90.0, 100.0, true))
        assertFalse(shouldFollowLatest(100.0, 100.0, false))
    }

    @Test
    fun candleAtTimeMatchesOpenTime() {
        val candles = listOf(candle(1_000), candle(2_000))
        assertEquals(2_000L, candleAtTime(candles, 2_000)?.openTime)
        assertNull(candleAtTime(candles, 3_000))
    }

    private fun candle(openTime: Long): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = openTime + 59_999,
        open = 1.0,
        high = 2.0,
        low = 0.5,
        close = 1.5,
        volume = 1.0,
        isClosed = false,
    )
}
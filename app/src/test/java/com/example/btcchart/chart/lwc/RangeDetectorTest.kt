package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RangeDetectorTest {
    @Test
    fun pivotHighAndLowAreConfirmedAfterLookback() {
        val candles = listOf(101.0, 101.0, 110.0, 101.0, 101.0).mapIndexed { i, h ->
            candle(i.toLong(), high = h, low = 99.0)
        }
        assertEquals(110.0, pivotHighAt(candles, 4, 2)!!, 0.0)
        assertEquals(null, pivotHighAt(candles, 3, 2))
    }

    @Test
    fun upRangeConfirmsAndRetestAlerts() {
        val bars = listOf(
            bar(0, 100.0, pivotHigh = 110.0),
            bar(1, 100.0),
            bar(2, 100.0, pivotLow = 90.0),
            bar(3, 103.0, high = 105.0, low = 101.0),
            bar(4, 101.0, high = 102.0, low = 99.0),
            bar(5, 120.0, high = 121.0, low = 119.0),
            bar(6, 111.0, high = 112.0, low = 110.0),
        )
        val result = runRangeStateMachine(bars)
        assertEquals(110.0, result.upper[4], 0.0)
        assertEquals(90.0, result.lower[4], 0.0)
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.UP, result.alerts.single().direction)
        assertEquals(6000L, result.alerts.single().openTime)
    }

    @Test
    fun downRangeConfirmsAndRetestAlerts() {
        val bars = listOf(
            bar(0, 100.0, pivotLow = 90.0),
            bar(1, 100.0),
            bar(2, 100.0, pivotHigh = 110.0),
            bar(3, 97.0, high = 98.0, low = 95.0),
            bar(4, 100.0, high = 101.0, low = 99.0),
            bar(5, 80.0, high = 81.0, low = 79.0),
            bar(6, 89.0, high = 90.0, low = 88.0),
        )
        val result = runRangeStateMachine(bars)
        assertEquals(110.0, result.upper[4], 0.0)
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.DOWN, result.alerts.single().direction)
    }

    @Test
    fun returningInsideCancelsRetest() {
        val bars = listOf(
            bar(0, 100.0, pivotHigh = 110.0),
            bar(1, 100.0),
            bar(2, 100.0, pivotLow = 90.0),
            bar(3, 103.0, high = 105.0, low = 101.0),
            bar(4, 101.0, high = 102.0, low = 99.0),
            bar(5, 120.0, high = 121.0, low = 119.0),
            bar(6, 105.0, high = 106.0, low = 104.0),
            bar(7, 111.0, high = 112.0, low = 110.0),
        )
        val result = runRangeStateMachine(bars)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun candidateTimeoutClearsWithoutDrawing() {
        val bars = listOf(bar(0, 100.0, pivotHigh = 110.0)) +
            (1..76).map { bar(it, 100.0) }
        val result = runRangeStateMachine(bars)
        assertTrue(result.upper.all { it.isNaN() })
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun analyzeRangesBuildsBarsFromCandles() {
        val candles = (0..10).map { i ->
            candle(i.toLong(), high = 100.0 + i, low = 99.0 - i, close = 100.0)
        }
        val result = analyzeRanges(candles, RangeConfig(pivotLength = 2))
        assertEquals(candles.size, result.upper.size)
    }

    private fun candle(
        openTime: Long,
        high: Double = 101.0,
        low: Double = 99.0,
        close: Double = 100.0,
    ): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = openTime + 59_999,
        open = close,
        high = high,
        low = low,
        close = close,
        volume = 1.0,
        isClosed = true,
    )

    private fun bar(
        index: Int,
        close: Double,
        high: Double = close + 1.0,
        low: Double = close - 1.0,
        pivotHigh: Double? = null,
        pivotLow: Double? = null,
    ): RangeBar = RangeBar(
        index = index,
        open = close,
        high = high,
        low = low,
        close = close,
        openTime = index * 1000L,
        pivotHigh = pivotHigh,
        pivotLow = pivotLow,
        pivotBar = index,
    )
}
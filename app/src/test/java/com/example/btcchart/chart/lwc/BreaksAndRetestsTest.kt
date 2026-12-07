package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BreaksAndRetestsTest {
    private val config = RetestConfig(lookback = 2, barsSinceBreakout = 2, retestValidBars = 2)

    @Test
    fun pivotLowOpensSupportBoxAtConfirmation() {
        val result = analyzeBreaksAndRetests(supportCandles(), config)
        assertTrue(result.supportTop[1].isNaN())
        assertTrue(result.supportTop[2].isNaN()) // pivot bar stays empty so LWC breaks the line
        assertEquals(100.0, result.supportTop[4], 0.0)
        assertEquals(90.0, result.supportBottom[4], 0.0)
    }

    @Test
    fun supportBreakoutThenConfirmedRetestAlertsOnce() {
        val candles = supportCandles() + listOf(
            c(5, high = 102.0, low = 84.0, close = 85.0),
            c(6, high = 88.0, low = 83.0, close = 84.0),
            c(7, high = 88.0, low = 82.0, close = 84.0),
            c(8, high = 95.0, low = 80.0, close = 95.0),
            c(9, high = 90.0, low = 77.0, close = 78.0),
            c(10, high = 90.0, low = 70.0, close = 70.0),
            c(11, high = 90.0, low = 68.0, close = 68.0),
        )
        val result = analyzeBreaksAndRetests(candles, config)
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.DOWN, result.alerts.single().direction)
        assertEquals(9_000L, result.alerts.single().openTime)
        assertEquals(78.0, result.alerts.single().price, 0.0)
    }

    @Test
    fun breakoutWithoutRetestDoesNotAlert() {
        val candles = supportCandles() + (5..11).map { c(it, high = 88.0, low = 84.0, close = 84.0) }
        val result = analyzeBreaksAndRetests(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun retestAfterLimiterExpiresDoesNotAlert() {
        val candles = supportCandles() + listOf(
            c(5, high = 102.0, low = 84.0, close = 85.0),
            c(6, high = 88.0, low = 83.0, close = 84.0),
            c(7, high = 88.0, low = 82.0, close = 84.0),
            c(8, high = 95.0, low = 80.0, close = 95.0),
            c(9, high = 90.0, low = 79.0, close = 88.0),
            c(10, high = 90.0, low = 78.0, close = 88.0),
            c(11, high = 90.0, low = 77.0, close = 78.0),
        )
        val result = analyzeBreaksAndRetests(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun resistanceBreakoutThenConfirmedRetestAlertsUp() {
        val candles = resistanceCandles() + listOf(
            c(5, high = 116.0, low = 112.0, close = 115.0),
            c(6, high = 117.0, low = 111.0, close = 115.0),
            c(7, high = 118.0, low = 110.0, close = 115.0),
            c(8, high = 116.0, low = 105.0, close = 115.0),
            c(9, high = 119.0, low = 105.0, close = 117.0),
            c(10, high = 119.0, low = 104.0, close = 117.0),
        )
        val result = analyzeBreaksAndRetests(candles, config)
        assertTrue(result.resistanceTop[2].isNaN())
        assertEquals(110.0, result.resistanceTop[4], 0.0)
        assertEquals(100.0, result.resistanceBottom[4], 0.0)
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.UP, result.alerts.single().direction)
        assertEquals(9_000L, result.alerts.single().openTime)
        assertEquals(117.0, result.alerts.single().price, 0.0)
    }

    @Test
    fun retestDoesNotConfirmWhenConditionIsAlreadyFalse() {
        val candles = supportCandles() + listOf(
            c(5, high = 102.0, low = 84.0, close = 85.0),
            c(6, high = 88.0, low = 83.0, close = 84.0),
            c(7, high = 88.0, low = 82.0, close = 84.0),
            c(8, high = 95.0, low = 80.0, close = 95.0),
            c(9, high = 89.0, low = 70.0, close = 70.0),
        )
        val result = analyzeBreaksAndRetests(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun breakoutAlertsAreReportedSeparately() {
        val candles = supportCandles() +
            c(5, high = 102.0, low = 84.0, close = 85.0) +
            (6..10).map { c(it, high = 88.0, low = 83.0, close = 84.0) }
        val result = analyzeBreaksAndRetests(candles, config)
        assertEquals(1, result.breakoutAlerts.size)
        assertTrue(result.breakoutAlerts.single().isBreakout)
        assertEquals(AlertDirection.DOWN, result.breakoutAlerts.single().direction)
        assertEquals(5_000L, result.breakoutAlerts.single().openTime)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun deeperRetestRearmsTheLimiter() {
        val candles = supportCandles() + listOf(
            c(5, high = 102.0, low = 84.0, close = 85.0),
            c(6, high = 88.0, low = 83.0, close = 84.0),
            c(7, high = 88.0, low = 82.0, close = 84.0),
            c(8, high = 95.0, low = 80.0, close = 95.0),
            c(9, high = 97.0, low = 75.0, close = 90.0),
            c(10, high = 97.0, low = 74.0, close = 74.0),
        )
        val result = analyzeBreaksAndRetests(candles, config)
        assertEquals(1, result.alerts.size)
        assertEquals(10_000L, result.alerts.single().openTime)
    }

    private fun supportCandles(): List<Candle> = listOf(
        c(0, high = 102.0, low = 100.0, close = 100.0),
        c(1, high = 102.0, low = 100.0, close = 100.0),
        c(2, high = 101.0, low = 90.0, close = 100.0),
        c(3, high = 102.0, low = 100.0, close = 100.0),
        c(4, high = 102.0, low = 100.0, close = 100.0),
    )

    private fun resistanceCandles(): List<Candle> = listOf(
        c(0, high = 100.0, low = 90.0, close = 100.0),
        c(1, high = 100.0, low = 90.0, close = 100.0),
        c(2, high = 110.0, low = 90.0, close = 100.0),
        c(3, high = 100.0, low = 90.0, close = 100.0),
        c(4, high = 100.0, low = 90.0, close = 100.0),
    )

    private fun c(
        index: Int,
        high: Double,
        low: Double,
        close: Double,
    ): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = index * 1000L,
        closeTime = index * 1000L + 59_999,
        open = close,
        high = high,
        low = low,
        close = close,
        volume = 1.0,
        isClosed = true,
    )
}

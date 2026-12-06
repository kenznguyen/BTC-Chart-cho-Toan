package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SidewayAlertTest {
    @Test
    fun upBreakoutThenRetestAlertsOnce() {
        val candles = listOf(
            c(1, close = 100.0, low = 99.0, high = 101.0),
            c(2, close = 105.0, low = 104.0, high = 106.0), // breakout up
            c(3, close = 104.5, low = 101.0, high = 105.0), // retest touches 101
            c(4, close = 104.0, low = 100.5, high = 105.0), // would retest again: no duplicate
        )
        val alerts = detectSidewayRetests(candles, pacLow = List(4) { 95.0 }, pacHigh = List(4) { 101.0 })
        assertEquals(1, alerts.size)
        assertEquals(AlertDirection.UP, alerts.single().direction)
        assertEquals(3L, alerts.single().openTime)
    }

    @Test
    fun downBreakoutThenRetest() {
        val candles = listOf(
            c(1, close = 100.0, low = 99.0, high = 101.0),
            c(2, close = 95.0, low = 94.0, high = 96.0), // breakout down
            c(3, close = 96.0, low = 95.0, high = 101.0), // retest of 99
        )
        val alerts = detectSidewayRetests(candles, pacLow = List(3) { 99.0 }, pacHigh = List(3) { 101.0 })
        assertEquals(1, alerts.size)
        assertEquals(AlertDirection.DOWN, alerts.single().direction)
    }

    @Test
    fun returningInsideCancelsTheSetup() {
        val candles = listOf(
            c(1, close = 100.0),
            c(2, close = 105.0), // breakout
            c(3, close = 100.5), // back inside
            c(4, close = 104.0, low = 100.0), // touches but setup already cancelled
        )
        val alerts = detectSidewayRetests(candles, pacLow = List(4) { 95.0 }, pacHigh = List(4) { 101.0 })
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun windowExpiryCancelsTheSetup() {
        val candles = listOf(
            c(1, close = 100.0),
            c(2, close = 105.0),
        ) + (3..10).map { c(it.toLong(), close = 104.0) } +
            c(11, close = 104.0, low = 100.0)
        val alerts = detectSidewayRetests(
            candles,
            pacLow = List(candles.size) { 95.0 },
            pacHigh = List(candles.size) { 101.0 },
            retestWindowBars = 3,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun noAlertWithoutAPriorInZoneCandle() {
        val candles = listOf(c(1, close = 110.0), c(2, close = 104.0, low = 100.0))
        val alerts = detectSidewayRetests(candles, pacLow = List(2) { 95.0 }, pacHigh = List(2) { 101.0 })
        assertTrue(alerts.isEmpty())
    }

    private fun c(
        openTime: Long,
        close: Double,
        low: Double = close - 1.0,
        high: Double = close + 1.0,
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
        isClosed = false,
    )
}
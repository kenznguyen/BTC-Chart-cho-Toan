package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SidewayAlertTest {
    private val lookback = 4
    private val window = 5L

    @Test
    fun narrowRangeDrawsZone() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0, low = 99.5, high = 100.5) }
        val result = analyzeSideway(candles, lookback = lookback, rangeRatio = 0.02, retestWindowBars = window.toInt())
        assertTrue(result.upper.last().isFinite())
        assertTrue(result.lower.last().isFinite())
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun wideRangeDrawsNothing() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0 + it * 10, low = 99.0, high = 101.0 + it * 10) }
        val result = analyzeSideway(candles, lookback = lookback, rangeRatio = 0.02, retestWindowBars = window.toInt())
        assertTrue(result.upper.all { it.isNaN() })
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun upBreakoutThenRetestAlertsOnce() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0, low = 99.5, high = 100.5) } +
            c(10, close = 103.0, low = 102.0, high = 104.0) +
            c(11, close = 101.2, low = 100.4, high = 101.5) +
            c(12, close = 101.0, low = 100.2, high = 101.2)
        val result = analyzeSideway(candles, lookback = lookback, rangeRatio = 0.02, retestWindowBars = window.toInt())
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.UP, result.alerts.single().direction)
        assertEquals(11L, result.alerts.single().openTime)
    }

    @Test
    fun downBreakoutThenRetest() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0, low = 99.5, high = 100.5) } +
            c(10, close = 97.0, low = 96.0, high = 98.0) +
            c(11, close = 98.8, low = 98.2, high = 99.6)
        val result = analyzeSideway(candles, lookback = lookback, rangeRatio = 0.02, retestWindowBars = window.toInt())
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.DOWN, result.alerts.single().direction)
    }

    @Test
    fun returningInsideCancels() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0, low = 99.5, high = 100.5) } +
            c(10, close = 103.0, low = 102.0, high = 104.0) +
            c(11, close = 100.0, low = 99.8, high = 100.2) +
            c(12, close = 101.2, low = 100.4, high = 101.5)
        val result = analyzeSideway(candles, lookback = lookback, rangeRatio = 0.02, retestWindowBars = window.toInt())
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun windowExpiryCancels() {
        val candles = (1..lookback).map { c(it.toLong(), close = 100.0, low = 99.5, high = 100.5) } +
            c(10, close = 103.0, low = 102.0, high = 104.0) +
            (11..20).map { c(it.toLong(), close = 103.0, low = 102.0, high = 104.0) } +
            c(21, close = 101.2, low = 100.4, high = 101.5)
        val result = analyzeSideway(
            candles,
            lookback = lookback,
            rangeRatio = 0.02,
            retestWindowBars = window.toInt(),
        )
        assertTrue(result.alerts.isEmpty())
    }

    private fun c(
        openTime: Long,
        close: Double,
        low: Double = close - 0.5,
        high: Double = close + 0.5,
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
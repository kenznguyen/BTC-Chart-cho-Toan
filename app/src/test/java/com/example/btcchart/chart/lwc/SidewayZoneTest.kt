package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SidewayZoneTest {
    private val config = SidewayZoneConfig(boxBars = 20, atrLength = 14, volumeSmaLength = 20)

    @Test
    fun atrBoxWithTouchesFormsZone() {
        val candles = flat(25)
        val result = analyzeSidewayZone(candles, config)
        assertTrue(result.upper[24].isFinite())
        assertTrue(result.lower[24].isFinite())
        assertEquals(101.0, result.upper[24], 0.0)
        assertEquals(99.0, result.lower[24], 0.0)
    }

    @Test
    fun wideBoxIsNotSideway() {
        val candles = (0 until 25).map { i ->
            when (i) {
                10 -> c(i.toLong(), open = 100.0, high = 120.0, low = 99.5, close = 100.0)
                15 -> c(i.toLong(), open = 100.0, high = 100.5, low = 80.0, close = 100.0)
                else -> c(i.toLong(), open = 100.0, high = 100.5, low = 99.5, close = 100.0)
            }
        }
        val result = analyzeSidewayZone(candles, config)
        assertTrue(result.upper.all { it.isNaN() })
    }

    @Test
    fun touchesBothEdgesRequiresTwoPerSide() {
        val window = (0 until 20).map { i ->
            c(
                i.toLong(),
                open = 100.0,
                high = if (i == 0) 101.0 else 100.0,
                low = if (i == 1) 99.0 else 100.0,
                close = 100.0,
            )
        }
        assertFalse(touchesBothEdges(window, 101.0, 99.0, 0.0, 2))
        val withSecondTouches = window +
            c(20, open = 100.0, high = 101.0, low = 99.0, close = 100.0)
        assertTrue(touchesBothEdges(withSecondTouches, 101.0, 99.0, 0.0, 2))
    }

    @Test
    fun validBreakoutAndRetestAlerts() {
        val candles = flat(25) + breakout(volume = 4.0) + retest(volume = 0.5)
        val result = analyzeSidewayZone(candles, config)
        assertEquals(1, result.alerts.size)
        assertEquals(AlertDirection.UP, result.alerts.single().direction)
    }

    @Test
    fun retestOnHigherVolumeDoesNotAlert() {
        val candles = flat(25) + breakout(volume = 4.0) + retest(volume = 5.0)
        val result = analyzeSidewayZone(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun weakBreakoutBodyDoesNotArm() {
        val candles = flat(25) +
            c(25, open = 101.8, high = 102.2, low = 99.5, close = 102.0, volume = 4.0) +
            retest(volume = 0.5)
        val result = analyzeSidewayZone(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun retestAfterWindowExpiresDoesNotAlert() {
        val stayAbove = (26..35).map { c(it.toLong(), open = 101.5, high = 102.0, low = 101.2, close = 101.6) }
        val candles = flat(25) + breakout(volume = 4.0) + stayAbove + retest(volume = 0.5)
        val result = analyzeSidewayZone(candles, config)
        assertTrue(result.alerts.isEmpty())
    }

    @Test
    fun zoneBoundariesAreFrozenAfterStart() {
        val candles = flat(25) +
            (25..30).map { c(it.toLong(), open = 100.0, high = 100.8, low = 99.2, close = 100.0) }
        val result = analyzeSidewayZone(candles, config)
        assertEquals(101.0, result.upper[30], 0.0)
        assertEquals(99.0, result.lower[30], 0.0)
    }

    @Test
    fun newZoneStartsAfterPreviousAlert() {
        val candles = flat(25) + breakout(volume = 4.0) + retest(volume = 0.5) + flat(30)
        val result = analyzeSidewayZone(candles, config)
        assertTrue(finiteRuns(result.upper) >= 2)
    }

    private fun finiteRuns(values: List<Double>): Int {
        var runs = 0
        var inside = false
        values.forEach { value ->
            val finite = value.isFinite()
            if (finite && !inside) runs++
            inside = finite
        }
        return runs
    }

    private fun flat(count: Int): List<Candle> = (0 until count).map {
        c(it.toLong(), open = 100.0, high = 101.0, low = 99.0, close = 100.0)
    }

    private fun breakout(volume: Double): Candle =
        c(25, open = 100.0, high = 102.5, low = 99.5, close = 102.0, volume = volume)

    private fun retest(volume: Double): Candle =
        c(26, open = 101.0, high = 101.4, low = 100.6, close = 101.2, volume = volume)

    private fun c(
        openTime: Long,
        open: Double,
        high: Double,
        low: Double,
        close: Double,
        volume: Double = 1.0,
    ): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = openTime + 59_999,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        isClosed = true,
    )
}
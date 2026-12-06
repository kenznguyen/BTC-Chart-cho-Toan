package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorMathTest {
    @Test
    fun emaSeedsWithFirstValue() {
        val ema = IndicatorMath.ema(listOf(1.0, 2.0, 3.0), 2)
        assertEquals(1.0, ema[0], 0.0)
        assertEquals(1.0 + 2.0 / 3.0, ema[1], 1e-9)
        assertEquals(ema[1] + (3.0 - ema[1]) * 2.0 / 3.0, ema[2], 1e-9)
    }

    @Test
    fun wmaWeightsNewestMost() {
        val wma = IndicatorMath.wma(listOf(1.0, 2.0, 3.0), 3)
        assertTrue(wma[0].isNaN())
        assertTrue(wma[1].isNaN())
        assertEquals((1.0 + 4.0 + 9.0) / 6.0, wma[2], 1e-9)
    }

    @Test
    fun rollingExtremes() {
        assertEquals(listOf(1.0, 3.0, 3.0), IndicatorMath.highest(listOf(1.0, 3.0, 2.0), 2))
        assertEquals(listOf(1.0, 1.0, 2.0), IndicatorMath.lowest(listOf(1.0, 3.0, 2.0), 2))
    }

    @Test
    fun rsiIsBoundedAndSaturates() {
        val rising = IndicatorMath.rsi((1..40).map { it.toDouble() })
        assertEquals(100.0, rising.last(), 0.0)
        val falling = IndicatorMath.rsi((40 downTo 1).map { it.toDouble() })
        assertEquals(0.0, falling.last(), 0.0)
        assertTrue(IndicatorMath.rsi((1..40).map { it.toDouble() }).all { it.isNaN() || it in 0.0..100.0 })
    }

    @Test
    fun swingToolKeepsSeriesAlignedAndPacOrdered() {
        val candles = (1..120).map { i ->
            val price = 100.0 + i
            Candle(
                symbol = "BTCUSDT",
                interval = Timeframe.M1,
                openTime = i * 60_000L,
                closeTime = i * 60_000L + 59_999,
                open = price - 0.5,
                high = price + 1.0,
                low = price - 1.0,
                close = price,
                volume = 1.0,
                isClosed = true,
            )
        }
        val swing = swingTool(candles)
        listOf(swing.signalMA, swing.pacLow, swing.pacClose, swing.pacHigh).forEach {
            assertEquals(candles.size, it.size)
        }
        assertEquals(candles.size, swing.buy.size)
        assertEquals(candles.size, swing.sell.size)
        assertEquals(candles.size, swing.barColors.size)
        val i = candles.lastIndex
        assertTrue(swing.pacLow[i] <= swing.pacClose[i])
        assertTrue(swing.pacClose[i] <= swing.pacHigh[i])
    }
}
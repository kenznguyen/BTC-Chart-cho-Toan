package com.example.btcchart.chart

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartFormattersTest {
    @Test
    fun volumeUsesCompactUnits() {
        assertEquals("1.2B", formatVolume(1_234_567_890.0))
        assertEquals("345.7M", formatVolume(345_678_900.0))
        assertEquals("12.3K", formatVolume(12_345.0))
        assertEquals("0", formatVolume(0.0))
    }

    @Test
    fun volume24hSumsOnlyRecentClosedCandles() {
        val now = 2_000_000L
        val candles = listOf(
            candle(openTime = now - 91_000_000, closeTime = now - 90_000_000, volume = 10.0, closed = true),
            candle(openTime = now - 3_600_000, closeTime = now - 1, volume = 5.0, closed = true),
            candle(openTime = now - 1_000, closeTime = now + 1, volume = 99.0, closed = false),
        )
        assertEquals(5.0, volume24h(candles, now), 0.0)
    }

    @Test
    fun invalidVolumeIsZero() {
        assertEquals("0", formatVolume(Double.NaN))
        assertEquals("0", formatVolume(Double.POSITIVE_INFINITY))
        assertEquals("0", formatVolume(-1.0))
    }

    private fun candle(
        openTime: Long,
        closeTime: Long,
        volume: Double,
        closed: Boolean,
    ): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = closeTime,
        open = 100.0,
        high = 101.0,
        low = 99.0,
        close = 100.0,
        volume = volume,
        isClosed = closed,
    )
}

package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import com.tradingview.lightweightcharts.api.series.models.LineData
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.api.series.models.WhitespaceData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LwcSeriesMappingTest {
    @Test
    fun timeIsUnixSecondsNotMilliseconds() {
        val data = toCandlestickData(toLwcCandles(listOf(candle(openTime = 1_700_000_000_000))))
        assertEquals(1_700_000_000L, (data.single().time as Time.Utc).timestamp)
    }

    @Test
    fun mapsOhlcAndKeepsUpDownColors() {
        val data = toCandlestickData(
            toLwcCandles(
                listOf(
                    candle(openTime = 1_000, open = 10.0, high = 12.0, low = 9.0, close = 11.0),
                    candle(openTime = 2_000, open = 12.0, high = 13.0, low = 8.0, close = 9.0),
                ),
            ),
        )
        assertEquals(10.0f, data[0].open, 0.0f)
        assertEquals(12.0f, data[0].high, 0.0f)
        assertEquals(9.0f, data[0].low, 0.0f)
        assertEquals(11.0f, data[0].close, 0.0f)
        assertTrue(data[0].color != data[1].color)
    }

    @Test
    fun emptyInputMapsToEmpty() {
        assertTrue(toCandlestickData(emptyList()).isEmpty())
    }

    @Test
    fun boxLineDataKeepsWhitespaceGaps() {
        val candles = toLwcCandles(listOf(candle(1_000), candle(2_000), candle(3_000)))
        val data = toGapLineData(candles, listOf(Double.NaN, 100.0, Double.NaN))
        assertEquals(3, data.size)
        assertTrue(data[0] is WhitespaceData)
        assertTrue(data[1] is LineData)
        assertEquals(100.0f, (data[1] as LineData).value, 0.0f)
        assertTrue(data[2] is WhitespaceData)
    }

    private fun candle(
        openTime: Long,
        open: Double = 8.0,
        high: Double = 9.0,
        low: Double = 7.0,
        close: Double = 8.5,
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
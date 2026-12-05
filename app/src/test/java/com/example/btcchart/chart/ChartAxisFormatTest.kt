package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartAxisFormatTest {
    @Test
    fun priceHasTwoDecimals() {
        assertEquals("43282.40", formatAxisPrice(43_282.4))
        assertEquals("0.00", formatAxisPrice(0.0))
    }

    @Test
    fun nonFinitePriceIsSafePlaceholder() {
        assertEquals("--", formatAxisPrice(Double.NaN))
        assertEquals("--", formatAxisPrice(Double.POSITIVE_INFINITY))
        assertEquals("--", formatAxisPrice(Double.NEGATIVE_INFINITY))
    }

    @Test
    fun intradayTimeUsesUtcHourMinute() {
        assertEquals("22:13", formatAxisTime(1_700_000_000_000, Timeframe.M5))
        assertEquals("22:13", formatAxisTime(1_700_000_000_000, Timeframe.H4))
    }

    @Test
    fun dailyTimeUsesMonthDay() {
        assertEquals("11/14", formatAxisTime(1_700_000_000_000, Timeframe.D1))
    }
}

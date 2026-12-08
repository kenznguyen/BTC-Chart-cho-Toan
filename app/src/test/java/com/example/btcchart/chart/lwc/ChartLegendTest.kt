package com.example.btcchart.chart.lwc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartLegendTest {
    @Test
    fun showsOhlcChangeRsiAndVolume() {
        val text = crosshairLegend(
            LwcCandle(1_000L, 10.0, 12.0, 9.0, 10.5, 1234.0),
            rsi = 55.25,
        )
        assertEquals(
            "O 10.00  H 12.00  L 9.00  C 10.50  +5.00%\nRSI 55.25 · Vol 1234",
            text,
        )
    }

    @Test
    fun missingValuesBecomeDashesInsteadOfNaN() {
        val text = crosshairLegend(
            LwcCandle(1_000L, 0.0, 1.0, 0.0, 1.0, 0.0),
            rsi = Double.NaN,
        )
        assertTrue(text.contains("C 1.00  —"))
        assertTrue(text.contains("RSI —"))
    }
}

package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleMarkerFormatterTest {
    @Test
    fun formatsAllFourOhlcValues() {
        val text = formatMarkerValues(43_000.0, 43_100.0, 42_900.0, 43_050.0, null, Timeframe.M1)
        assertTrue(text.contains("O 43000.00"))
        assertTrue(text.contains("H 43100.00"))
        assertTrue(text.contains("L 42900.00"))
        assertTrue(text.contains("C 43050.00"))
    }

    @Test
    fun includesTimeWhenAvailable() {
        val text = formatMarkerValues(
            1.0, 2.0, 0.5, 1.5, 1_700_000_000_000, Timeframe.M5,
        )
        assertEquals("O 1.00  H 2.00\nL 0.50  C 1.50\n22:13", text)
    }

    @Test
    fun nonFiniteValuesAreSafe() {
        val text = formatMarkerValues(Double.NaN, 1.0, 0.0, 1.0, null, Timeframe.M1)
        assertTrue(text.contains("O --"))
        assertTrue(text.contains("C 1.00"))
    }
}

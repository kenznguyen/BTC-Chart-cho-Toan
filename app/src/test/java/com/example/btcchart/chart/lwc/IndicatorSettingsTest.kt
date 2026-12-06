package com.example.btcchart.chart.lwc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorSettingsTest {
    @Test
    fun roundTripsThroughStorageString() {
        val settings = IndicatorSettings(
            sonicEnabled = false,
            rsiEnabled = true,
            pacLength = 20,
            signalLength = 55,
            rsiLength = 21,
        )
        assertEquals(settings, IndicatorSettings.fromStorageString(settings.toStorageString()))
    }

    @Test
    fun lengthsAreClamped() {
        val settings = IndicatorSettings(pacLength = 0, signalLength = 999, rsiLength = -5).clamped()
        assertEquals(IndicatorSettings.MIN_LENGTH, settings.pacLength)
        assertEquals(IndicatorSettings.MAX_LENGTH, settings.signalLength)
        assertEquals(IndicatorSettings.MIN_LENGTH, settings.rsiLength)
    }

    @Test
    fun invalidStorageFallsBackToDefaults() {
        assertEquals(IndicatorSettings.Default, IndicatorSettings.fromStorageString(null))
        assertEquals(IndicatorSettings.Default, IndicatorSettings.fromStorageString("x;y;z"))
        assertEquals(IndicatorSettings.Default, IndicatorSettings.fromStorageString("true;true;1;2"))
    }

    @Test
    fun togglesSurviveParsing() {
        val parsed = IndicatorSettings.fromStorageString("false;false;34;89;14")
        assertFalse(parsed.sonicEnabled)
        assertFalse(parsed.rsiEnabled)
        assertTrue(parsed.clamped() == parsed)
    }

    @Test
    fun legacyFivePartStringDefaultsMarkerAndBarColorOn() {
        val parsed = IndicatorSettings.fromStorageString("true;true;34;89;14")
        assertTrue(parsed.markersEnabled)
        assertTrue(parsed.barColorsEnabled)
    }

    @Test
    fun markerAndBarColorTogglesRoundTrip() {
        val settings = IndicatorSettings(markersEnabled = false, barColorsEnabled = false)
        val parsed = IndicatorSettings.fromStorageString(settings.toStorageString())
        assertFalse(parsed.markersEnabled)
        assertFalse(parsed.barColorsEnabled)
    }
}
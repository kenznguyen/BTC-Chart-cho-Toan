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
    fun legacyFivePartStringDefaultsBarColorOn() {
        val parsed = IndicatorSettings.fromStorageString("true;true;34;89;14")
        assertTrue(parsed.barColorsEnabled)
    }

    @Test
    fun alertModeRoundTripsAndLegacyBooleanMapsToRetest() {
        listOf(AlertMode.OFF, AlertMode.BREAKOUT, AlertMode.RETEST, AlertMode.BOTH)
            .forEach { mode ->
                val settings = IndicatorSettings(alertMode = mode)
                assertEquals(mode, IndicatorSettings.fromStorageString(settings.toStorageString()).alertMode)
            }
        assertEquals(
            AlertMode.RETEST,
            IndicatorSettings.fromStorageString("false;true;34;89;14;true;true;true").alertMode,
        )
        assertEquals(
            AlertMode.OFF,
            IndicatorSettings.fromStorageString("false;true;34;89;14;true;true;false").alertMode,
        )
    }

    @Test
    fun boxesAreOnByDefaultAndToggleSurvivesStorage() {
        assertTrue(IndicatorSettings.Default.boxesEnabled)
        val settings = IndicatorSettings(boxesEnabled = false)
        val parsed = IndicatorSettings.fromStorageString(settings.toStorageString())
        assertFalse(parsed.boxesEnabled)
    }

    @Test
    fun barColorToggleRoundTrips() {
        val settings = IndicatorSettings(barColorsEnabled = false)
        val parsed = IndicatorSettings.fromStorageString(settings.toStorageString())
        assertFalse(parsed.barColorsEnabled)
    }
}
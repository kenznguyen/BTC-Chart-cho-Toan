package com.example.btcchart.chart.webview

import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.LwcCandle
import com.example.btcchart.chart.lwc.RetestAnalysis
import com.example.btcchart.chart.lwc.SidewayAlert
import com.example.btcchart.chart.lwc.SwingBarColor
import com.example.btcchart.chart.lwc.SwingToolResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartPayloadTest {
    @Test
    fun serializesTimesCandlesVolumeAndVisibility() {
        val candles = listOf(
            LwcCandle(1_000L, 10.0, 11.0, 9.0, 10.5, 100.0),
            LwcCandle(2_000L, 10.5, 12.0, 10.0, 11.0, 200.0),
        )
        val swing = SwingToolResult(
            signalMA = listOf(Double.NaN, 9.0),
            pacLow = listOf(Double.NaN, 10.0),
            pacClose = listOf(Double.NaN, 10.5),
            pacHigh = listOf(Double.NaN, 11.0),
            buy = listOf(false, true),
            sell = listOf(false, false),
            barColors = listOf(SwingBarColor.GREEN, SwingBarColor.ORANGE),
        )
        val retests = RetestAnalysis(
            resistanceTop = listOf(Double.NaN, 12.0),
            resistanceBottom = listOf(Double.NaN, 11.5),
            supportTop = listOf(Double.NaN, 9.5),
            supportBottom = listOf(Double.NaN, 9.0),
            alerts = listOf(SidewayAlert(2_000L, AlertDirection.UP, 11.0)),
        )
        val json = buildChartPayload(
            ChartPayloadData(
                candles = candles,
                swing = swing,
                rsi = listOf(Double.NaN, 55.0),
                retests = retests,
                pacVisible = true,
                rsiVisible = false,
                boxesVisible = true,
                barColorsEnabled = true,
                volumeAverage = listOf(Double.NaN, 150.0),
                volumeDeviation = listOf(Double.NaN, 50.0),
                volumeFlags = listOf(0, 1),
                lastClose = 11.0,
            ),
        )

        assertTrue(json.contains("\"times\":[1,2]"))
        assertTrue(json.contains("\"volumes\":[100.0,200.0]"))
        assertTrue(json.contains("\"volumeAvg\":[null,150.0]"))
        assertTrue(json.contains("\"volumeStd\":[null,50.0]"))
        assertTrue(json.contains("\"volumeFlags\":[0,1]"))
        assertTrue(json.contains("[10.0,11.0,9.0,10.5,4]")) // GREEN bar color
        assertTrue(json.contains("[10.5,12.0,10.0,11.0,5]")) // ORANGE bar color
        assertTrue(json.contains("\"pacLow\":[null,10.0]"))
        assertTrue(json.contains("\"resTop\":[null,12.0]"))
        assertTrue(json.contains("\"visible\":{\"pac\":true,\"rsi\":false,\"boxes\":true}"))
        assertTrue(json.contains("\"lastClose\":11.0"))
        assertTrue(json.contains("\"boxes\":[[1,1,1,12.0,11.5],[0,1,1,9.5,9.0]]"))
        assertTrue(json.contains("\"labels\":[[1,2]]"))
    }

    @Test
    fun volumeSmaStartsAfterTwentyBars() {
        val values = List(25) { 10.0 }
        val sma = volumeSma(values)
        assertTrue(sma.take(19).all { it.isNaN() })
        assertEquals(10.0, sma[19], 0.0)
        assertEquals(10.0, sma[24], 0.0)
    }

    @Test
    fun volumeSignalCodesApplySpikeAndAbsorptionThresholds() {
        val averages = List(4) { 100.0 }
        val deviations = List(4) { 10.0 }
        val atr = List(4) { 20.0 }
        val volumes = listOf(100.0, 120.0, 130.0, 130.0)
        val bodies = listOf(5.0, 5.0, 10.0, 3.0)
        assertEquals(
            listOf(0, 1, 2, 3),
            volumeSignalCodes(volumes, averages, deviations, atr, bodies),
        )
    }

    @Test
    fun volumeStdDevIsPopulationDeviation() {
        val deviation = volumeStdDev(listOf(10.0, 20.0), length = 2)
        assertEquals(5.0, deviation[1], 0.0)
    }

    @Test
    fun boxSegmentsSplitOnLevelChangesAndGaps() {
        val top = listOf(100.0, 100.0, Double.NaN, 110.0, 110.0, 110.0)
        val bottom = listOf(90.0, 90.0, Double.NaN, 105.0, 105.0, 105.0)
        assertEquals(
            listOf(
                BoxSegment(true, 0, 1, 100.0, 90.0),
                BoxSegment(true, 3, 5, 110.0, 105.0),
            ),
            boxSegments(top, bottom, resistance = true),
        )
    }
}

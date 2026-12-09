package com.example.btcchart.chart.webview

import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.AlertMode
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
                volumeFlags = listOf(0, 1),
                lastClose = 11.0,
                alertMode = AlertMode.RETEST,
                dark = true,
            ),
        )

        assertTrue(json.contains("\"full\":true"))
        assertTrue(json.contains("\"dark\":true"))
        assertTrue(json.contains("\"times\":[1,2]"))
        assertTrue(json.contains("\"volumes\":[100.0,200.0]"))
        assertTrue(json.contains("\"volumeAvg\":[null,150.0]"))
        assertTrue(json.contains("\"volumeFlags\":[0,1]"))
        assertTrue(json.contains("[10.0,11.0,9.0,10.5,4]")) // GREEN bar color
        assertTrue(json.contains("[10.5,12.0,10.0,11.0,5]")) // ORANGE bar color
        assertTrue(json.contains("\"pacLow\":[null,10.0]"))
        assertTrue(json.contains("\"visible\":{\"pac\":true,\"rsi\":false,\"boxes\":true}"))
        assertTrue(json.contains("\"lastClose\":11.0"))
        assertTrue(json.contains("\"boxes\":[[1,1,1,12.0,11.5],[0,1,1,9.5,9.0]]"))
        assertTrue(json.contains("\"labels\":[[1,2]]"))
    }

    @Test
    fun labelsFollowAlertMode() {
        val candles = (1..3).map { LwcCandle(it * 1_000L, 10.0, 11.0, 9.0, 10.5, 100.0) }
        val retests = RetestAnalysis(
            resistanceTop = List(3) { Double.NaN },
            resistanceBottom = List(3) { Double.NaN },
            supportTop = List(3) { Double.NaN },
            supportBottom = List(3) { Double.NaN },
            alerts = listOf(SidewayAlert(2_000L, AlertDirection.DOWN, 9.0)),
            breakoutAlerts = listOf(SidewayAlert(3_000L, AlertDirection.UP, 11.0)),
        )
        fun labels(mode: AlertMode): String =
            payload(candles, retests, mode).substringAfter("\"labels\":").substringBefore(",\"lastClose\"")

        assertEquals("[]", labels(AlertMode.OFF))
        assertEquals("[[2,1]]", labels(AlertMode.BREAKOUT))
        assertEquals("[[1,2]]", labels(AlertMode.RETEST))
        assertEquals("[[1,2],[2,1]]", labels(AlertMode.BOTH))
    }

    @Test
    fun tailPayloadSendsOnlyTheTailButKeepsBoxesAndLabels() {
        val candles = (1..3).map { LwcCandle(it * 1_000L, 10.0, 11.0, 9.0, 10.5, 100.0) }
        val retests = RetestAnalysis(
            resistanceTop = List(3) { 1.0 },
            resistanceBottom = List(3) { 0.5 },
            supportTop = List(3) { Double.NaN },
            supportBottom = List(3) { Double.NaN },
            alerts = listOf(SidewayAlert(2_000L, AlertDirection.DOWN, 9.0)),
        )
        val json = payload(candles, retests, AlertMode.RETEST, full = false, tailStart = 2)

        assertTrue(json.contains("\"full\":false"))
        assertTrue(json.contains("\"times\":[1,2,3]"))
        assertTrue(json.contains("\"candles\":[[10.0,11.0,9.0,10.5,0]]"))
        assertTrue(json.contains("\"volumes\":[100.0]"))
        assertTrue(json.contains("\"volumeAvg\":[200.0]"))
        assertTrue(json.contains("\"volumeFlags\":[2]"))
        assertTrue(json.contains("\"pacLow\":[2.0]"))
        assertTrue(json.contains("\"rsi\":[20.0]"))
        assertTrue(json.contains("\"boxes\":[[1,0,2,1.0,0.5]]"))
        assertTrue(json.contains("\"labels\":[[1,2]]"))
    }

    @Test
    fun providedLabelIndicesAreUsedForAlerts() {
        val candles = listOf(LwcCandle(1_000L, 10.0, 11.0, 9.0, 10.5, 100.0))
        val retests = RetestAnalysis(
            resistanceTop = listOf(Double.NaN),
            resistanceBottom = listOf(Double.NaN),
            supportTop = listOf(Double.NaN),
            supportBottom = listOf(Double.NaN),
            alerts = listOf(SidewayAlert(2_000L, AlertDirection.DOWN, 9.0)),
        )
        val json = payload(
            candles,
            retests,
            AlertMode.RETEST,
            labelIndices = mapOf(2_000L to 0),
        )

        assertTrue(json.contains("\"labels\":[[0,2]]"))
    }

    private fun payload(
        candles: List<LwcCandle>,
        retests: RetestAnalysis,
        mode: AlertMode,
        full: Boolean = true,
        tailStart: Int = 0,
        labelIndices: Map<Long, Int>? = null,
    ): String =
        buildChartPayload(
            ChartPayloadData(
                candles = candles,
                swing = SwingToolResult(
                    signalMA = candles.indices.map { it.toDouble() },
                    pacLow = candles.indices.map { it.toDouble() },
                    pacClose = candles.indices.map { it.toDouble() },
                    pacHigh = candles.indices.map { it.toDouble() },
                    buy = List(candles.size) { false },
                    sell = List(candles.size) { false },
                    barColors = List(candles.size) { SwingBarColor.GREEN },
                ),
                rsi = candles.indices.map { it * 10.0 },
                retests = retests,
                pacVisible = true,
                rsiVisible = true,
                boxesVisible = true,
                barColorsEnabled = false,
                volumeAverage = candles.indices.map { it * 100.0 },
                volumeFlags = candles.indices.toList(),
                lastClose = null,
                alertMode = mode,
                full = full,
                tailStart = tailStart,
                labelIndices = labelIndices,
            ),
        )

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

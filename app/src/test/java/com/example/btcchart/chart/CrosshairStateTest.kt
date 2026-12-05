package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrosshairStateTest {
    private val extras = CandleChartModel.TimeAxisExtras(
        openTimes = listOf(1_000L, 2_000L, 3_000L),
        interval = Timeframe.M1,
    )

    @Test
    fun anchorCarriesCanvasYAndMappedTime() {
        val anchor = anchorFromValues(1.0, 120f, extras)!!
        assertEquals(1.0, anchor.x, 0.0)
        assertEquals(120f, anchor.canvasY)
        assertEquals(2_000L, anchor.openTime)
    }

    @Test
    fun outOfRangeXHasNullTimeButKeepsAnchor() {
        val anchor = anchorFromValues(9.0, 120f, extras)!!
        assertNull(anchor.openTime)
    }

    @Test
    fun nonFiniteValuesHaveNoAnchor() {
        assertNull(anchorFromValues(Double.NaN, 120f, extras))
        assertNull(anchorFromValues(1.0, Float.NaN, extras))
    }
}

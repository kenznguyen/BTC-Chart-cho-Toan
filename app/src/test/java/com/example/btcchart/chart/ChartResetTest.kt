package com.example.btcchart.chart

import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartResetTest {
    @Test
    fun followsLatestOnlyWhenPinnedAndNearEdge() {
        assertTrue(shouldFollowLatest(100f, 100f, true))
        assertTrue(shouldFollowLatest(99f, 100f, true))
        assertFalse(shouldFollowLatest(90f, 100f, true))
        assertFalse(shouldFollowLatest(100f, 100f, false))
    }

    @Test
    fun resetTargetAlwaysDescribesLatestEdgeAndContentZoom() {
        val target = resetTarget()
        assertEquals(Scroll.Absolute.End, target.scroll)
        assertEquals(Zoom.Content, target.zoom)
    }
}

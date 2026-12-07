package com.example.btcchart.notification

import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.AlertMode
import com.example.btcchart.chart.lwc.SidewayAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertGateTest {
    private val gate = AlertGate()

    @Test
    fun firstSnapshotSeedsHistoryWithoutNotifying() {
        val fresh = gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 1_000), retest(at = 2_000)),
            oldestOpenTime = 1_000,
            reference = 3_000,
        )
        assertTrue(fresh.isEmpty())
    }

    @Test
    fun newAlertAfterReferenceIsReturnedOnce() {
        seed()
        val fresh = gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 1_000), retest(at = 4_000)),
            oldestOpenTime = 1_000,
            reference = 4_000,
        )
        assertEquals(listOf(4_000L), fresh.map { it.openTime })

        val again = gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 1_000), retest(at = 4_000)),
            oldestOpenTime = 1_000,
            reference = 4_000,
        )
        assertTrue(again.isEmpty())
    }

    @Test
    fun currentCandleCanStillAlertLater() {
        seed() // 3_000 is the current candle and is not seeded
        val fresh = gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 3_000)),
            oldestOpenTime = 1_000,
            reference = 3_000,
        )
        assertEquals(listOf(3_000L), fresh.map { it.openTime })
    }

    @Test
    fun reconnectAfterGapDoesNotReplayHistory() {
        seed()
        val fresh = gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 4_000), retest(at = 5_000)),
            oldestOpenTime = 4_000,
            reference = 9_000,
        )
        assertTrue(fresh.isEmpty())
    }

    @Test
    fun modeChangeReseedsForTheNewMode() {
        seed()
        // Breakouts were not tracked while only retests were selected.
        val fresh = gate.select(
            mode = AlertMode.BREAKOUT,
            candidates = listOf(breakout(at = 2_000), breakout(at = 8_000)),
            oldestOpenTime = 1_000,
            reference = 8_000,
        )
        assertEquals(listOf(8_000L), fresh.map { it.openTime })
    }

    @Test
    fun offModeNeverNotifies() {
        seed()
        val fresh = gate.select(
            mode = AlertMode.OFF,
            candidates = emptyList(),
            oldestOpenTime = 1_000,
            reference = 5_000,
        )
        assertTrue(fresh.isEmpty())
    }

    @Test
    fun breakoutAndRetestOnSameCandleAreDistinct() {
        seed()
        val fresh = gate.select(
            mode = AlertMode.BOTH,
            candidates = listOf(
                breakout(at = 6_000),
                retest(at = 6_000),
            ),
            oldestOpenTime = 1_000,
            reference = 6_000,
        )
        assertEquals(2, fresh.size)
    }

    private fun seed() {
        gate.select(
            mode = AlertMode.RETEST,
            candidates = listOf(retest(at = 1_000), retest(at = 2_000)),
            oldestOpenTime = 1_000,
            reference = 3_000,
        )
    }

    private fun retest(at: Long) = SidewayAlert(at, AlertDirection.DOWN, 100.0)

    private fun breakout(at: Long) =
        SidewayAlert(at, AlertDirection.UP, 101.0, isBreakout = true)
}

package com.example.btcchart.notification

import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.AlertMode
import com.example.btcchart.chart.lwc.SidewayAlert

/** Identity of one alert event; the same candle can produce a breakout and a retest. */
internal data class AlertKey(
    val openTime: Long,
    val direction: AlertDirection,
    val isBreakout: Boolean,
)

/**
 * Decides which alerts are new. History (keys older than the newest candle) is remembered
 * without notifying, so starting the service, reconnecting or switching mode never replays
 * old events, while the still-open current candle can alert later.
 */
internal class AlertGate {
    private val announced = mutableSetOf<AlertKey>()
    private var newestTime = -1L
    private var mode = AlertMode.OFF

    fun select(
        mode: AlertMode,
        candidates: List<SidewayAlert>,
        oldestOpenTime: Long,
        reference: Long,
    ): List<SidewayAlert> {
        if (mode != this.mode) {
            // Re-seed for the new mode: its history was not tracked while it was inactive.
            announced.clear()
            this.mode = mode
        }
        if (reference < newestTime) {
            // Reconnect after a gap: everything before now is history.
            announced.clear()
        }
        newestTime = reference
        val keys = candidates.map { it.key() }.toSet()
        announced.removeAll { it.openTime < oldestOpenTime }
        announced += keys.filter { it.openTime < reference }
        if (mode == AlertMode.OFF) return emptyList()
        val fresh = candidates
            .filter { it.key() !in announced }
            .sortedBy { it.openTime }
        announced += fresh.map { it.key() }
        return fresh
    }

    private fun SidewayAlert.key() = AlertKey(openTime, direction, isBreakout)
}

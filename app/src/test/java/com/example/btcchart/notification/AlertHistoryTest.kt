package com.example.btcchart.notification

import com.example.btcchart.chart.lwc.AlertDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertHistoryTest {
    private fun record(at: Long, rsi: Double? = 55.0) =
        AlertRecord(at, AlertDirection.UP, 47_621.76, isBreakout = true, rsi = rsi)

    @Test
    fun roundTripsRecords() {
        val records = listOf(record(2_000L), record(1_000L, rsi = null))
        assertEquals(records, parseAlertHistory(formatAlertHistory(records)))
    }

    @Test
    fun skipsMalformedLines() {
        val stored = listOf(
            record(2_000L).encode(),
            "garbage",
            "1;NOPE;2.0;true;",
            record(1_000L).encode(),
        ).joinToString("\n")
        assertEquals(listOf(record(2_000L), record(1_000L)), parseAlertHistory(stored))
    }

    @Test
    fun capsStoredHistory() {
        val many = (1..MAX_ALERT_HISTORY + 10).map { record(it.toLong()) }
        val parsed = parseAlertHistory(many.joinToString("\n") { it.encode() })
        assertEquals(MAX_ALERT_HISTORY, parsed.size)
    }

    @Test
    fun emptyStorageMeansNoHistory() {
        assertTrue(parseAlertHistory(null).isEmpty())
        assertTrue(parseAlertHistory("").isEmpty())
    }
}

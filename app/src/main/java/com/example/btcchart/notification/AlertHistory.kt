package com.example.btcchart.notification

import android.content.Context
import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.SidewayAlert

/** One delivered alert, kept for the in-app history sheet. */
internal data class AlertRecord(
    val postedAt: Long,
    val direction: AlertDirection,
    val price: Double,
    val isBreakout: Boolean,
    val rsi: Double?,
) {
    fun encode(): String =
        listOf(postedAt, direction.name, price, isBreakout, rsi ?: "").joinToString(SEPARATOR)

    companion object {
        fun decode(line: String): AlertRecord? {
            val parts = line.split(SEPARATOR)
            if (parts.size != 5) return null
            val postedAt = parts[0].toLongOrNull() ?: return null
            val direction = runCatching { AlertDirection.valueOf(parts[1]) }.getOrNull() ?: return null
            val price = parts[2].toDoubleOrNull() ?: return null
            val isBreakout = parts[3].toBooleanStrictOrNull() ?: return null
            val rsi = parts[4].takeIf { it.isNotEmpty() }?.toDoubleOrNull()
            return AlertRecord(postedAt, direction, price, isBreakout, rsi)
        }
    }
}

internal const val MAX_ALERT_HISTORY = 50
private const val SEPARATOR = ";"
private const val PREFS = "alert_state"
private const val HISTORY_KEY = "history"
private const val MUTE_KEY = "mute_until"

/** Newest first, capped, tolerant of malformed stored lines. */
internal fun parseAlertHistory(value: String?): List<AlertRecord> =
    value?.lineSequence()
        ?.mapNotNull(AlertRecord::decode)
        ?.take(MAX_ALERT_HISTORY)
        ?.toList()
        ?: emptyList()

internal fun formatAlertHistory(records: List<AlertRecord>): String =
    records.take(MAX_ALERT_HISTORY).joinToString("\n") { it.encode() }

internal fun loadAlertHistory(context: Context): List<AlertRecord> =
    parseAlertHistory(prefs(context).getString(HISTORY_KEY, null))

internal fun appendAlertHistory(context: Context, alert: SidewayAlert, rsi: Double?) {
    val record = AlertRecord(
        postedAt = System.currentTimeMillis(),
        direction = alert.direction,
        price = alert.price,
        isBreakout = alert.isBreakout,
        rsi = rsi?.takeIf { it.isFinite() },
    )
    val next = (listOf(record) + loadAlertHistory(context)).take(MAX_ALERT_HISTORY)
    prefs(context).edit().putString(HISTORY_KEY, formatAlertHistory(next)).apply()
}

internal fun clearAlertHistory(context: Context) {
    prefs(context).edit().remove(HISTORY_KEY).apply()
}

/** Alerts stay quiet until this wall-clock time (0 = not muted). */
internal fun loadMuteUntil(context: Context): Long =
    prefs(context).getLong(MUTE_KEY, 0L)

internal fun saveMuteUntil(context: Context, until: Long) {
    prefs(context).edit().putLong(MUTE_KEY, until).apply()
}

private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

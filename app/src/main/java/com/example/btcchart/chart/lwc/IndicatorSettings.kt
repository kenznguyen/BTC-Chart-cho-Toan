package com.example.btcchart.chart.lwc

/** Which break/retest events should raise a notification. */
internal enum class AlertMode { OFF, BREAKOUT, RETEST, BOTH }

/** User-adjustable indicator configuration; chart-agnostic and persistable as a plain string. */
internal data class IndicatorSettings(
    val sonicEnabled: Boolean = true,
    val rsiEnabled: Boolean = true,
    val pacLength: Int = 34,
    val signalLength: Int = 89,
    val rsiLength: Int = 14,
    val barColorsEnabled: Boolean = true,
    val alertMode: AlertMode = AlertMode.OFF,
    val boxesEnabled: Boolean = true,
) {
    val alertEnabled: Boolean get() = alertMode != AlertMode.OFF

    fun clamped(): IndicatorSettings = copy(
        pacLength = pacLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
        signalLength = signalLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
        rsiLength = rsiLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
    )

    fun toStorageString(): String = listOf(
        sonicEnabled,
        rsiEnabled,
        pacLength,
        signalLength,
        rsiLength,
        true, // legacy Buy/Sell marker slot, kept so saved settings stay compatible
        barColorsEnabled,
        alertEnabled, // legacy alert toggle slot
        alertMode.name,
        boxesEnabled,
    ).joinToString(";")

    companion object {
        const val MIN_LENGTH = 2
        const val MAX_LENGTH = 200
        val Default = IndicatorSettings()

        fun fromStorageString(value: String?): IndicatorSettings {
            val parts = value?.split(";") ?: return Default
            if (parts.size !in 5..10) return Default
            val sonic = parts[0].toBooleanStrictOrNull() ?: return Default
            val rsi = parts[1].toBooleanStrictOrNull() ?: return Default
            val pac = parts[2].toIntOrNull() ?: return Default
            val signal = parts[3].toIntOrNull() ?: return Default
            val rsiLength = parts[4].toIntOrNull() ?: return Default
            // Slot 5 is the retired Buy/Sell marker toggle and is intentionally ignored.
            val barColors = parts.getOrNull(6)?.toBooleanStrictOrNull() ?: true
            val legacyAlert = parts.getOrNull(7)?.toBooleanStrictOrNull() ?: false
            val mode = parts.getOrNull(8)?.let { name ->
                runCatching { AlertMode.valueOf(name) }.getOrNull()
            } ?: if (legacyAlert) AlertMode.RETEST else AlertMode.OFF
            val boxes = parts.getOrNull(9)?.toBooleanStrictOrNull() ?: true
            return IndicatorSettings(
                sonic, rsi, pac, signal, rsiLength, barColors, mode, boxes,
            ).clamped()
        }
    }
}

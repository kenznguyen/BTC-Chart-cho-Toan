package com.example.btcchart.chart.lwc

/** User-adjustable indicator configuration; chart-agnostic and persistable as a plain string. */
internal data class IndicatorSettings(
    val sonicEnabled: Boolean = true,
    val rsiEnabled: Boolean = true,
    val pacLength: Int = 34,
    val signalLength: Int = 89,
    val rsiLength: Int = 14,
) {
    fun clamped(): IndicatorSettings = copy(
        pacLength = pacLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
        signalLength = signalLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
        rsiLength = rsiLength.coerceIn(MIN_LENGTH, MAX_LENGTH),
    )

    fun toStorageString(): String =
        listOf(sonicEnabled, rsiEnabled, pacLength, signalLength, rsiLength).joinToString(";")

    companion object {
        const val MIN_LENGTH = 2
        const val MAX_LENGTH = 200
        val Default = IndicatorSettings()

        fun fromStorageString(value: String?): IndicatorSettings {
            val parts = value?.split(";") ?: return Default
            if (parts.size != 5) return Default
            val sonic = parts[0].toBooleanStrictOrNull() ?: return Default
            val rsi = parts[1].toBooleanStrictOrNull() ?: return Default
            val pac = parts[2].toIntOrNull() ?: return Default
            val signal = parts[3].toIntOrNull() ?: return Default
            val rsiLength = parts[4].toIntOrNull() ?: return Default
            return IndicatorSettings(sonic, rsi, pac, signal, rsiLength).clamped()
        }
    }
}
package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle

internal enum class AlertDirection { UP, DOWN }

internal data class SidewayAlert(
    val openTime: Long,
    val direction: AlertDirection,
    val price: Double,
)

/**
 * Detects a breakout from the PAC band followed by a successful retest of the breached edge.
 * One alert per breakout: re-entering the band or exceeding [retestWindowBars] resets the setup.
 * A retest touches the edge (within tolerance) while the close still holds outside the band.
 */
internal fun detectSidewayRetests(
    candles: List<Candle>,
    pacLow: List<Double>,
    pacHigh: List<Double>,
    retestWindowBars: Int = 20,
    toleranceRatio: Double = 0.001,
): List<SidewayAlert> {
    val alerts = mutableListOf<SidewayAlert>()
    var inZone = false
    var direction: AlertDirection? = null
    var breakoutIndex = -1

    candles.forEachIndexed { index, candle ->
        val low = pacLow.getOrNull(index) ?: return@forEachIndexed
        val high = pacHigh.getOrNull(index) ?: return@forEachIndexed
        if (!low.isFinite() || !high.isFinite() || high <= low) return@forEachIndexed
        val close = candle.close
        val tolerance = (high - low) * toleranceRatio

        val dir = direction
        if (dir == null) {
            if (close in low..high) {
                inZone = true
            } else if (inZone) {
                direction = if (close > high) AlertDirection.UP else AlertDirection.DOWN
                breakoutIndex = index
            }
            return@forEachIndexed
        }

        if (index - breakoutIndex > retestWindowBars) {
            direction = null
            inZone = false
            return@forEachIndexed
        }

        val retested = when (dir) {
            AlertDirection.UP -> close >= high && candle.low <= high + tolerance
            AlertDirection.DOWN -> close <= low && candle.high >= low - tolerance
        }
        val returnedInside = close in low..high
        when {
            retested -> {
                alerts += SidewayAlert(candle.openTime, dir, close)
                direction = null
                inZone = true
            }
            returnedInside -> {
                direction = null
                inZone = true
            }
            else -> Unit
        }
    }
    return alerts
}
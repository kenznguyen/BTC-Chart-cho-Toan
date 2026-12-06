package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle

internal enum class AlertDirection { UP, DOWN }

internal data class SidewayAlert(
    val openTime: Long,
    val direction: AlertDirection,
    val price: Double,
)

/** Zones for drawing plus retest alerts, all aligned index-for-index with the candles. */
internal data class SidewayAnalysis(
    val upper: List<Double>,
    val lower: List<Double>,
    val alerts: List<SidewayAlert>,
)

/**
 * Pure price-action sideway detection: a rolling [lookback] window is sideways when its
 * high/low span is at most [rangeRatio] of the low. A close outside the last zone starts a
 * breakout; a retest of the breached edge within [retestWindowBars] fires one alert. The zone
 * band is kept for drawing while it is valid and through the retest window, then cleared.
 */
internal fun analyzeSideway(
    candles: List<Candle>,
    lookback: Int = 20,
    rangeRatio: Double = 0.005,
    retestWindowBars: Int = 20,
    toleranceRatio: Double = 0.001,
): SidewayAnalysis {
    val size = candles.size
    val upper = MutableList(size) { Double.NaN }
    val lower = MutableList(size) { Double.NaN }
    val alerts = mutableListOf<SidewayAlert>()
    if (lookback < 2 || size < lookback) return SidewayAnalysis(upper, lower, alerts)

    var zoneHigh = Double.NaN
    var zoneLow = Double.NaN
    var direction: AlertDirection? = null
    var breakoutIndex = -1

    for (i in lookback - 1 until size) {
        val window = candles.subList(i - lookback + 1, i + 1)
        val high = window.maxOf { it.high }
        val low = window.minOf { it.low }
        val isSideway = low > 0.0 && high > low && (high - low) / low <= rangeRatio
        val candle = candles[i]

        if (direction == null) {
            if (isSideway) {
                zoneHigh = high
                zoneLow = low
                upper[i] = high
                lower[i] = low
                continue
            }
            if (!zoneHigh.isNaN()) {
                when {
                    candle.close > zoneHigh -> {
                        direction = AlertDirection.UP
                        breakoutIndex = i
                    }
                    candle.close < zoneLow -> {
                        direction = AlertDirection.DOWN
                        breakoutIndex = i
                    }
                }
            }
        }

        val dir = direction
        if (dir == null) continue

        // Keep the frozen band visible through the retest window.
        upper[i] = zoneHigh
        lower[i] = zoneLow

        if (i - breakoutIndex > retestWindowBars) {
            direction = null
            zoneHigh = Double.NaN
            zoneLow = Double.NaN
            continue
        }

        val tolerance = (zoneHigh - zoneLow) * toleranceRatio
        val retested = when (dir) {
            AlertDirection.UP -> candle.close >= zoneHigh && candle.low <= zoneHigh + tolerance
            AlertDirection.DOWN -> candle.close <= zoneLow && candle.high >= zoneLow - tolerance
        }
        val returnedInside = candle.close in zoneLow..zoneHigh
        when {
            retested -> {
                alerts += SidewayAlert(candle.openTime, dir, candle.close)
                direction = null
                zoneHigh = Double.NaN
                zoneLow = Double.NaN
            }
            returnedInside -> {
                direction = null
                zoneHigh = Double.NaN
                zoneLow = Double.NaN
            }
        }
    }
    return SidewayAnalysis(upper, lower, alerts)
}
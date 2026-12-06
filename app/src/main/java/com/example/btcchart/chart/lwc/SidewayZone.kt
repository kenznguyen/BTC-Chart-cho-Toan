package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import kotlin.math.abs

/**
 * Tunables for the custom sideway/breakout/retest detector. Defaults follow the written
 * design: 20-bar box, ATR(14), 2.5×ATR span, 2 touches per edge, 60% breakout body,
 * 1.5× volume average, and an 8-bar retest window.
 */
internal data class SidewayZoneConfig(
    val boxBars: Int = 20,
    val atrLength: Int = 14,
    val atrFactor: Double = 2.5,
    val touchToleranceAtr: Double = 0.1,
    val minTouches: Int = 2,
    val volumeSmaLength: Int = 20,
    val breakoutVolumeMultiple: Double = 1.5,
    val breakoutBodyRatio: Double = 0.6,
    val maxRetestBars: Int = 8,
    val retestZoneAtr: Double = 0.2,
    val retestHoldAtr: Double = 0.1,
)

/** Drawable box edges plus retest alerts, aligned with the input candles. */
internal data class SidewayZoneAnalysis(
    val upper: List<Double>,
    val lower: List<Double>,
    val alerts: List<SidewayAlert>,
)

/**
 * Consolidation box from the previous [SidewayZoneConfig.boxBars] candles, narrowed by
 * ATR and requiring touches on both edges. A momentum/volume close outside arms a retest;
 * a rejection candle on falling volume inside the ATR band confirms it. One alert per breakout.
 */
internal fun analyzeSidewayZone(
    candles: List<Candle>,
    config: SidewayZoneConfig = SidewayZoneConfig(),
): SidewayZoneAnalysis {
    val size = candles.size
    val upper = MutableList(size) { Double.NaN }
    val lower = MutableList(size) { Double.NaN }
    val alerts = mutableListOf<SidewayAlert>()
    if (config.boxBars < 2 || size <= config.boxBars) {
        return SidewayZoneAnalysis(upper, lower, alerts)
    }

    val atr = IndicatorMath.atr(candles, config.atrLength)
    val volumeAvg = IndicatorMath.sma(candles.map { it.volume }, config.volumeSmaLength)

    var zoneHigh = Double.NaN
    var zoneLow = Double.NaN
    var direction: AlertDirection? = null
    var breakoutIndex = -1
    var breakoutVolume = 0.0

    fun clearZone() {
        zoneHigh = Double.NaN
        zoneLow = Double.NaN
    }

    for (i in config.boxBars until size) {
        val atrValue = atr[i]
        if (!atrValue.isFinite() || atrValue <= 0.0) continue
        val candle = candles[i]

        val armed = direction
        if (armed != null) {
            upper[i] = zoneHigh
            lower[i] = zoneLow
            if (i - breakoutIndex > config.maxRetestBars) {
                direction = null
                clearZone()
                continue
            }
            val inZone = when (armed) {
                AlertDirection.UP -> candle.low <= zoneHigh + config.retestZoneAtr * atrValue
                AlertDirection.DOWN -> candle.high >= zoneLow - config.retestZoneAtr * atrValue
            }
            val holds = when (armed) {
                AlertDirection.UP -> candle.close > zoneHigh - config.retestHoldAtr * atrValue
                AlertDirection.DOWN -> candle.close < zoneLow + config.retestHoldAtr * atrValue
            }
            val trigger = when (armed) {
                AlertDirection.UP ->
                    bullishRejection(candle) || bullishEngulfing(candles[i - 1], candle)
                AlertDirection.DOWN ->
                    bearishRejection(candle) || bearishEngulfing(candles[i - 1], candle)
            }
            val volumeOk = candle.volume < breakoutVolume
            val structureLost = when (armed) {
                AlertDirection.UP -> candle.close < zoneLow
                AlertDirection.DOWN -> candle.close > zoneHigh
            }
            when {
                inZone && holds && trigger && volumeOk -> {
                    alerts += SidewayAlert(candle.openTime, armed, candle.close)
                    direction = null
                    clearZone()
                }
                structureLost -> {
                    direction = null
                    clearZone()
                }
            }
            continue
        }

        // Box is formed by the candles before the current one, so the current candle can break it.
        val window = candles.subList(i - config.boxBars, i)
        val boxHigh = window.maxOf { it.high }
        val boxLow = window.minOf { it.low }
        val tolerance = config.touchToleranceAtr * atrValue
        val isSideway = boxHigh - boxLow <= config.atrFactor * atrValue &&
            touchesBothEdges(window, boxHigh, boxLow, tolerance, config.minTouches)

        if (isSideway) {
            if (!zoneHigh.isFinite()) {
                zoneHigh = boxHigh
                zoneLow = boxLow
            }
            upper[i] = zoneHigh
            lower[i] = zoneLow
        }
        if (!zoneHigh.isFinite()) continue

        if (candle.close in zoneLow..zoneHigh) {
            upper[i] = zoneHigh
            lower[i] = zoneLow
            continue
        }

        val range = candle.high - candle.low
        val bodyOk = range > 0.0 && abs(candle.close - candle.open) > config.breakoutBodyRatio * range
        val volumeOk = volumeAvg[i].isFinite() &&
            candle.volume > config.breakoutVolumeMultiple * volumeAvg[i]
        if (bodyOk && volumeOk) {
            direction = if (candle.close > zoneHigh) AlertDirection.UP else AlertDirection.DOWN
            breakoutIndex = i
            breakoutVolume = candle.volume
            upper[i] = zoneHigh
            lower[i] = zoneLow
        } else if (!isSideway) {
            clearZone()
        }
    }
    return SidewayZoneAnalysis(upper, lower, alerts)
}

/** Both box edges must be touched at least [minTouches] times within [tolerance]. */
internal fun touchesBothEdges(
    window: List<Candle>,
    boxHigh: Double,
    boxLow: Double,
    tolerance: Double,
    minTouches: Int,
): Boolean {
    val touchesHigh = window.count { it.high >= boxHigh - tolerance }
    val touchesLow = window.count { it.low <= boxLow + tolerance }
    return touchesHigh >= minTouches && touchesLow >= minTouches
}

private fun bullishRejection(candle: Candle): Boolean {
    val range = candle.high - candle.low
    if (range <= 0.0) return false
    val lowerWick = minOf(candle.open, candle.close) - candle.low
    return candle.close >= candle.open && lowerWick >= 0.5 * range
}

private fun bearishRejection(candle: Candle): Boolean {
    val range = candle.high - candle.low
    if (range <= 0.0) return false
    val upperWick = candle.high - maxOf(candle.open, candle.close)
    return candle.close <= candle.open && upperWick >= 0.5 * range
}

private fun bullishEngulfing(prev: Candle, candle: Candle): Boolean =
    prev.close < prev.open && candle.close > candle.open &&
        candle.close >= prev.open && candle.open <= prev.close

private fun bearishEngulfing(prev: Candle, candle: Candle): Boolean =
    prev.close > prev.open && candle.close < candle.open &&
        candle.close <= prev.open && candle.open >= prev.close
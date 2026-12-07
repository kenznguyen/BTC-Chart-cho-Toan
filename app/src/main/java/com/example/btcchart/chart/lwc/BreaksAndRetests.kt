package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle

/** Defaults of Pine "Breaks and Retests [HG]" (HoanGhetti), repaint mode "On". */
internal data class RetestConfig(
    val lookback: Int = 20,
    val barsSinceBreakout: Int = 2,
    val retestValidBars: Int = 2,
)

/** Pivot box edges aligned with the input candles, plus confirmed-retest alerts only. */
internal data class RetestAnalysis(
    val resistanceTop: List<Double>,
    val resistanceBottom: List<Double>,
    val supportTop: List<Double>,
    val supportBottom: List<Double>,
    val alerts: List<SidewayAlert>,
    val breakoutAlerts: List<SidewayAlert> = emptyList(),
)

private data class Box(val top: Double, val bottom: Double, val left: Int)

private data class RetestState(
    var activeBar: Int = -1,
    var active: Boolean = false,
    var value: Double = Double.NaN,
    var extreme: Double = Double.NaN,
    var occurred: Boolean = false,
)

/** Pine `ta.pivothigh(high, len, len)`: confirmed [len] bars after the pivot bar. */
internal fun pivotHighAt(candles: List<Candle>, index: Int, length: Int): Double? {
    if (length <= 0 || index < 2 * length || index >= candles.size) return null
    val pivot = index - length
    val value = candles[pivot].high
    for (i in index - 2 * length..index) {
        if (candles[i].high > value) return null
    }
    return value
}

/** Pine `ta.pivotlow(low, len, len)`. */
internal fun pivotLowAt(candles: List<Candle>, index: Int, length: Int): Double? {
    if (length <= 0 || index < 2 * length || index >= candles.size) return null
    val pivot = index - length
    val value = candles[pivot].low
    for (i in index - 2 * length..index) {
        if (candles[i].low < value) return null
    }
    return value
}

/**
 * Port of the break/retest state machine: a pivot low/high opens a support/resistance box,
 * a close crossover arms a break, and only a confirmed retest inside the limiter alerts.
 */
internal fun analyzeBreaksAndRetests(
    candles: List<Candle>,
    config: RetestConfig = RetestConfig(),
): RetestAnalysis {
    val size = candles.size
    val resistanceTop = MutableList(size) { Double.NaN }
    val resistanceBottom = MutableList(size) { Double.NaN }
    val supportTop = MutableList(size) { Double.NaN }
    val supportBottom = MutableList(size) { Double.NaN }
    val alerts = mutableListOf<SidewayAlert>()
    val breakoutAlerts = mutableListOf<SidewayAlert>()

    var supportBox: Box? = null
    var resistanceBox: Box? = null
    var supportBreakBar = -1
    var resistanceBreakBar = -1
    val supportRetest = RetestState()
    val resistanceRetest = RetestState()
    var previousClose = Double.NaN

    fun fill(box: Box?, tops: MutableList<Double>, bottoms: MutableList<Double>, from: Int, to: Int) {
        if (box == null || from > to) return
        for (i in from..to) {
            tops[i] = box.top
            bottoms[i] = box.bottom
        }
    }

    for (i in candles.indices) {
        val candle = candles[i]
        val bb = config.lookback

        // New pivot closes the old box at the pivot bar and opens a fresh one.
        pivotLowAt(candles, i, bb)?.let { low ->
            val pivot = i - bb
            val adjacent = minOf(candles[pivot - 1].low, candles[pivot + 1].low)
            val next = Box(
                top = maxOf(low, adjacent),
                bottom = minOf(low, adjacent),
                left = pivot,
            )
            // Leave the pivot bar empty so LWC does not join two boxes with a step line.
            supportBox?.let { fill(it, supportTop, supportBottom, it.left, pivot - 1) }
            fill(next, supportTop, supportBottom, pivot + 1, i)
            supportBox = next
            supportBreakBar = -1
            supportRetest.occurred = false
            supportRetest.active = false
        }
        pivotHighAt(candles, i, bb)?.let { high ->
            val pivot = i - bb
            val adjacent = maxOf(candles[pivot - 1].high, candles[pivot + 1].high)
            val next = Box(
                top = maxOf(high, adjacent),
                bottom = minOf(high, adjacent),
                left = pivot,
            )
            resistanceBox?.let { fill(it, resistanceTop, resistanceBottom, it.left, pivot - 1) }
            fill(next, resistanceTop, resistanceBottom, pivot + 1, i)
            resistanceBox = next
            resistanceBreakBar = -1
            resistanceRetest.occurred = false
            resistanceRetest.active = false
        }

        // Repaint "On": close crosses the box edge, confirmed with the previous close.
        val sBox = supportBox
        if (sBox != null && previousClose.isFinite() && supportBreakBar < 0 &&
            previousClose >= sBox.bottom && candle.close < sBox.bottom
        ) {
            supportBreakBar = i
            breakoutAlerts += SidewayAlert(
                candle.openTime,
                AlertDirection.DOWN,
                candle.close,
                isBreakout = true,
            )
        }
        val rBox = resistanceBox
        if (rBox != null && previousClose.isFinite() && resistanceBreakBar < 0 &&
            previousClose <= rBox.top && candle.close > rBox.top
        ) {
            resistanceBreakBar = i
            breakoutAlerts += SidewayAlert(
                candle.openTime,
                AlertDirection.UP,
                candle.close,
                isBreakout = true,
            )
        }

        if (sBox != null && supportBreakBar >= 0 &&
            i - supportBreakBar > config.barsSinceBreakout
        ) {
            updateRetest(
                state = supportRetest,
                active = supportRetestActive(candle, sBox),
                value = candle.low,
                extreme = candle.high,
                deeper = supportRetest.extreme.isFinite() && candle.high > supportRetest.extreme,
                confirmed = candle.close <= supportRetest.value,
                index = i,
                candle = candle,
                direction = AlertDirection.DOWN,
                config = config,
                alerts = alerts,
            )
        }
        if (rBox != null && resistanceBreakBar >= 0 &&
            i - resistanceBreakBar > config.barsSinceBreakout
        ) {
            updateRetest(
                state = resistanceRetest,
                active = resistanceRetestActive(candle, rBox),
                value = candle.high,
                extreme = candle.low,
                deeper = resistanceRetest.extreme.isFinite() && candle.low < resistanceRetest.extreme,
                confirmed = candle.close >= resistanceRetest.value,
                index = i,
                candle = candle,
                direction = AlertDirection.UP,
                config = config,
                alerts = alerts,
            )
        }

        previousClose = candle.close
    }
    return RetestAnalysis(
        resistanceTop,
        resistanceBottom,
        supportTop,
        supportBottom,
        alerts,
        breakoutAlerts,
    )
}

private fun updateRetest(
    state: RetestState,
    active: Boolean,
    value: Double,
    extreme: Double,
    deeper: Boolean,
    confirmed: Boolean,
    index: Int,
    candle: Candle,
    direction: AlertDirection,
    config: RetestConfig,
    alerts: MutableList<SidewayAlert>,
) {
    var event = active && !state.active
    if (deeper) event = active // re-arm when the retest reaches a more extreme edge
    if (event) {
        state.activeBar = index
        state.value = value
        state.extreme = extreme
        state.occurred = false
    }
    state.active = active

    if (state.activeBar < 0) return
    val since = index - state.activeBar
    if (since > 0 && since <= config.retestValidBars && active && confirmed && !state.occurred) {
        alerts += SidewayAlert(candle.openTime, direction, candle.close)
        state.occurred = true
    }
}

private fun supportRetestActive(candle: Candle, box: Box): Boolean {
    val top = box.top
    val bottom = box.bottom
    return (candle.high >= top && candle.close <= bottom) ||
        (candle.high >= top && candle.close >= bottom && candle.close <= top) ||
        (candle.high >= bottom && candle.high <= top) ||
        (candle.high >= bottom && candle.high <= top && candle.close < bottom)
}

private fun resistanceRetestActive(candle: Candle, box: Box): Boolean {
    val top = box.top
    val bottom = box.bottom
    return (candle.low <= bottom && candle.close >= top) ||
        (candle.low <= bottom && candle.close <= top && candle.close >= bottom) ||
        (candle.low <= top && candle.low >= bottom) ||
        (candle.low <= top && candle.low >= bottom && candle.close > top)
}

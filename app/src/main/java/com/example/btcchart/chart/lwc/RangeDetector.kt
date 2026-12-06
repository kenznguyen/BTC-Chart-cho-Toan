package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle

/** Inputs of the Pine "Range Detector [NJ]" script. */
internal data class RangeConfig(
    val toleranceRatio: Double = 0.22,
    val firstConfirmation: Double = 0.70,
    val secondConfirmation: Double = 0.50,
    val confirmationBars: Int = 75,
    val pivotLength: Int = 7,
    val retestWindowBars: Int = 20,
    val retestToleranceRatio: Double = 0.001,
)

/** One bar plus the pivots confirmed on it (pivot value and its original bar index). */
internal data class RangeBar(
    val index: Int,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val openTime: Long = index.toLong(),
    val pivotHigh: Double? = null,
    val pivotLow: Double? = null,
    val pivotBar: Int = index,
)

/** Drawable confirmed-range band plus retest alerts. All lists align with the input bars. */
internal data class RangeAnalysis(
    val upper: List<Double>,
    val lower: List<Double>,
    val upperTolerance: List<Double>,
    val lowerTolerance: List<Double>,
    val alerts: List<SidewayAlert>,
)

/** Pine `ta.pivothigh(high, len, len)`: confirmed [len] bars after the pivot. */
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

/** Builds pivot-annotated bars then runs the ported state machine. */
internal fun analyzeRanges(
    candles: List<Candle>,
    config: RangeConfig = RangeConfig(),
): RangeAnalysis {
    val bars = candles.mapIndexed { index, candle ->
        RangeBar(
            index = index,
            open = candle.open,
            high = candle.high,
            low = candle.low,
            close = candle.close,
            openTime = candle.openTime,
            pivotHigh = pivotHighAt(candles, index, config.pivotLength),
            pivotLow = pivotLowAt(candles, index, config.pivotLength),
            pivotBar = index - config.pivotLength,
        )
    }
    return runRangeStateMachine(bars, config)
}

/**
 * Faithful port of the script's candidate/confirmation/invalidation state machine.
 * A confirmed range is drawn from its first pivot until it is invalidated; after an
 * invalidation a bounded retest of the broken range edge fires one alert.
 */
internal fun runRangeStateMachine(
    bars: List<RangeBar>,
    config: RangeConfig = RangeConfig(),
): RangeAnalysis {
    val size = bars.size
    val upper = MutableList(size) { Double.NaN }
    val lower = MutableList(size) { Double.NaN }
    val upperTolerance = MutableList(size) { Double.NaN }
    val lowerTolerance = MutableList(size) { Double.NaN }
    val alerts = mutableListOf<SidewayAlert>()

    var newHigh = Double.NaN
    var newLow = Double.NaN
    var barsHigh = -1
    var barsLow = -1
    var candidateStartBar = -1
    var resetBar = -1
    var inRange = false
    var reachedFirstConf = false
    var reachedFirstConfBar = -1

    var rangeHigh = Double.NaN
    var rangeLow = Double.NaN
    var rangeStart = -1
    var rangeActive = false

    var breakoutDirection: AlertDirection? = null
    var breakoutBar = -1
    var frozenHigh = Double.NaN
    var frozenLow = Double.NaN

    fun resetCandidate() {
        newHigh = Double.NaN
        newLow = Double.NaN
        barsHigh = -1
        barsLow = -1
        candidateStartBar = -1
        reachedFirstConf = false
        reachedFirstConfBar = -1
        inRange = false
    }

    fun resetAll(index: Int) {
        resetCandidate()
        resetBar = index
        rangeActive = false
        rangeHigh = Double.NaN
        rangeLow = Double.NaN
        rangeStart = -1
    }

    for (bar in bars) {
        val i = bar.index
        val close = bar.close
        val high = bar.high
        val low = bar.low

        // Retest of the edge broken after a confirmed range was invalidated.
        val breakout = breakoutDirection
        if (breakout != null) {
            val tolerance = (frozenHigh - frozenLow) * config.retestToleranceRatio
            val retested = when (breakout) {
                AlertDirection.UP -> close >= frozenHigh && low <= frozenHigh + tolerance
                AlertDirection.DOWN -> close <= frozenLow && high >= frozenLow - tolerance
            }
            val returnedInside = close in frozenLow..frozenHigh
            when {
                i - breakoutBar > config.retestWindowBars -> breakoutDirection = null
                retested -> {
                    alerts += SidewayAlert(bar.openTime, breakout, close)
                    breakoutDirection = null
                }
                returnedInside -> breakoutDirection = null
            }
        }

        val rangeReady = newHigh.isFinite() && newLow.isFinite() && newHigh > newLow
        val rangeSize = if (rangeReady) newHigh - newLow else Double.NaN
        val upperTol = if (rangeReady) newHigh + rangeSize * config.toleranceRatio else Double.NaN
        val lowerTol = if (rangeReady) newLow - rangeSize * config.toleranceRatio else Double.NaN

        if (rangeReady && (close > upperTol || close < lowerTol)) {
            if (inRange && rangeHigh.isFinite()) {
                breakoutDirection = if (close > upperTol) AlertDirection.UP else AlertDirection.DOWN
                breakoutBar = i
                frozenHigh = rangeHigh
                frozenLow = rangeLow
            }
            resetAll(i)
        }

        if (!inRange) {
            val validPivotHigh = bar.pivotHigh != null && (resetBar < 0 || bar.pivotBar >= resetBar)
            val validPivotLow = bar.pivotLow != null && (resetBar < 0 || bar.pivotBar >= resetBar)
            val pivotHigh = bar.pivotHigh
            val pivotLow = bar.pivotLow

            if (!newHigh.isFinite() && !newLow.isFinite()) {
                if (validPivotHigh && !validPivotLow) {
                    newHigh = pivotHigh!!
                    barsHigh = bar.pivotBar
                    candidateStartBar = i
                    reachedFirstConf = false
                    reachedFirstConfBar = -1
                } else if (validPivotLow && !validPivotHigh) {
                    newLow = pivotLow!!
                    barsLow = bar.pivotBar
                    candidateStartBar = i
                    reachedFirstConf = false
                    reachedFirstConfBar = -1
                }
            } else if (newHigh.isFinite() && !newLow.isFinite()) {
                if (validPivotHigh && bar.pivotBar > barsHigh) {
                    newHigh = pivotHigh!!
                    barsHigh = bar.pivotBar
                    candidateStartBar = i
                    reachedFirstConf = false
                    reachedFirstConfBar = -1
                }
                if (validPivotLow && bar.pivotBar > barsHigh) {
                    if (pivotLow!! < newHigh) {
                        newLow = pivotLow
                        barsLow = bar.pivotBar
                    } else {
                        newHigh = Double.NaN
                        barsHigh = -1
                        newLow = pivotLow
                        barsLow = bar.pivotBar
                        candidateStartBar = i
                        reachedFirstConf = false
                        reachedFirstConfBar = -1
                    }
                }
            } else if (newLow.isFinite() && !newHigh.isFinite()) {
                if (validPivotLow && bar.pivotBar > barsLow) {
                    newLow = pivotLow!!
                    barsLow = bar.pivotBar
                    candidateStartBar = i
                    reachedFirstConf = false
                    reachedFirstConfBar = -1
                }
                if (validPivotHigh && bar.pivotBar > barsLow) {
                    if (pivotHigh!! > newLow) {
                        newHigh = pivotHigh
                        barsHigh = bar.pivotBar
                    } else {
                        newLow = Double.NaN
                        barsLow = -1
                        newHigh = pivotHigh
                        barsHigh = bar.pivotBar
                        candidateStartBar = i
                        reachedFirstConf = false
                        reachedFirstConfBar = -1
                    }
                }
            }
        }

        val candidateReady = !inRange && newHigh.isFinite() && newLow.isFinite() && newHigh > newLow
        if (candidateReady) {
            val currentRange = newHigh - newLow
            val secondLevel = newLow + currentRange * config.secondConfirmation
            if (barsHigh < barsLow) {
                val firstLevel = newLow + currentRange * config.firstConfirmation
                if (!reachedFirstConf && high >= firstLevel) {
                    reachedFirstConf = true
                    reachedFirstConfBar = i
                }
                if (reachedFirstConf && i > reachedFirstConfBar && low <= secondLevel) {
                    inRange = true
                }
            } else if (barsLow < barsHigh) {
                val firstLevel = newHigh - currentRange * config.firstConfirmation
                if (!reachedFirstConf && low <= firstLevel) {
                    reachedFirstConf = true
                    reachedFirstConfBar = i
                }
                if (reachedFirstConf && i > reachedFirstConfBar && high >= secondLevel) {
                    inRange = true
                }
            }
        }

        if (!inRange && candidateStartBar >= 0 && i - candidateStartBar >= config.confirmationBars) {
            newHigh = Double.NaN
            newLow = Double.NaN
            barsHigh = -1
            barsLow = -1
            candidateStartBar = -1
            reachedFirstConf = false
            reachedFirstConfBar = -1
            resetBar = i
        }

        if (inRange) {
            if (!rangeActive) {
                rangeActive = true
                rangeHigh = newHigh
                rangeLow = newLow
                rangeStart = minOf(barsHigh, barsLow).coerceAtLeast(0)
                for (k in rangeStart..i) {
                    upper[k] = rangeHigh
                    lower[k] = rangeLow
                    upperTolerance[k] = rangeHigh + (rangeHigh - rangeLow) * config.toleranceRatio
                    lowerTolerance[k] = rangeLow - (rangeHigh - rangeLow) * config.toleranceRatio
                }
            } else {
                upper[i] = rangeHigh
                lower[i] = rangeLow
                upperTolerance[i] = rangeHigh + (rangeHigh - rangeLow) * config.toleranceRatio
                lowerTolerance[i] = rangeLow - (rangeHigh - rangeLow) * config.toleranceRatio
            }
        }
    }
    return RangeAnalysis(upper, lower, upperTolerance, lowerTolerance, alerts)
}
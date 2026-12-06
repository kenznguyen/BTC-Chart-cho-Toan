package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Pure indicator math mirroring the Pine v2 "Swing Tool" script plus Wilder RSI. */
internal object IndicatorMath {

    fun ema(values: List<Double>, length: Int): List<Double> {
        if (values.isEmpty() || length <= 0) return List(values.size) { Double.NaN }
        val alpha = 2.0 / (length + 1)
        val out = MutableList(values.size) { Double.NaN }
        var prev = values.first()
        out[0] = prev
        for (i in 1 until values.size) {
            prev = alpha * values[i] + (1 - alpha) * prev
            out[i] = prev
        }
        return out
    }

    fun wma(values: List<Double>, length: Int): List<Double> {
        if (length <= 0) return List(values.size) { Double.NaN }
        val denominator = length * (length + 1) / 2.0
        return values.indices.map { i ->
            if (i < length - 1) {
                Double.NaN
            } else {
                var weighted = 0.0
                for (k in 0 until length) weighted += values[i - k] * (length - k)
                weighted / denominator
            }
        }
    }

    fun highest(values: List<Double>, length: Int): List<Double> =
        values.indices.map { i ->
            val from = max(0, i - length + 1)
            values.subList(from, i + 1).max()
        }

    fun lowest(values: List<Double>, length: Int): List<Double> =
        values.indices.map { i ->
            val from = max(0, i - length + 1)
            values.subList(from, i + 1).min()
        }

    fun sma(values: List<Double>, length: Int): List<Double> =
        values.indices.map { i ->
            if (length <= 0 || i < length - 1) Double.NaN
            else values.subList(i - length + 1, i + 1).average()
        }

    fun trueRange(candles: List<Candle>): List<Double> =
        candles.indices.map { i ->
            val candle = candles[i]
            val prevClose = if (i > 0) candles[i - 1].close else candle.close
            maxOf(
                candle.high - candle.low,
                kotlin.math.abs(candle.high - prevClose),
                kotlin.math.abs(candle.low - prevClose),
            )
        }

    /** Wilder ATR; NaN until the first [length] true ranges are available. */
    fun atr(candles: List<Candle>, length: Int = 14): List<Double> {
        val tr = trueRange(candles)
        if (length <= 0 || tr.size < length) return List(tr.size) { Double.NaN }
        val out = MutableList(tr.size) { Double.NaN }
        var prev = tr.take(length).average()
        out[length - 1] = prev
        for (i in length until tr.size) {
            prev = (prev * (length - 1) + tr[i]) / length
            out[i] = prev
        }
        return out
    }

    /** Wilder RSI; NaN until the first [length] deltas are available. */
    fun rsi(values: List<Double>, length: Int = 14): List<Double> {
        if (values.size <= length || length <= 0) return List(values.size) { Double.NaN }
        val out = MutableList(values.size) { Double.NaN }
        var gain = 0.0
        var loss = 0.0
        for (i in 1..length) {
            val delta = values[i] - values[i - 1]
            if (delta >= 0) gain += delta else loss -= delta
        }
        var avgGain = gain / length
        var avgLoss = loss / length
        out[length] = rsiValue(avgGain, avgLoss)
        for (i in length + 1 until values.size) {
            val delta = values[i] - values[i - 1]
            avgGain = (avgGain * (length - 1) + max(delta, 0.0)) / length
            avgLoss = (avgLoss * (length - 1) + max(-delta, 0.0)) / length
            out[i] = rsiValue(avgGain, avgLoss)
        }
        return out
    }

    private fun rsiValue(avgGain: Double, avgLoss: Double): Double =
        if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
}

internal enum class SwingBarColor { LIME, RED, GREEN, ORANGE }

/** All Swing Tool visible outputs, aligned index-for-index with the input candles. */
internal data class SwingToolResult(
    val signalMA: List<Double>,
    val pacLow: List<Double>,
    val pacClose: List<Double>,
    val pacHigh: List<Double>,
    val buy: List<Boolean>,
    val sell: List<Boolean>,
    val barColors: List<SwingBarColor>,
)

internal fun rsiSeries(candles: List<Candle>, length: Int = 14): List<Double> =
    IndicatorMath.rsi(candles.map { it.close }, length)

internal fun swingTool(
    candles: List<Candle>,
    pacLength: Int = 34,
    signalLength: Int = 89,
): SwingToolResult {
    val size = candles.size
    val close = candles.map { it.close }
    val open = candles.map { it.open }
    val high = candles.map { it.high }
    val low = candles.map { it.low }

    val pacLow = IndicatorMath.ema(low, pacLength)
    val pacClose = IndicatorMath.ema(close, pacLength)
    val pacHigh = IndicatorMath.ema(high, pacLength)
    val signalMA = IndicatorMath.ema(close, signalLength)

    // Hull momentum drives nothing that is plotted except the barcolor fallback condition.
    val half = IndicatorMath.wma(close, 45)
    val full = IndicatorMath.wma(close, 89)
    val rawDiff = close.indices.map { if (half[it].isNaN() || full[it].isNaN()) Double.NaN else 2 * half[it] - full[it] }
    val hull = IndicatorMath.wma(rawDiff, 9)

    val macd = IndicatorMath.ema(close, 12).zip(IndicatorMath.ema(close, 26)) { f, s -> f - s }
    val signal = IndicatorMath.ema(macd, 9)
    val delta = macd.zip(signal) { m, s -> m - s }

    val h = IndicatorMath.highest(close, 5)
    val l = IndicatorMath.lowest(close, 5)
    var hpivot = Double.NaN
    var lpivot = Double.NaN
    var hisup = 0.0
    var hisdown = 0.0
    var conBuy = 1.0
    var conBuy1 = 1.0
    var conSell = 1.0
    var conSell1 = 1.0

    val buy = MutableList(size) { false }
    val sell = MutableList(size) { false }
    val barColors = MutableList(size) { SwingBarColor.ORANGE }

    for (i in 0 until size) {
        val h1 = if (i < 5 || h[i] == h[i - 5]) h[i] else Double.NaN
        val l1 = if (i < 5 || l[i] == l[i - 5]) l[i] else Double.NaN
        if (!h1.isNaN()) hpivot = h1
        if (!l1.isNaN()) lpivot = l1

        val prevDelta = if (i > 0) delta[i - 1] else Double.NaN
        val d = delta[i]
        hisup = when {
            !prevDelta.isNaN() && d > prevDelta && d > 0 -> 1.0
            !prevDelta.isNaN() && d < prevDelta -> -1.0
            else -> hisup
        }
        hisdown = when {
            !prevDelta.isNaN() && d < prevDelta && d < 0 -> 1.0
            !prevDelta.isNaN() && d > prevDelta -> -1.0
            else -> hisdown
        }
        barColors[i] = when {
            hisup == 1.0 && macd[i] > 0 -> SwingBarColor.LIME
            hisdown == 1.0 && macd[i] < 0 -> SwingBarColor.RED
            hisup == -1.0 && macd[i] > 0 -> SwingBarColor.GREEN
            else -> SwingBarColor.ORANGE
        }

        val prevClose = if (i > 0) close[i - 1] else Double.NaN
        val prevHpivot = hpivot
        val prevLpivot = lpivot
        val prevPacC = if (i > 0) pacClose[i - 1] else Double.NaN
        val prevSignal = if (i > 0) signalMA[i - 1] else Double.NaN
        val prevOpen = if (i > 0) open[i - 1] else Double.NaN
        val prevBuy = conBuy
        val prevBuy1 = conBuy1
        val prevSell = conSell
        val prevSell1 = conSell1

        conBuy = when {
            close[i] < lpivot || (low[i] < pacClose[i] && open[i] > pacClose[i]) -> 1.0
            !prevClose.isNaN() && prevClose > prevHpivot -> -1.0
            else -> prevBuy
        }
        conBuy1 = when {
            low[i] < signalMA[i] && low[i] < pacLow[i] -> 1.0
            !prevClose.isNaN() && prevClose > prevHpivot && prevClose > prevSignal &&
                prevBuy == 1.0 && prevClose > prevOpen && prevClose > prevPacC -> -1.0
            else -> prevBuy1
        }
        conSell = when {
            close[i] > hpivot || (high[i] > pacClose[i] && open[i] < pacClose[i]) -> 1.0
            !prevClose.isNaN() && prevClose < prevLpivot -> -1.0
            else -> prevSell
        }
        conSell1 = when {
            high[i] > signalMA[i] && high[i] > pacHigh[i] -> 1.0
            !prevClose.isNaN() && prevClose < prevLpivot && prevClose < prevSignal &&
                prevSell == 1.0 && prevClose < prevOpen && prevClose < prevPacC -> -1.0
            else -> prevSell1
        }

        val longb = close[i] > hpivot && close[i] > signalMA[i] && conBuy == 1.0 &&
            close[i] > open[i] && close[i] > pacClose[i]
        val shortb = close[i] < lpivot && close[i] < signalMA[i] && conSell == 1.0 &&
            close[i] < open[i] && close[i] < pacClose[i]
        buy[i] = longb && close[i] > signalMA[i] && conBuy1 == 1.0
        sell[i] = shortb && close[i] < signalMA[i] && conSell1 == 1.0
    }

    return SwingToolResult(signalMA, pacLow, pacClose, pacHigh, buy, sell, barColors)
}
package com.example.btcchart.chart.webview

import com.example.btcchart.chart.lwc.AlertMode
import com.example.btcchart.chart.lwc.LwcCandle
import com.example.btcchart.chart.lwc.RetestAnalysis
import com.example.btcchart.chart.lwc.SwingBarColor
import com.example.btcchart.chart.lwc.SwingToolResult

/** Everything the WebView needs for one update, kept independent of the chart library API. */
internal data class ChartPayloadData(
    val candles: List<LwcCandle>,
    val swing: SwingToolResult,
    val rsi: List<Double>,
    val retests: RetestAnalysis,
    val pacVisible: Boolean,
    val rsiVisible: Boolean,
    val boxesVisible: Boolean,
    val barColorsEnabled: Boolean,
    val volumeAverage: List<Double>,
    val volumeFlags: List<Int>,
    val lastClose: Double?,
    val alertMode: AlertMode,
    val dark: Boolean = false,
    /** False sends only [tailStart]..last for the price/indicator series; JS then updates in place. */
    val full: Boolean = true,
    val tailStart: Int = 0,
    /** Optional cached candle time → index map; rebuilt from [candles] when absent. */
    val labelIndices: Map<Long, Int>? = null,
)

private fun StringBuilder.numbers(values: List<Number>, from: Int = 0) {
    for (i in from until values.size) {
        if (i > from) append(',')
        append(values[i].toString())
    }
}

private fun StringBuilder.doubles(values: List<Double>, from: Int = 0) {
    append('[')
    for (i in from until values.size) {
        if (i > from) append(',')
        if (values[i].isFinite()) append(values[i].toString()) else append("null")
    }
    append(']')
}

/** Simple moving average used by the FxCanli-style volume logic (20 bars). */
internal fun volumeSma(values: List<Double>, length: Int = 20): List<Double> =
    values.indices.map { i ->
        if (length <= 0 || i < length - 1) Double.NaN
        else values.subList(i - length + 1, i + 1).average()
    }

/** Population standard deviation over the same window as [volumeSma]. */
internal fun volumeStdDev(values: List<Double>, length: Int = 20): List<Double> =
    values.indices.map { i ->
        if (length <= 0 || i < length - 1) Double.NaN
        else {
            val window = values.subList(i - length + 1, i + 1)
            val mean = window.average()
            kotlin.math.sqrt(window.sumOf { (it - mean) * (it - mean) } / length)
        }
    }

/** Wilder ATR over chart candles, aligned with the histogram inputs. */
internal fun volumeAtr(candles: List<LwcCandle>, length: Int = 14): List<Double> {
    val ranges = candles.indices.map { i ->
        val c = candles[i]
        val previousClose = if (i > 0) candles[i - 1].close else c.close
        maxOf(c.high - c.low, kotlin.math.abs(c.high - previousClose), kotlin.math.abs(c.low - previousClose))
    }
    if (length <= 0 || ranges.size < length) return List(ranges.size) { Double.NaN }
    val out = MutableList(ranges.size) { Double.NaN }
    var previous = ranges.take(length).average()
    out[length - 1] = previous
    for (i in length until ranges.size) {
        previous = (previous * (length - 1) + ranges[i]) / length
        out[i] = previous
    }
    return out
}

/** 0 = normal, 1 = whale, 2 = ultra high, 3 = ultra high with absorption warning. */
internal fun volumeSignalCodes(
    volumes: List<Double>,
    averages: List<Double>,
    deviations: List<Double>,
    atr: List<Double>,
    bodies: List<Double>,
): List<Int> = volumes.indices.map { i ->
    val average = averages.getOrNull(i) ?: Double.NaN
    val deviation = deviations.getOrNull(i) ?: Double.NaN
    val range = atr.getOrNull(i) ?: Double.NaN
    when {
        !average.isFinite() || !deviation.isFinite() || !range.isFinite() -> 0
        volumes[i] > average + 2.5 * deviation && bodies[i] < 0.3 * range -> 3
        volumes[i] > average + 2.5 * deviation -> 2
        volumes[i] > average + 1.5 * deviation -> 1
        else -> 0
    }
}

/** One continuous box edge pair; [from]/[to] are candle indices. */
internal data class BoxSegment(
    val resistance: Boolean,
    val from: Int,
    val to: Int,
    val top: Double,
    val bottom: Double,
)

/** Splits per-candle box edges into runs of equal levels, ignoring NaN gaps. */
internal fun boxSegments(top: List<Double>, bottom: List<Double>, resistance: Boolean): List<BoxSegment> {
    val result = mutableListOf<BoxSegment>()
    var start = -1
    var currentTop = Double.NaN
    var currentBottom = Double.NaN
    for (i in top.indices) {
        val high = top[i]
        val low = bottom.getOrNull(i) ?: Double.NaN
        val valid = high.isFinite() && low.isFinite()
        when {
            valid && (start < 0 || high != currentTop || low != currentBottom) -> {
                if (start >= 0) result += BoxSegment(resistance, start, i - 1, currentTop, currentBottom)
                start = i
                currentTop = high
                currentBottom = low
            }
            !valid && start >= 0 -> {
                result += BoxSegment(resistance, start, i - 1, currentTop, currentBottom)
                start = -1
            }
        }
    }
    if (start >= 0) {
        result += BoxSegment(resistance, start, top.lastIndex, currentTop, currentBottom)
    }
    return result
}

private fun barColorCode(candle: LwcCandle, swing: SwingToolResult, index: Int, enabled: Boolean): Int =
    if (enabled) {
        when (swing.barColors.getOrNull(index)) {
            SwingBarColor.LIME -> 2
            SwingBarColor.RED -> 3
            SwingBarColor.GREEN -> 4
            SwingBarColor.ORANGE -> 5
            null -> if (candle.close >= candle.open) 0 else 1
        }
    } else if (candle.close >= candle.open) 0 else 1

/** Builds the JSON passed to `App.update(...)`; NaN becomes null so JS can emit whitespace data. */
internal fun buildChartPayload(data: ChartPayloadData): String = buildString {
    val from = if (data.full) 0 else data.tailStart.coerceIn(0, data.candles.size)
    append("{\"full\":").append(data.full)
    append(",\"dark\":").append(data.dark)
    append(",\"times\":[")
    numbers(data.candles.map { it.time / 1_000L })
    append("],\"candles\":[")
    data.candles.forEachIndexed { i, candle ->
        if (i < from) return@forEachIndexed
        if (i > from) append(',')
        append('[')
        numbers(listOf(candle.open, candle.high, candle.low, candle.close))
        append(',')
        append(barColorCode(candle, data.swing, i, data.barColorsEnabled))
        append(']')
    }
    append("],\"volumes\":[")
    numbers(data.candles.map { it.volume }, from)
    append("],\"volumeAvg\":")
    doubles(data.volumeAverage, from)
    append(",\"volumeFlags\":[")
    data.volumeFlags.forEachIndexed { i, flag ->
        if (i < from) return@forEachIndexed
        if (i > from) append(',')
        append(flag)
    }
    append("],\"lines\":{")
    append("\"pacLow\":"); doubles(data.swing.pacLow, from)
    append(",\"pacClose\":"); doubles(data.swing.pacClose, from)
    append(",\"pacHigh\":"); doubles(data.swing.pacHigh, from)
    append(",\"signal\":"); doubles(data.swing.signalMA, from)
    append(",\"rsi\":"); doubles(data.rsi, from)
    append("},\"visible\":{")
    append("\"pac\":").append(data.pacVisible)
    append(",\"rsi\":").append(data.rsiVisible)
    append(",\"boxes\":").append(data.boxesVisible)
    append("},\"boxes\":[")
    val segments = boxSegments(data.retests.resistanceTop, data.retests.resistanceBottom, true) +
        boxSegments(data.retests.supportTop, data.retests.supportBottom, false)
    segments.sortedBy { it.from }.forEachIndexed { i, box ->
        if (i > 0) append(',')
        append('[')
        append(if (box.resistance) 1 else 0).append(',')
        append(box.from).append(',').append(box.to).append(',')
        numbers(listOf(box.top, box.bottom))
        append(']')
    }
    append("],\"labels\":[")
    var firstLabel = true
    val indices = data.labelIndices
        ?: data.candles.map { it.time }.withIndex().associate { (i, time) -> time to i }
    val showRetests = data.alertMode == AlertMode.RETEST || data.alertMode == AlertMode.BOTH
    val showBreakouts = data.alertMode == AlertMode.BREAKOUT || data.alertMode == AlertMode.BOTH
    val labels = buildList {
        if (showRetests) {
            data.retests.alerts.forEach { alert -> indices[alert.openTime]?.let { add(it to 2) } } // 2 = Re
        }
        if (showBreakouts) {
            data.retests.breakoutAlerts.forEach { alert -> indices[alert.openTime]?.let { add(it to 1) } } // 1 = Br
        }
    }.sortedWith(compareBy({ it.first }, { it.second }))
    labels.forEach { (index, code) ->
        if (!firstLabel) append(',')
        firstLabel = false
        append('[').append(index).append(',').append(code).append(']')
    }
    append("],\"lastClose\":")
    if (data.lastClose != null && data.lastClose.isFinite()) {
        append(data.lastClose.toString())
    } else {
        append("null")
    }
    append('}')
}

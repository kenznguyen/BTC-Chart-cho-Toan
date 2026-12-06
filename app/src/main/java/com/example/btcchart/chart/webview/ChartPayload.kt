package com.example.btcchart.chart.webview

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
    val markersEnabled: Boolean,
    val lastClose: Double?,
)

private fun StringBuilder.numbers(values: List<Number>) {
    values.forEachIndexed { i, value ->
        if (i > 0) append(',')
        append(value.toString())
    }
}

private fun StringBuilder.doubles(values: List<Double>) {
    append('[')
    values.forEachIndexed { i, value ->
        if (i > 0) append(',')
        if (value.isFinite()) append(value.toString()) else append("null")
    }
    append(']')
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
    append("{\"times\":[")
    numbers(data.candles.map { it.time / 1_000L })
    append("],\"candles\":[")
    data.candles.forEachIndexed { i, candle ->
        if (i > 0) append(',')
        append('[')
        numbers(listOf(candle.open, candle.high, candle.low, candle.close))
        append(',')
        append(barColorCode(candle, data.swing, i, data.barColorsEnabled))
        append(']')
    }
    append("],\"lines\":{")
    append("\"pacLow\":"); doubles(data.swing.pacLow)
    append(",\"pacClose\":"); doubles(data.swing.pacClose)
    append(",\"pacHigh\":"); doubles(data.swing.pacHigh)
    append(",\"signal\":"); doubles(data.swing.signalMA)
    append(",\"resTop\":"); doubles(data.retests.resistanceTop)
    append(",\"resBottom\":"); doubles(data.retests.resistanceBottom)
    append(",\"supTop\":"); doubles(data.retests.supportTop)
    append(",\"supBottom\":"); doubles(data.retests.supportBottom)
    append(",\"rsi\":"); doubles(data.rsi)
    append("},\"visible\":{")
    append("\"pac\":").append(data.pacVisible)
    append(",\"rsi\":").append(data.rsiVisible)
    append(",\"boxes\":").append(data.boxesVisible)
    append("},\"markers\":[")
    var first = true
    data.candles.indices.forEach { i ->
        val kind = when {
            data.markersEnabled && data.swing.buy.getOrElse(i) { false } -> 0
            data.markersEnabled && data.swing.sell.getOrElse(i) { false } -> 1
            else -> null
        }
        if (kind != null) {
            if (!first) append(',')
            first = false
            append('[').append(i).append(',').append(kind).append(']')
        }
    }
    append("],\"lastClose\":")
    if (data.lastClose != null && data.lastClose.isFinite()) {
        append(data.lastClose.toString())
    } else {
        append("null")
    }
    append('}')
}

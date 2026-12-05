package com.example.btcchart.chart

import androidx.compose.runtime.Composable
import com.example.btcchart.domain.Timeframe
import com.patrykandpatrick.vico.compose.cartesian.marker.CandlestickCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.common.component.TextComponent

/** Pure label builder for a tapped candlestick. */
internal fun formatMarkerValues(
    opening: Double,
    high: Double,
    low: Double,
    close: Double,
    openTimeMs: Long?,
    interval: Timeframe?,
): String {
    val values = "O ${formatAxisPrice(opening)}  H ${formatAxisPrice(high)}  " +
        "L ${formatAxisPrice(low)}  C ${formatAxisPrice(close)}"
    val time = if (openTimeMs != null && interval != null) "  ${formatAxisTime(openTimeMs, interval)}" else ""
    return values + time
}

/** Vico tap marker reading only the documented candlestick target and synchronized extras. */
@Composable
internal fun rememberOhlcMarker(): DefaultCartesianMarker =
    rememberDefaultCartesianMarker(
        label = TextComponent(lineCount = 1),
        valueFormatter = DefaultCartesianMarker.ValueFormatter { context, targets ->
            val target = targets.firstOrNull() as? CandlestickCartesianLayerMarkerTarget
                ?: return@ValueFormatter ""
            val entry = target.entry
            val extras = context.model.extraStore.getOrNull(CandleChartModel.TimeAxisKey)
            formatMarkerValues(
                opening = entry.opening,
                high = entry.high,
                low = entry.low,
                close = entry.closing,
                openTimeMs = extras?.openTimes?.getOrNull(entry.x.toInt()),
                interval = extras?.interval,
            )
        },
    )

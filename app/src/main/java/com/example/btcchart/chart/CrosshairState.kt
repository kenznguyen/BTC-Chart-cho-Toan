package com.example.btcchart.chart

/** Pure anchor data for the active marker: x index, canvas y and the synchronized candle time. */
internal data class CrosshairAnchor(
    val x: Double,
    val canvasY: Float,
    val openTime: Long?,
)

internal fun anchorFromValues(
    x: Double,
    canvasY: Float,
    extras: CandleChartModel.TimeAxisExtras?,
): CrosshairAnchor? =
    if (x.isFinite() && canvasY.isFinite()) {
        CrosshairAnchor(x = x, canvasY = canvasY, openTime = openTimeForX(extras, x))
    } else {
        null
    }

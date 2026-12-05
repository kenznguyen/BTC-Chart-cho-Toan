package com.example.btcchart.chart

import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.Zoom

/** Vị trí mặc định khi mở hoặc bấm Reset: nến mới nhất, zoom nội dung. */
internal data class ChartResetTarget(
    val scroll: Scroll.Absolute,
    val zoom: Zoom,
    val scrollName: String = "End",
    val zoomName: String = "Content",
)

internal fun resetTarget(): ChartResetTarget = ChartResetTarget(
    scroll = Scroll.Absolute.End,
    zoom = Zoom.Content,
)

/** Chỉ tự follow khi user còn đứng ở đầu nến mới nhất. */
internal fun shouldFollowLatest(
    scrollValue: Float,
    maxValue: Float,
    userPinnedLatest: Boolean,
): Boolean = userPinnedLatest && (maxValue - scrollValue) <= FOLLOW_EDGE_PX

internal const val FOLLOW_EDGE_PX: Float = 2f

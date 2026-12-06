package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle

/** Default/Reset view shows the latest [DEFAULT_VISIBLE] candles (or all when fewer). */
internal const val DEFAULT_VISIBLE = 500

internal fun initialRange(total: Int): IntRange {
    if (total <= 0) return IntRange.EMPTY
    val start = maxOf(0, total - DEFAULT_VISIBLE)
    return start until total
}

/** Follow the newest candle only while pinned and at the latest logical edge. */
internal fun shouldFollowLatest(logicalEdge: Double, maxLogical: Double, pinned: Boolean): Boolean =
    pinned && (maxLogical - logicalEdge) <= FOLLOW_EDGE

internal const val FOLLOW_EDGE = 0.5

/** Candle whose openTime matches [time], or null. */
internal fun candleAtTime(candles: List<Candle>, time: Long): Candle? =
    candles.firstOrNull { it.openTime == time }
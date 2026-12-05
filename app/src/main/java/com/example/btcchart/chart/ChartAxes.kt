package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe

/** Maps a Vico x value to the synchronized candle open time, or null when out of range. */
internal fun openTimeForX(extras: CandleChartModel.TimeAxisExtras?, x: Double): Long? {
    if (extras == null || x < 0.0 || !x.isFinite()) return null
    return extras.openTimes.getOrNull(x.toInt())
}

/** Nhãn trục giá: cố định 2 chữ số, không bao giờ crash với giá không hợp lệ. */
internal fun formatAxisPrice(value: Double): String = ChartFormatters.price(value)

/** Nhãn trục thời gian UTC có ngày tháng: dd/MM HH:mm cho intraday, dd/MM cho khung ngày. */
internal fun formatAxisDateTime(openTimeMs: Long, interval: Timeframe): String =
    ChartFormatters.dateTime(openTimeMs, interval == Timeframe.D1)

/** Nhãn dùng cho trục thời gian: luôn có ngày tháng. */
internal fun formatAxisLabel(openTimeMs: Long, interval: Timeframe): String =
    formatAxisDateTime(openTimeMs, interval)

/** Nhãn trục thời gian UTC: HH:mm cho intraday, MM/dd cho khung ngày. */
internal fun formatAxisTime(openTimeMs: Long, interval: Timeframe): String = when (interval) {
    Timeframe.D1 -> ChartFormatters.dateTime(openTimeMs, daily = true)
    else -> ChartFormatters.timeOnly(openTimeMs)
}

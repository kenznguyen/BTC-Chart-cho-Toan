package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Maps a Vico x value to the synchronized candle open time, or null when out of range. */
internal fun openTimeForX(extras: CandleChartModel.TimeAxisExtras?, x: Double): Long? {
    if (extras == null || x < 0.0 || !x.isFinite()) return null
    return extras.openTimes.getOrNull(x.toInt())
}

/** Nhãn trục giá: cố định 2 chữ số, không bao giờ crash với giá không hợp lệ. */
internal fun formatAxisPrice(value: Double): String =
    if (value.isFinite()) String.format(Locale.US, "%.2f", value) else "--"

/** Nhãn trục thời gian UTC có ngày tháng: dd/MM HH:mm cho intraday, dd/MM cho khung ngày. */
internal fun formatAxisDateTime(openTimeMs: Long, interval: Timeframe): String {
    val pattern = if (interval == Timeframe.D1) "dd/MM" else "dd/MM HH:mm"
    val formatter = SimpleDateFormat(pattern, Locale.US)
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    calendar.timeInMillis = openTimeMs
    return formatter.format(calendar.time)
}

/** Nhãn dùng cho trục thời gian: luôn có ngày tháng. */
internal fun formatAxisLabel(openTimeMs: Long, interval: Timeframe): String =
    formatAxisDateTime(openTimeMs, interval)

/** Nhãn trục thời gian UTC: HH:mm cho intraday, MM/dd cho khung ngày. */
internal fun formatAxisTime(openTimeMs: Long, interval: Timeframe): String {
    val pattern = if (interval == Timeframe.D1) "MM/dd" else "HH:mm"
    val formatter = SimpleDateFormat(pattern, Locale.US)
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    calendar.timeInMillis = openTimeMs
    return formatter.format(calendar.time)
}

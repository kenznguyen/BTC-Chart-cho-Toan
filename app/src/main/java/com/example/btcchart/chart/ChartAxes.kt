package com.example.btcchart.chart

import com.example.btcchart.domain.Timeframe
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Nhãn trục giá: cố định 2 chữ số, không bao giờ crash với giá không hợp lệ. */
internal fun formatAxisPrice(value: Double): String =
    if (value.isFinite()) String.format(Locale.US, "%.2f", value) else "--"

/** Nhãn trục thời gian UTC: HH:mm cho intraday, MM/dd cho khung ngày. */
internal fun formatAxisTime(openTimeMs: Long, interval: Timeframe): String {
    val pattern = if (interval == Timeframe.D1) "MM/dd" else "HH:mm"
    val formatter = SimpleDateFormat(pattern, Locale.US)
    formatter.timeZone = TimeZone.getTimeZone("UTC")
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    calendar.timeInMillis = openTimeMs
    return formatter.format(calendar.time)
}

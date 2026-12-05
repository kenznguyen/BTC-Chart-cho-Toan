package com.example.btcchart.chart

import com.example.btcchart.domain.Candle
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Cached, thread-local formatters: Vico calls axis formatters on every label/draw. */
internal object ChartFormatters {
    private val utc = TimeZone.getTimeZone("UTC")

    private val price = object : ThreadLocal<DecimalFormat>() {
        override fun initialValue(): DecimalFormat =
            DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
    }

    private val dateTime = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("dd/MM HH:mm", Locale.US).apply { timeZone = utc }
    }

    private val day = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("dd/MM", Locale.US).apply { timeZone = utc }
    }

    private val timeOnly = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = utc }
    }

    private val calendar = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance(utc)
    }

    fun price(value: Double): String =
        if (value.isFinite()) price.get()!!.format(value) else "--"

    fun dateTime(openTimeMs: Long, daily: Boolean): String {
        val instant = calendar.get()!!
        instant.timeInMillis = openTimeMs
        val formatter = if (daily) day.get()!! else dateTime.get()!!
        return formatter.format(instant.time)
    }

    fun timeOnly(openTimeMs: Long): String {
        val instant = calendar.get()!!
        instant.timeInMillis = openTimeMs
        return timeOnly.get()!!.format(instant.time)
    }

    fun volume(value: Double): String {
        if (!value.isFinite() || value <= 0.0) return "0"
        return when {
            value >= 1_000_000_000.0 -> "${decimal(value / 1_000_000_000.0)}B"
            value >= 1_000_000.0 -> "${decimal(value / 1_000_000.0)}M"
            value >= 1_000.0 -> "${decimal(value / 1_000.0)}K"
            else -> decimal(value)
        }
    }

    private fun decimal(value: Double): String =
        DecimalFormat("0.#", DecimalFormatSymbols(Locale.US)).format(value)
}

internal fun formatVolume(value: Double): String = ChartFormatters.volume(value)

internal fun volume24h(candles: List<Candle>, nowMs: Long): Double {
    val since = nowMs - 24L * 60L * 60L * 1000L
    return candles.filter { it.isClosed && it.closeTime in (since + 1)..nowMs }
        .fold(0.0) { total, candle -> total + candle.volume }
        .takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
}

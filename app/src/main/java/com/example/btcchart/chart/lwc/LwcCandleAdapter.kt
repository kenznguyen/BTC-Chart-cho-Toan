package com.example.btcchart.chart.lwc

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.CandleMerger

/** Pure, chart-library-agnostic candle for the Lightweight Charts adapter. */
internal data class LwcCandle(
    val time: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
)

/** Sorted/deduped candles, non-finite filtered, no volume in the price series. */
internal fun toLwcCandles(candles: List<Candle>): List<LwcCandle> =
    CandleMerger.merge(emptyList(), candles)
        .filter {
            it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite()
        }
        .map { LwcCandle(it.openTime, it.open, it.high, it.low, it.close) }

/** Last finite close after the same ordering/dedupe, or null when empty. */
internal fun latestClose(candles: List<Candle>): Double? =
    toLwcCandles(candles).lastOrNull()?.close
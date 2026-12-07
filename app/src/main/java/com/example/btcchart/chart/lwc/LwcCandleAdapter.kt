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
    val volume: Double = 0.0,
)

/** Sorted/deduped candles, the single ordering used by every chart series. */
internal fun orderedCandles(candles: List<Candle>): List<Candle> =
    CandleMerger.merge(emptyList(), candles)

/** Drops candles the chart cannot render. Every overlay must use this same list. */
internal fun validCandles(candles: List<Candle>): List<Candle> =
    candles.filter {
        it.open.isFinite() && it.high.isFinite() && it.low.isFinite() && it.close.isFinite() &&
            it.volume.isFinite()
    }

internal fun toLwcCandle(candle: Candle): LwcCandle =
    LwcCandle(candle.openTime, candle.open, candle.high, candle.low, candle.close, candle.volume)

/** Ordered candles as chart values, non-finite filtered, no volume in the price series. */
internal fun toLwcCandles(candles: List<Candle>): List<LwcCandle> =
    validCandles(orderedCandles(candles)).map(::toLwcCandle)

/** Last finite close after the same ordering/dedupe, or null when empty. */
internal fun latestClose(candles: List<Candle>): Double? =
    toLwcCandles(candles).lastOrNull()?.close

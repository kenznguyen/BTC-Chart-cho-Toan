package com.example.btcchart.chart

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.CandleMerger
import com.example.btcchart.domain.Timeframe
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.candlestickModel
import com.patrykandpatrick.vico.compose.common.data.ExtraStore

/** Pure App → Vico chart-model conversion. No Vico types leak into domain/data/UI state. */
object CandleChartModel {

    /** Time-axis extras, stored in the Vico model transaction alongside candle series. */
    data class TimeAxisExtras(val openTimes: List<Long>, val interval: Timeframe)

    val TimeAxisKey = ExtraStore.Key<TimeAxisExtras>()
    data class LastPriceExtras(val price: Double, val isUp: Boolean)

    val LastPriceKey = ExtraStore.Key<LastPriceExtras>()

    /**
     * OHLC arrays for one candlestick layer. Volume stays in the domain model; Vico's
     * candlestick model accepts OHLC (plus optional x) only.
     */
    data class Series(
        val x: List<Double>,
        val opening: List<Double>,
        val closing: List<Double>,
        val low: List<Double>,
        val high: List<Double>,
    )

    /**
     * Snapshots the candles into a stable, chronologically ordered series: duplicates by
     * (symbol, interval, openTime) are already removed by [CandleMerger], and x is the
     * chronological index so a missing candle never produces a fake time gap in the chart.
     */
    fun orderedCandles(candles: List<Candle>): List<Candle> =
        CandleMerger.merge(emptyList(), candles)

    fun timeAxisExtras(candles: List<Candle>): TimeAxisExtras {
        val ordered = orderedCandles(candles)
        return TimeAxisExtras(
            openTimes = ordered.map { it.openTime },
            interval = ordered.firstOrNull()?.interval ?: Timeframe.M1,
        )
    }

    fun toVicoCandles(candles: List<Candle>): Series {
        val ordered = orderedCandles(candles)
        return Series(
            x = ordered.indices.map { it.toDouble() },
            opening = ordered.map { it.open },
            closing = ordered.map { it.close },
            low = ordered.map { it.low },
            high = ordered.map { it.high },
        )
    }
}

/**
 * Submits one non-empty snapshot to the producer, or does nothing for an empty snapshot.
 * [runTransaction] is suspending and serializes updates; Vico generates the model off the main
 * thread, so the series is computed here, before the transaction, and only immutable lists are
 * read inside it. The producer is owned by the ViewModel and is never replaced.
 */
suspend fun CartesianChartModelProducer.updateCandles(candles: List<Candle>) {
    // Vico rejects an empty candlestick Series. An empty snapshot means "no data yet / cleared";
    // it must leave the producer untouched instead of submitting an invalid model.
    if (candles.isEmpty()) return
    val ordered = CandleChartModel.orderedCandles(candles)
    val series = CandleChartModel.toVicoCandles(candles)
    runTransaction {
        extras { store ->
            store[CandleChartModel.TimeAxisKey] = CandleChartModel.TimeAxisExtras(
                openTimes = ordered.map { it.openTime },
                interval = ordered.first().interval,
            )
            lastPriceInfo(ordered)?.let { info ->
                store[CandleChartModel.LastPriceKey] = CandleChartModel.LastPriceExtras(
                    price = info.first,
                    isUp = info.second,
                )
            }
        }
        candlestickModel(
            x = series.x,
            opening = series.opening,
            closing = series.closing,
            low = series.low,
            high = series.high,
        )
    }
}

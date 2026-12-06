package com.example.btcchart.chart.lwc

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.example.btcchart.R
import com.example.btcchart.domain.Candle
import com.tradingview.lightweightcharts.api.chart.models.color.toIntColor
import com.tradingview.lightweightcharts.api.exception.ChartBridgeException
import com.tradingview.lightweightcharts.api.interfaces.SeriesApi
import com.tradingview.lightweightcharts.api.options.models.candlestickSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.chartOptions
import com.tradingview.lightweightcharts.api.options.models.layoutOptions
import com.tradingview.lightweightcharts.api.options.models.priceLineOptions
import com.tradingview.lightweightcharts.api.options.models.timeScaleOptions
import com.tradingview.lightweightcharts.api.series.common.PriceLine
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.LogicalRange
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.view.ChartsView

private val UP = 0xFF26A69A.toInt().toIntColor()
private val DOWN = 0xFFEF5350.toInt().toIntColor()

/** LWC treats numeric time as Unix seconds; app candles are epoch milliseconds. */
internal fun toCandlestickData(candles: List<LwcCandle>): List<CandlestickData> =
    candles.map {
        val color = if (it.close >= it.open) UP else DOWN
        CandlestickData(
            time = Time.Utc(it.time / 1000L),
            open = it.open.toFloat(),
            high = it.high.toFloat(),
            low = it.low.toFloat(),
            close = it.close.toFloat(),
            color = color,
            borderColor = color,
            wickColor = color,
        )
    }

private fun ChartsView.applyDefaultRange(total: Int) {
    val range = initialRange(total)
    if (!range.isEmpty()) {
        api.timeScale.setVisibleLogicalRange(
            LogicalRange(range.first.toFloat(), (range.last + 1).toFloat()),
        )
    }
}

/**
 * Hosts TradingView Lightweight Charts. The library owns crosshair, tooltip, price/time axes,
 * pan and pinch; this composable feeds candle snapshots, a single last-price line, and the
 * 80-candle default/Reset viewport. WebView bridge errors are surfaced, never allowed to crash
 * the main thread. [resetRequest] is an incrementing token: any change resets to latest 80.
 */
@Composable
fun LwcChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
    resetRequest: Int = 0,
    onError: (ChartBridgeException) -> Unit = {},
) {
    var chartsView by remember { mutableStateOf<ChartsView?>(null) }
    var series by remember { mutableStateOf<SeriesApi?>(null) }
    var priceLine by remember { mutableStateOf<PriceLine?>(null) }
    var chartError by remember { mutableStateOf<String?>(null) }
    val lwcCandles = remember(candles) { toLwcCandles(candles) }
    val lastClose = remember(lwcCandles) { lwcCandles.lastOrNull()?.close }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ChartsView(context).apply {
                    chartsView = this
                    setOnErrorListener { error ->
                        chartError = error.message
                        onError(error)
                    }
                    subscribeOnChartStateChange { state ->
                        when (state) {
                            is ChartsView.State.Ready -> {
                                api.applyOptions(
                                    chartOptions {
                                        autoSize = true
                                        layout = layoutOptions {
                                            textColor = 0xFF1F2937.toInt().toIntColor()
                                        }
                                        timeScale = timeScaleOptions {
                                            timeVisible = true
                                            secondsVisible = false
                                        }
                                    },
                                )
                                api.addCandlestickSeries(
                                    candlestickSeriesOptions {
                                        upColor = UP
                                        downColor = DOWN
                                        priceLineVisible = false
                                        lastValueVisible = false
                                    },
                                ) { created ->
                                    series = created
                                }
                            }
                            is ChartsView.State.Error -> {
                                chartError = state.exception.message
                            }
                            is ChartsView.State.Preparing -> Unit
                        }
                    }
                }
            },
        )

        if (isEmpty || lwcCandles.isEmpty() || chartError != null) {
            Text(
                text = chartError
                    ?: stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    // Empty is a legal LWC snapshot: it clears stale candles from the previous timeframe.
    LaunchedEffect(series, lwcCandles) {
        val current = series ?: return@LaunchedEffect
        current.setData(toCandlestickData(lwcCandles))
    }

    // One price line per series, moved by applyOptions; createPriceLine is additive.
    LaunchedEffect(series, lastClose) {
        val current = series ?: return@LaunchedEffect
        val price = lastClose
        val existing = priceLine
        when {
            price == null && existing != null -> {
                current.removePriceLine(existing)
                priceLine = null
            }
            price == null -> Unit
            existing == null -> {
                priceLine = current.createPriceLine(
                    priceLineOptions {
                        this.price = price.toFloat()
                        axisLabelVisible = true
                    },
                )
            }
            else -> existing.applyOptions(
                priceLineOptions {
                    this.price = price.toFloat()
                    axisLabelVisible = true
                },
            )
        }
    }

    // Default and Reset viewport: latest 80 candles, still pannable back through all data.
    LaunchedEffect(resetRequest, series, lwcCandles.size) {
        val view = chartsView ?: return@LaunchedEffect
        if (series == null) return@LaunchedEffect
        view.applyDefaultRange(lwcCandles.size)
    }
}

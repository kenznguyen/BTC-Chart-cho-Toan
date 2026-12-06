package com.example.btcchart.chart.lwc

import android.webkit.WebView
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
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.view.ChartsView

private val UP = 0xFF26A69A.toInt().toIntColor()
private val DOWN = 0xFFEF5350.toInt().toIntColor()

private fun toCandlestickData(candles: List<LwcCandle>): List<CandlestickData> =
    candles.map {
        val color = if (it.close >= it.open) UP else DOWN
        CandlestickData(
            time = Time.Utc(it.time),
            open = it.open.toFloat(),
            high = it.high.toFloat(),
            low = it.low.toFloat(),
            close = it.close.toFloat(),
            color = color,
            borderColor = color,
            wickColor = color,
        )
    }

/**
 * Hosts TradingView Lightweight Charts. The library owns crosshair, tooltip, price/time axes,
 * pan and pinch; this composable only feeds candle snapshots and a last-price line. WebView
 * bridge errors are reported, never allowed to crash the main thread.
 */
@Composable
fun LwcChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
    onError: ((ChartBridgeException) -> Unit)? = null,
) {
    var series by remember { mutableStateOf<SeriesApi?>(null) }
    val lwcCandles = remember(candles) { toLwcCandles(candles) }
    val lastClose = remember(lwcCandles) { lwcCandles.lastOrNull()?.close }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            ChartsView(context).apply {
                setOnErrorListener { error -> onError?.invoke(error) }
                subscribeOnChartStateChange { state ->
                    when (state) {
                        is ChartsView.State.Ready -> {
                            api.applyOptions(
                                chartOptions {
                                    layout = layoutOptions {
                                        textColor = 0xFF1F2937.toInt().toIntColor()
                                    }
                                },
                            )
                            api.addCandlestickSeries(
                                candlestickSeriesOptions {
                                    upColor = UP
                                    downColor = DOWN
                                    priceLineVisible = false
                                },
                            ) { created ->
                                series = created
                            }
                        }
                        else -> Unit
                    }
                }
            }
        },
    )

    LaunchedEffect(series, lwcCandles) {
        val current = series ?: return@LaunchedEffect
        if (lwcCandles.isNotEmpty()) current.setData(toCandlestickData(lwcCandles))
    }

    LaunchedEffect(series, lastClose) {
        val current = series ?: return@LaunchedEffect
        val price = lastClose ?: return@LaunchedEffect
        current.createPriceLine(
            priceLineOptions {
                this.price = price.toFloat()
                axisLabelVisible = true
            },
        )
    }

    if (isEmpty || lwcCandles.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data))
        }
    }
}
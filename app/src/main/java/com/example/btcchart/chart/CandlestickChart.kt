package com.example.btcchart.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.btcchart.domain.Candle
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState

/**
 * Thin, stateless Vico wrapper. The producer is owned by the ViewModel; this composable only
 * submits the current candle snapshot and renders the host with Vico's own pan/zoom states.
 * No networking, no custom renderer, no fake candles.
 *
 * `candles` is optional so the chart can be composed with the producer alone; the screen is
 * expected to pass the current snapshot so each state change is submitted in a `LaunchedEffect`.
 */
@Composable
fun CandlestickChart(
    chartModelProducer: CartesianChartModelProducer,
    candles: List<Candle> = emptyList(),
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
) {
    LaunchedEffect(chartModelProducer, candles) {
        chartModelProducer.updateCandles(candles)
    }

    val layer = rememberCandlestickCartesianLayer()
    val chart = rememberCartesianChart(layer, getXStep = { _, _, _ -> 1.0 })
    val scrollState = rememberVicoScrollState()
    val zoomState = rememberVicoZoomState()

    if (isEmpty || candles.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(if (isLoading) "Loading…" else "No data")
        }
    } else {
        CartesianChartHost(
            chart = chart,
            modelProducer = chartModelProducer,
            modifier = modifier,
            scrollState = scrollState,
            zoomState = zoomState,
            placeholder = { Text("No data") },
        )
    }
}

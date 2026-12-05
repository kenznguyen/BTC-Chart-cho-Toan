package com.example.btcchart.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.btcchart.R
import com.example.btcchart.domain.Candle
import com.patrykandpatrick.vico.compose.cartesian.AutoScrollCondition
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.decoration.Decoration
import com.patrykandpatrick.vico.compose.cartesian.Scroll
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.marker.CandlestickCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberCandlestickCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import kotlinx.coroutines.flow.collect

/**
 * Reconciles the explicit empty flag with the actual snapshot: only a non-empty, non-marked-empty
 * state has something to draw. No candles are fabricated when either signal says there is no data.
 */
internal fun hasCandles(isEmpty: Boolean, candles: List<Candle>): Boolean =
    !isEmpty && candles.isNotEmpty()

/**
 * Thin Vico wrapper: submits snapshots from `candles` to the ViewModel-owned producer and renders
 * the host with Vico's own pan/zoom states. The first four parameters match the plan exactly;
 * `candles` is a trailing optional seam required by the preflight ruling that this composable
 * submits updates in `LaunchedEffect`, so existing four-argument calls still compile. No
 * networking, no custom renderer, no app-owned ordering token, no fake candles.
 */
@Composable
fun CandlestickChart(
    chartModelProducer: CartesianChartModelProducer,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
    candles: List<Candle> = emptyList(),
    resetRequest: Int = 0,
) {
    // LaunchedEffect remembers its block keyed by the producer alone, so read the current
    // snapshot through rememberUpdatedState; a raw `snapshotFlow { candles }` would keep the
    // first composition's value. A single collector means each updateCandles call completes
    // before the next is submitted, so ordering does not depend on Vico's internal mutex.
    val currentCandles = rememberUpdatedState(candles)
    val rangeProvider = remember { StableCandleRangeProvider() }
    val lastInterval = remember { mutableStateOf<com.example.btcchart.domain.Timeframe?>(null) }
    val crosshair = remember { mutableStateOf<CrosshairAnchor?>(null) }
    val orderedCandles = remember(candles) { CandleChartModel.orderedCandles(candles) }
    val timeExtras = remember(candles) {
        CandleChartModel.TimeAxisExtras(
            openTimes = orderedCandles.map { it.openTime },
            interval = orderedCandles.firstOrNull()?.interval ?: com.example.btcchart.domain.Timeframe.M1,
        )
    }
    LaunchedEffect(chartModelProducer) {
        snapshotFlow { currentCandles.value }.collect { snapshot ->
            val interval = snapshot.firstOrNull()?.interval
            if (snapshot.isEmpty() || interval != lastInterval.value) {
                rangeProvider.reset()
                crosshair.value = null
            }
            lastInterval.value = interval
            chartModelProducer.updateCandles(snapshot)
        }
    }

    val crosshairLine = remember { LineComponent(fill = Fill(Color(0xFF64748B)), thickness = 1.dp) }
    val currentTimeExtras = rememberUpdatedState(timeExtras)
    val crosshairDecoration = remember {
        object : Decoration {
            override fun drawUnderLayers(context: CartesianDrawingContext) = Unit
            override fun drawOverLayers(context: CartesianDrawingContext) {
                val anchor = crosshair.value ?: return
                val bounds = context.layerBounds
                crosshairLine.drawHorizontal(context, bounds.left, bounds.right, anchor.canvasY)
            }
        }
    }
    val markerVisibilityListener = remember {
        object : CartesianMarkerVisibilityListener {
            private fun update(targets: List<CartesianMarker.Target>) {
                val target = targets.firstOrNull() as? CandlestickCartesianLayerMarkerTarget
                crosshair.value = target?.let {
                    anchorFromValues(it.x, it.closingCanvasY, currentTimeExtras.value)
                }
            }
            override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) = update(targets)
            override fun onUpdated(marker: CartesianMarker, targets: List<CartesianMarker.Target>) = update(targets)
            override fun onHidden(marker: CartesianMarker) {
                crosshair.value = null
            }
        }
    }

    // Vico's default range provider forces zero into the y-range; `Intrinsic` tracks every
    // live tick and makes the chart jump. A stable padded range avoids both problems.
    val layer = rememberCandlestickCartesianLayer(rangeProvider = rangeProvider)
    val endAxis = VerticalAxis.rememberEnd(
        valueFormatter = CartesianValueFormatter { _, value, _ -> formatAxisPrice(value) },
    )
    val bottomAxis = HorizontalAxis.rememberBottom(
        valueFormatter = CartesianValueFormatter { context, value, _ ->
            val extras = context.model.extraStore.getOrNull(CandleChartModel.TimeAxisKey)
            val openTime = openTimeForX(extras, value)
            if (extras != null && openTime != null) formatAxisLabel(openTime, extras.interval) else ""
        },
    )
    val interval = candles.firstOrNull()?.interval
    val priceInfo = lastPriceInfo(candles)
    val priceDecorations = if (priceInfo != null) listOf(rememberLastPriceLine(priceInfo.second)) else emptyList()
    val chart = rememberCartesianChart(
        layer,
        endAxis = endAxis,
        bottomAxis = bottomAxis,
        marker = rememberOhlcMarker(),
        markerVisibilityListener = markerVisibilityListener,
        decorations = priceDecorations + crosshairDecoration,
        getXStep = { _, _, _ -> 1.0 },
    )
    val followLatest = remember { mutableStateOf(true) }
    val pinnedToLatest = remember { mutableStateOf(true) }
    val autoScrollCondition = remember {
        AutoScrollCondition { _, _ -> pinnedToLatest.value && followLatest.value }
    }
    val scrollState = key(interval) {
        rememberVicoScrollState(
            scrollEnabled = true,
            initialScroll = resetTarget().scroll,
            autoScrollCondition = autoScrollCondition,
        )
    }
    val zoomState = key(interval) {
        rememberVicoZoomState(
            zoomEnabled = true,
            initialZoom = resetTarget().zoom,
            minZoom = Zoom.Content,
        )
    }
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value to scrollState.maxValue }.collect { (value, max) ->
            val atEdge = shouldFollowLatest(value, max, true)
            followLatest.value = atEdge
            if (!atEdge) pinnedToLatest.value = false
        }
    }
    LaunchedEffect(resetRequest) {
        if (resetRequest > 0) {
            scrollState.scroll(resetTarget().scroll)
            zoomState.zoom(resetTarget().zoom)
            pinnedToLatest.value = true
            followLatest.value = true
        }
    }

    if (!hasCandles(isEmpty, candles)) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data))
        }
    } else {
        CartesianChartHost(
            chart = chart,
            modelProducer = chartModelProducer,
            modifier = modifier,
            scrollState = scrollState,
            zoomState = zoomState,
            animationSpec = null,
            initialAnimationSpec = null,
            placeholder = { Text(stringResource(R.string.chart_no_data)) },
        )
    }
}

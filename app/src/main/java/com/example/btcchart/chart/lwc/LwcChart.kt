package com.example.btcchart.chart.lwc

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.btcchart.chart.webview.ChartPayloadData
import com.example.btcchart.chart.webview.LwcBridge
import com.example.btcchart.chart.webview.buildChartPayload
import androidx.compose.ui.viewinterop.AndroidView
import com.example.btcchart.R
import com.example.btcchart.domain.Candle
import com.tradingview.lightweightcharts.api.chart.models.color.IntColor
import com.tradingview.lightweightcharts.api.chart.models.color.toIntColor
import com.tradingview.lightweightcharts.api.exception.ChartBridgeException
import com.tradingview.lightweightcharts.api.interfaces.PaneApi
import com.tradingview.lightweightcharts.api.interfaces.SeriesApi
import com.tradingview.lightweightcharts.api.options.models.applyLineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.candlestickSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.chartOptions
import com.tradingview.lightweightcharts.api.options.models.layoutOptions
import com.tradingview.lightweightcharts.api.options.models.lineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.priceLineOptions
import com.tradingview.lightweightcharts.api.options.models.timeScaleOptions
import com.tradingview.lightweightcharts.api.series.common.PriceLine
import com.tradingview.lightweightcharts.api.series.common.SeriesData
import com.tradingview.lightweightcharts.api.series.enums.LineStyle
import com.tradingview.lightweightcharts.api.series.enums.SeriesMarkerPosition
import com.tradingview.lightweightcharts.api.series.enums.SeriesMarkerShape
import com.tradingview.lightweightcharts.api.series.enums.SeriesType
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.LineData
import com.tradingview.lightweightcharts.api.series.models.SeriesMarker
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.api.series.models.WhitespaceData

private val UP = 0xFF26A69A.toInt().toIntColor()
private val DOWN = 0xFFEF5350.toInt().toIntColor()
private val PAC = 0xFFF59E0B.toInt().toIntColor()
private val SIGNAL = 0xFF475569.toInt().toIntColor()
private val RSI_LINE = 0xFF7C3AED.toInt().toIntColor()
private val SUPPORT_BOX = 0xFFEF4444.toInt().toIntColor()
private val RESISTANCE_BOX = 0xFF089981.toInt().toIntColor()

internal fun SwingBarColor.toChartColor(): IntColor = when (this) {
    SwingBarColor.LIME -> 0xFF84CC16.toInt().toIntColor()
    SwingBarColor.RED -> 0xFFEF4444.toInt().toIntColor()
    SwingBarColor.GREEN -> 0xFF16A34A.toInt().toIntColor()
    SwingBarColor.ORANGE -> 0xFFF97316.toInt().toIntColor()
}

/** LWC treats numeric time as Unix seconds; app candles are epoch milliseconds. */
internal fun toUnixSeconds(epochMs: Long): Long = epochMs / 1000L

/** LWC treats numeric time as Unix seconds; app candles are epoch milliseconds. */
internal fun toCandlestickData(
    candles: List<LwcCandle>,
    barColors: List<SwingBarColor> = emptyList(),
): List<CandlestickData> =
    candles.mapIndexed { index, candle ->
        val upDown = if (candle.close >= candle.open) UP else DOWN
        val color = barColors.getOrNull(index)?.toChartColor() ?: upDown
        CandlestickData(
            time = Time.Utc(toUnixSeconds(candle.time)),
            open = candle.open.toFloat(),
            high = candle.high.toFloat(),
            low = candle.low.toFloat(),
            close = candle.close.toFloat(),
            color = color,
            borderColor = color,
            wickColor = color,
        )
    }

internal fun toLineData(candles: List<LwcCandle>, values: List<Double>): List<LineData> =
    candles.mapIndexedNotNull { index, candle ->
        val value = values.getOrNull(index)
        if (value == null || !value.isFinite()) {
            null
        } else {
            LineData(time = Time.Utc(toUnixSeconds(candle.time)), value = value.toFloat())
        }
    }

/** Keeps NaN bars as LWC whitespace so separate box segments are not joined by a step line. */
internal fun toGapLineData(candles: List<LwcCandle>, values: List<Double>): List<SeriesData> =
    candles.mapIndexed { index, candle ->
        val time = Time.Utc(toUnixSeconds(candle.time))
        val value = values.getOrNull(index)
        if (value != null && value.isFinite()) {
            LineData(time = time, value = value.toFloat())
        } else {
            WhitespaceData(time = time)
        }
    }

internal fun toMarkers(candles: List<LwcCandle>, swing: SwingToolResult): List<SeriesMarker> =
    buildList {
        candles.forEachIndexed { index, candle ->
            val time = Time.Utc(toUnixSeconds(candle.time))
            if (swing.buy.getOrElse(index) { false }) {
                add(
                    SeriesMarker(
                        time = time,
                        position = SeriesMarkerPosition.BELOW_BAR,
                        shape = SeriesMarkerShape.ARROW_UP,
                        color = UP,
                        text = "B",
                    ),
                )
            }
            if (swing.sell.getOrElse(index) { false }) {
                add(
                    SeriesMarker(
                        time = time,
                        position = SeriesMarkerPosition.ABOVE_BAR,
                        shape = SeriesMarkerShape.ARROW_DOWN,
                        color = DOWN,
                        text = "S",
                    ),
                )
            }
        }
    }


/**
 * Hosts TradingView Lightweight Charts in a WebView so box primitives can be added later.
 * The Compose side owns data/settings/viewport; the JS side owns drawing, pan and crosshair.
 * [resetRequest] is an incrementing token: any change resets to the latest 80 candles.
 */
@Composable
internal fun LwcChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
    resetRequest: Int = 0,
    settings: IndicatorSettings = IndicatorSettings.Default,
    onError: (String) -> Unit = {},
) {
    var bridge by remember { mutableStateOf<LwcBridge?>(null) }
    var readyCount by remember { mutableIntStateOf(0) }
    var webError by remember { mutableStateOf<String?>(null) }

    val ordered = remember(candles) { orderedCandles(candles) }
    val lwcCandles = remember(ordered) { toLwcCandles(ordered) }
    val swing = remember(ordered, settings.pacLength, settings.signalLength) {
        swingTool(ordered, settings.pacLength, settings.signalLength)
    }
    val rsi = remember(ordered, settings.rsiLength) { rsiSeries(ordered, settings.rsiLength) }
    val retests = remember(ordered) { analyzeBreaksAndRetests(ordered) }
    val lastClose = remember(lwcCandles) { lwcCandles.lastOrNull()?.close }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    this.settings.javaScriptEnabled = true
                    this.settings.domStorageEnabled = false
                    this.settings.allowFileAccessFromFileURLs = false
                    this.settings.allowUniversalAccessFromFileURLs = false
                    val channel = LwcBridge(
                        webView = this,
                        onReady = { readyCount++ },
                        onError = { message ->
                            webError = message
                            onError(message)
                        },
                    )
                    addJavascriptInterface(channel, "AppBridge")
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError,
                        ) {
                            val message = error.description.toString()
                            webError = message
                            onError(message)
                        }
                    }
                    loadUrl("file:///android_asset/lwc/index.html")
                    bridge = channel
                }
            },
        )

        if (isEmpty || lwcCandles.isEmpty() || webError != null) {
            Text(
                text = webError
                    ?: stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    DisposableEffect(bridge) {
        val current = bridge
        onDispose { current?.destroy() }
    }

    LaunchedEffect(readyCount, ordered, settings) {
        if (readyCount == 0) return@LaunchedEffect
        val payload = buildChartPayload(
            ChartPayloadData(
                candles = lwcCandles,
                swing = swing,
                rsi = rsi,
                retests = retests,
                pacVisible = settings.sonicEnabled,
                rsiVisible = settings.rsiEnabled,
                boxesVisible = settings.alertEnabled,
                barColorsEnabled = settings.sonicEnabled && settings.barColorsEnabled,
                markersEnabled = settings.sonicEnabled && settings.markersEnabled,
                lastClose = lastClose,
            ),
        )
        bridge?.call("App.update($payload)")
    }

    // Default and Reset viewport: latest 80 candles, still pannable back through all data.
    LaunchedEffect(resetRequest, readyCount, lwcCandles.size) {
        if (readyCount == 0) return@LaunchedEffect
        val range = initialRange(lwcCandles.size)
        if (!range.isEmpty()) {
            bridge?.call("App.setViewport(${range.first}, ${range.last + 1})")
        }
    }
}

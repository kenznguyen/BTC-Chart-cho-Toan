package com.example.btcchart.chart.lwc

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.doOnLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.btcchart.R
import com.example.btcchart.chart.webview.ChartPayloadData
import com.example.btcchart.chart.webview.LwcBridge
import com.example.btcchart.chart.webview.buildChartPayload
import com.example.btcchart.domain.Candle

/**
 * Hosts TradingView Lightweight Charts in a WebView so box primitives can be drawn.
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
    var status by remember { mutableStateOf("webview-init") }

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
                    this.settings.allowFileAccessFromFileURLs = true
                    this.settings.allowUniversalAccessFromFileURLs = false
                    val channel = LwcBridge(
                        webView = this,
                        onReady = { readyCount++ },
                        onError = { message ->
                            webError = message
                            status = "js-error: $message"
                            onError(message)
                        },
                        onStatus = { value -> status = value },
                    )
                    addJavascriptInterface(channel, "AppBridge")
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            status = "page-loaded"
                            view.doOnLayout {
                                channel.call("AppResize(${it.width}, ${it.height})")
                                status = "sized ${it.width}x${it.height}"
                            }
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError,
                        ) {
                            val message = error.description.toString()
                            webError = message
                            status = "load-error: $message"
                            onError(message)
                        }
                    }
                    loadUrl("file:///android_asset/lwc/index.html")
                    bridge = channel
                }
            },
        )

        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.TopStart),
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

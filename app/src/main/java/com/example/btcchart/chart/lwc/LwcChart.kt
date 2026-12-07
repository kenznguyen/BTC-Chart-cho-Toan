package com.example.btcchart.chart.lwc

import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.btcchart.R
import com.example.btcchart.chart.webview.ChartPayloadData
import com.example.btcchart.chart.webview.LwcBridge
import com.example.btcchart.chart.webview.buildChartPayload
import com.example.btcchart.chart.webview.volumeAtr
import com.example.btcchart.chart.webview.volumeSignalCodes
import com.example.btcchart.chart.webview.volumeSma
import com.example.btcchart.chart.webview.volumeStdDev
import com.example.btcchart.domain.Candle
import java.util.Locale

internal data class ChartHost(val webView: WebView, val bridge: LwcBridge)

private fun createChartHost(
    context: Context,
    onReady: () -> Unit,
    onError: (String) -> Unit,
    onOk: () -> Unit,
    onCrosshair: (Int) -> Unit,
): ChartHost {
    lateinit var bridge: LwcBridge
    val webView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        settings.allowFileAccessFromFileURLs = true
        settings.allowUniversalAccessFromFileURLs = false
        bridge = LwcBridge(this, onReady, onError, onOk, onCrosshair)
        addJavascriptInterface(bridge, "AppBridge")
        webViewClient = object : WebViewClient() {
            override fun onReceivedError(
                view: WebView,
                request: android.webkit.WebResourceRequest,
                error: android.webkit.WebResourceError,
            ) {
                onError(error.description.toString())
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                onError("render process gone")
                return true
            }
        }
    }
    return ChartHost(webView, bridge)
}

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
    val context = LocalContext.current
    var readyCount by remember { mutableIntStateOf(0) }
    var webError by remember { mutableStateOf<String?>(null) }
    var selectedIndex by remember { mutableIntStateOf(-1) }
    val host = remember {
        createChartHost(
            context = context,
            onReady = {
                readyCount++
                webError = null
            },
            onError = { message ->
                webError = message
                onError(message)
            },
            onOk = { webError = null },
            onCrosshair = { index -> selectedIndex = index },
        )
    }

    // One ordered, renderable list drives the candles and every overlay, so indexes stay aligned.
    val ordered = remember(candles) { validCandles(orderedCandles(candles)) }
    val lwcCandles = remember(ordered) { ordered.map(::toLwcCandle) }
    val swing = remember(ordered, settings.pacLength, settings.signalLength) {
        swingTool(ordered, settings.pacLength, settings.signalLength)
    }
    val rsi = remember(ordered, settings.rsiLength) { rsiSeries(ordered, settings.rsiLength) }
    val selectedText = remember(selectedIndex, rsi, lwcCandles) {
        if (selectedIndex !in rsi.indices || selectedIndex !in lwcCandles.indices) {
            null
        } else {
            val value = rsi[selectedIndex]
            val volume = lwcCandles[selectedIndex].volume
            String.format(
                Locale.US,
                "RSI %s · Vol %s",
                if (value.isFinite()) String.format(Locale.US, "%.2f", value) else "—",
                String.format(Locale.US, "%.0f", volume),
            )
        }
    }

    val volumeData = remember(lwcCandles) {
        val volumes = lwcCandles.map { it.volume }
        val average = volumeSma(volumes)
        val deviation = volumeStdDev(volumes)
        val atr = volumeAtr(lwcCandles)
        val bodies = lwcCandles.map { kotlin.math.abs(it.close - it.open) }
        Triple(average, deviation, volumeSignalCodes(volumes, average, deviation, atr, bodies))
    }
    val retests = remember(ordered) { analyzeBreaksAndRetests(ordered) }
    val lastClose = remember(lwcCandles) { lwcCandles.lastOrNull()?.close }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { host.webView },
        )

        if (selectedText != null) {
            Text(
                text = selectedText,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
            )
        }

        if (isEmpty || lwcCandles.isEmpty() || webError != null) {
            Text(
                text = webError
                    ?: stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    DisposableEffect(host) {
        onDispose { host.webView.destroy() }
    }

    LaunchedEffect(host) {
        host.webView.loadUrl("file:///android_asset/lwc/index.html")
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
                boxesVisible = settings.boxesEnabled,
                barColorsEnabled = settings.sonicEnabled && settings.barColorsEnabled,
                volumeAverage = volumeData.first,
                volumeDeviation = volumeData.second,
                volumeFlags = volumeData.third,
                lastClose = lastClose,
                alertMode = settings.alertMode,
            ),
        )
        host.bridge.call("App.update($payload)")
    }

    // Default and Reset viewport: latest 80 candles, still pannable back through all data.
    LaunchedEffect(resetRequest, readyCount, lwcCandles.size) {
        if (readyCount == 0) return@LaunchedEffect
        val range = initialRange(lwcCandles.size)
        if (!range.isEmpty()) {
            host.bridge.call("App.setViewport(${range.first}, ${range.last + 1})")
        }
    }
}

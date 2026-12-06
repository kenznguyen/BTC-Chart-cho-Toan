package com.example.btcchart.chart.webview

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView

/** Minimal two-way channel between the chart JS and Compose. JS callbacks land on the main thread. */
internal class LwcBridge(
    private val webView: WebView,
    private val onReady: () -> Unit,
    private val onError: (String) -> Unit,
    private val onStatus: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun ready() {
        handler.post(onReady)
    }

    @JavascriptInterface
    fun error(message: String) {
        handler.post { onError(message) }
    }

    @JavascriptInterface
    fun status(value: String) {
        handler.post { onStatus(value) }
    }

    fun call(script: String) {
        webView.evaluateJavascript(script, null)
    }

    fun destroy() {
        webView.destroy()
    }
}

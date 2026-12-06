package com.example.btcchart.chart.lwc

/** WebView ES2020 requires a reasonably modern WebView (Chromium 80+). */
internal const val MIN_WEBVIEW_ES2020 = 80

internal data class WebViewStatus(val supported: Boolean, val reason: String?)

internal fun webViewSupported(webViewVersion: Int): Boolean = webViewStatus(webViewVersion).supported

internal fun webViewStatus(webViewVersion: Int): WebViewStatus =
    if (webViewVersion >= MIN_WEBVIEW_ES2020) {
        WebViewStatus(supported = true, reason = null)
    } else {
        WebViewStatus(supported = false, reason = "WebView ES2020 unsupported")
    }
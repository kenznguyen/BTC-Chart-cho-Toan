package com.example.btcchart.chart.lwc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewPreflightTest {
    @Test
    fun es2020WebViewIsSupported() {
        assertTrue(webViewSupported(80))
        assertTrue(webViewSupported(120))
    }

    @Test
    fun oldOrUnknownWebViewIsUnsupportedWithReason() {
        assertFalse(webViewSupported(79))
        assertFalse(webViewSupported(0))
        val status = webViewStatus(79)
        assertFalse(status.supported)
        assertEquals("WebView ES2020 unsupported", status.reason)
    }
}

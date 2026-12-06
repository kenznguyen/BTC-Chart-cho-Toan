package com.example.btcchart.domain

object BtcUsdt {
    const val EXCHANGE_SYMBOL = "BTCUSDT"
    const val DISPLAY_SYMBOL = "BTCUSDT.P"
    /** Binance USDⓈ-M klines accepts at most 1500 rows per request (1501 returns -1130). */
    const val historyLimit = 1500
}

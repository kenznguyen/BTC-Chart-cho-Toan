package com.example.btcchart.ui

import com.example.btcchart.data.ConnectionState
import com.example.btcchart.domain.BtcUsdt
import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe

/** Immutable chart screen state. Deliberately free of Vico and networking types. */
data class ChartUiState(
    val symbolDisplay: String = BtcUsdt.DISPLAY_SYMBOL,
    val symbolExchange: String = BtcUsdt.EXCHANGE_SYMBOL,
    val candles: List<Candle> = emptyList(),
    val selectedTimeframe: Timeframe = Timeframe.M1,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.LOADING,
    val error: String? = null,
    val lastUpdateAt: Long? = null,
)

package com.example.btcchart.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.btcchart.R
import com.example.btcchart.chart.lwc.LwcChart
import com.example.btcchart.chart.lwc.formatVolume
import com.example.btcchart.chart.lwc.volume24h
import com.example.btcchart.data.ConnectionState
import com.example.btcchart.domain.BtcUsdt

/** UI status is a derived label, never a transport state. EMPTY is not a ConnectionState. */
internal enum class ChartStatus {
    LOADING,
    CONNECTED,
    RECONNECTING,
    OFFLINE,
    ERROR,
    EMPTY,
}

/**
 * Pure, testable status mapping. "No candles" never renders a false CONNECTED; it renders EMPTY
 * once a load finishes. Reconnecting/offline/error keep their own label whether or not stale
 * candles are present — staleness is shown separately by the status bar.
 */
internal fun statusLabel(connectionState: ConnectionState, hasCandles: Boolean): ChartStatus =
    when (connectionState) {
        ConnectionState.LOADING -> ChartStatus.LOADING
        ConnectionState.CONNECTED -> if (hasCandles) ChartStatus.CONNECTED else ChartStatus.EMPTY
        ConnectionState.RECONNECTING -> ChartStatus.RECONNECTING
        ConnectionState.OFFLINE -> ChartStatus.OFFLINE
        ConnectionState.ERROR -> ChartStatus.ERROR
    }

/** Stateless chart screen. All state comes from [viewModel]; no networking or producer creation. */
@Composable
fun ChartScreen(
    viewModel: ChartViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    var resetRequest by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onPause()
                Lifecycle.Event.ON_RESUME -> viewModel.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Task 5 keeps connectionState=LOADING with loading=false when the first history response
    // is empty. Normalize a finished, data-less load to "connected, no candles" so the pure
    // mapping can derive EMPTY instead of showing an endless LOADING. No false CONNECTED is
    // displayed: statusLabel returns EMPTY for this case.
    val statusConnectionState = when {
        state.loading -> ConnectionState.LOADING
        state.candles.isEmpty() && state.connectionState == ConnectionState.LOADING ->
            ConnectionState.CONNECTED
        else -> state.connectionState
    }

    val locale = LocalLocale.current.platformLocale
    val latestClose = state.candles.lastOrNull()?.close
    val closeValue = latestClose?.let { String.format(locale, "%.2f", it) }
    val closeText = if (closeValue == null) {
        stringResource(R.string.chart_no_data)
    } else {
        stringResource(R.string.chart_last_close, closeValue)
    }
    val volumeText = formatVolume(volume24h(state.candles, System.currentTimeMillis()))

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.chart_symbol_display, BtcUsdt.DISPLAY_SYMBOL),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = stringResource(R.string.chart_symbol_exchange, BtcUsdt.EXCHANGE_SYMBOL),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = closeText,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = stringResource(R.string.chart_volume, volumeText),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(state.selectedTimeframe.displayLabelRes()),
                    style = MaterialTheme.typography.labelLarge,
                )
                TimeframeSelector(
                    selected = state.selectedTimeframe,
                    onSelect = viewModel::onTimeframeSelected,
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
            LwcChart(
                modifier = Modifier.fillMaxWidth(),
                isLoading = state.loading,
                isEmpty = state.candles.isEmpty(),
                candles = state.candles,
                resetRequest = resetRequest,
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                ChartStatusBar(
                    connectionState = statusConnectionState,
                    hasCandles = state.candles.isNotEmpty(),
                    lastUpdateAt = state.lastUpdateAt,
                    onRetry = viewModel::retry,
                )
                if (state.candles.isNotEmpty()) {
                    Button(onClick = { resetRequest += 1 }) {
                        Text(stringResource(R.string.chart_reset))
                    }
                }
                val uriHandler = LocalUriHandler.current
                Text(
                    text = stringResource(R.string.chart_attribution),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.clickable {
                        uriHandler.openUri("https://www.tradingview.com/")
                    },
                )
            }
        }
    }
}

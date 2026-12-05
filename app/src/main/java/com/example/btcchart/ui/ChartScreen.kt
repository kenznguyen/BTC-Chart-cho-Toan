package com.example.btcchart.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.btcchart.R
import com.example.btcchart.chart.CandlestickChart
import com.example.btcchart.data.ConnectionState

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

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
    ) {
        Text(
            text = stringResource(R.string.chart_symbol_display),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.chart_symbol_exchange),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(state.selectedTimeframe.displayLabelRes()),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = closeText,
            style = MaterialTheme.typography.bodyMedium,
        )

        TimeframeSelector(
            selected = state.selectedTimeframe,
            onSelect = viewModel::onTimeframeSelected,
        )

        CandlestickChart(
            chartModelProducer = viewModel.chartModelProducer,
            modifier = Modifier.fillMaxWidth().weight(1f),
            isLoading = state.loading,
            isEmpty = state.candles.isEmpty(),
            candles = state.candles,
        )

        ChartStatusBar(
            connectionState = statusConnectionState,
            hasCandles = state.candles.isNotEmpty(),
            lastUpdateAt = state.lastUpdateAt,
            onRetry = viewModel::retry,
        )
    }
}

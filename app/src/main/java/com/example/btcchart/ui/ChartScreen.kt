package com.example.btcchart.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
 * candles are present.
 */
internal fun statusLabel(connectionState: ConnectionState, hasCandles: Boolean): ChartStatus =
    when (connectionState) {
        ConnectionState.LOADING -> ChartStatus.LOADING
        ConnectionState.CONNECTED -> if (hasCandles) ChartStatus.CONNECTED else ChartStatus.EMPTY
        ConnectionState.RECONNECTING -> ChartStatus.RECONNECTING
        ConnectionState.OFFLINE -> ChartStatus.OFFLINE
        ConnectionState.ERROR -> ChartStatus.ERROR
    }

/**
 * Full-bleed chart screen: thin toolbar, timeframe row, chart filling the rest, thin footer.
 * Stateless apart from the local Reset token; all app state comes from [viewModel].
 */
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

    // A finished, data-less load is normalized to "connected, no candles" so the pure mapping
    // derives EMPTY instead of an endless LOADING; statusLabel never shows a false CONNECTED.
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
    val status = statusLabel(statusConnectionState, state.candles.isNotEmpty())
    val uriHandler = LocalUriHandler.current

    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.chart_symbol_short, BtcUsdt.DISPLAY_SYMBOL),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = closeText,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (status == ChartStatus.ERROR || status == ChartStatus.OFFLINE ||
                status == ChartStatus.RECONNECTING
            ) {
                TextButton(onClick = viewModel::retry) {
                    Text(stringResource(R.string.chart_retry))
                }
            }
        }

        TimeframeSelector(
            selected = state.selectedTimeframe,
            onSelect = viewModel::onTimeframeSelected,
            modifier = Modifier.padding(horizontal = 12.dp),
        )

        LwcChart(
            modifier = Modifier.fillMaxWidth().weight(1f),
            isLoading = state.loading,
            isEmpty = state.candles.isEmpty(),
            candles = state.candles,
            resetRequest = resetRequest,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(state.selectedTimeframe.displayLabelRes()),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = stringResource(statusLabelRes(status)),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                text = stringResource(R.string.chart_volume, volumeText),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.chart_attribution),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable {
                    uriHandler.openUri("https://www.tradingview.com/")
                },
            )
            if (state.candles.isNotEmpty()) {
                TextButton(onClick = { resetRequest += 1 }) {
                    Text(stringResource(R.string.chart_reset))
                }
            }
        }
    }
}

private fun statusLabelRes(status: ChartStatus): Int = when (status) {
    ChartStatus.LOADING -> R.string.chart_status_loading
    ChartStatus.CONNECTED -> R.string.chart_status_connected
    ChartStatus.RECONNECTING -> R.string.chart_status_reconnecting
    ChartStatus.OFFLINE -> R.string.chart_status_offline
    ChartStatus.ERROR -> R.string.chart_status_error
    ChartStatus.EMPTY -> R.string.chart_status_empty
}

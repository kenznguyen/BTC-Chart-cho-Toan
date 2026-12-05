package com.example.btcchart.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.btcchart.R
import com.example.btcchart.data.ConnectionState
import java.util.Date

private fun ChartStatus.labelRes(): Int = when (this) {
    ChartStatus.LOADING -> R.string.chart_status_loading
    ChartStatus.CONNECTED -> R.string.chart_status_connected
    ChartStatus.RECONNECTING -> R.string.chart_status_reconnecting
    ChartStatus.OFFLINE -> R.string.chart_status_offline
    ChartStatus.ERROR -> R.string.chart_status_error
    ChartStatus.EMPTY -> R.string.chart_status_empty
}

/** Connection label, optional stale marker, last update time and a retry action. No trading UI. */
@Composable
fun ChartStatusBar(
    connectionState: ConnectionState,
    hasCandles: Boolean,
    lastUpdateAt: Long?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = statusLabel(connectionState, hasCandles)
    val showStale = hasCandles &&
        (status == ChartStatus.RECONNECTING || status == ChartStatus.OFFLINE || status == ChartStatus.ERROR)

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(status.labelRes()),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (showStale) {
                Text(
                    text = stringResource(R.string.chart_stale),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.chart_retry))
            }
        }
        val timestamp = lastUpdateAt
        if (timestamp != null) {
            val context = LocalContext.current
            val time = remember(timestamp, context) {
                DateFormat.getTimeFormat(context).format(Date(timestamp))
            }
            Text(
                text = stringResource(R.string.chart_last_update, time),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

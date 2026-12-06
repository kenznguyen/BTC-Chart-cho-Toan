package com.example.btcchart.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.btcchart.R
import com.example.btcchart.domain.Timeframe

/** App-facing timeframe labels. Exactly the six entries declared in the domain. */
internal fun Timeframe.displayLabelRes(): Int = when (this) {
    Timeframe.M1 -> R.string.timeframe_m1
    Timeframe.M5 -> R.string.timeframe_m5
    Timeframe.M15 -> R.string.timeframe_m15
    Timeframe.H1 -> R.string.timeframe_h1
    Timeframe.H4 -> R.string.timeframe_h4
    Timeframe.D1 -> R.string.timeframe_d1
}

/** Six selectable timeframes in one scrollable row; calls [onSelect] with the chosen value. */
@Composable
fun TimeframeSelector(
    selected: Timeframe,
    onSelect: (Timeframe) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Timeframe.entries.forEach { timeframe ->
            FilterChip(
                selected = timeframe == selected,
                onClick = { onSelect(timeframe) },
                label = {
                    Text(
                        text = stringResource(timeframe.displayLabelRes()),
                        maxLines = 1,
                        softWrap = false,
                    )
                },
            )
        }
    }
}

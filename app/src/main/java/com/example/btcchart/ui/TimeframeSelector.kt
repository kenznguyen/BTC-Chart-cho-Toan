package com.example.btcchart.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.btcchart.R
import com.example.btcchart.domain.Timeframe
import kotlin.math.abs

/** App-facing timeframe labels. Exactly the six entries declared in the domain. */
internal fun Timeframe.displayLabelRes(): Int = when (this) {
    Timeframe.M1 -> R.string.timeframe_m1
    Timeframe.M5 -> R.string.timeframe_m5
    Timeframe.M15 -> R.string.timeframe_m15
    Timeframe.H1 -> R.string.timeframe_h1
    Timeframe.H4 -> R.string.timeframe_h4
    Timeframe.D1 -> R.string.timeframe_d1
}

/** Swipe left/right to step through timeframes; tapping a chip still selects it. */
@Composable
fun TimeframeSelector(
    selected: Timeframe,
    onSelect: (Timeframe) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = Timeframe.entries
    Box(
        modifier
            .fillMaxWidth()
            .pointerInput(selected) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onDragEnd = {
                        if (abs(totalDrag) < SWIPE_THRESHOLD) return@detectHorizontalDragGestures
                        val current = entries.indexOf(selected)
                        val step = if (totalDrag < 0) 1 else -1
                        val next = (current + step).coerceIn(entries.indices)
                        if (next != current) onSelect(entries[next])
                    },
                    onHorizontalDrag = { _, amount -> totalDrag += amount },
                )
            }
            .pointerInput(selected) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat() / entries.size
                    val index = (offset.x / width).toInt().coerceIn(entries.indices)
                    onSelect(entries[index])
                }
            },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            entries.forEach { timeframe ->
                val isSelected = timeframe == selected
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = stringResource(timeframe.displayLabelRes()),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        ),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

private const val SWIPE_THRESHOLD = 36f

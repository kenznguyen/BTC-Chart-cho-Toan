package com.example.btcchart.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.btcchart.R
import com.example.btcchart.chart.lwc.AlertMode
import com.example.btcchart.chart.lwc.AlertDirection
import com.example.btcchart.chart.lwc.IndicatorSettings
import com.example.btcchart.chart.lwc.LwcChart
import com.example.btcchart.chart.lwc.formatVolume
import com.example.btcchart.chart.lwc.volume24h
import com.example.btcchart.data.CandleStreamEvent
import com.example.btcchart.data.ConnectionState
import com.example.btcchart.data.binance.AppCandleStreams
import com.example.btcchart.domain.BtcUsdt
import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import com.example.btcchart.notification.AlertRecord
import com.example.btcchart.notification.SidewayAlertNotifier
import com.example.btcchart.notification.SidewayAlertService
import com.example.btcchart.notification.clearAlertHistory
import com.example.btcchart.notification.loadAlertHistory
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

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

/** Default pair shown in the two-chart fullscreen dialog when it opens. */
internal fun defaultDialogTimeframes(primary: Timeframe): Pair<Timeframe, Timeframe> =
    primary to (if (primary == Timeframe.M15) Timeframe.H1 else Timeframe.M15)

/** Candles for one timeframe, shared with the chart and the alert service. */
@Composable
private fun rememberCandles(timeframe: Timeframe): State<List<Candle>> =
    produceState(emptyList(), timeframe) {
        AppCandleStreams.observeCandles(
            BtcUsdt.EXCHANGE_SYMBOL,
            timeframe,
            BtcUsdt.historyLimit,
        ).collect { event ->
            if (event is CandleStreamEvent.Candles) {
                value = event.candles.filter { it.interval == timeframe }
            }
        }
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
    val context = LocalContext.current
    var settings by remember { mutableStateOf(loadIndicatorSettings(context)) }
    var showIndicators by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<AlertRecord>>(emptyList()) }
    var resetRequest by remember { mutableStateOf(0) }
    var pendingAlert by remember { mutableStateOf<IndicatorSettings?>(null) }
    var pendingTest by remember { mutableStateOf(false) }
    var notificationReady by remember { mutableStateOf(hasNotificationPermission(context)) }
    var fullscreen by remember { mutableStateOf(false) }
    var dialogTop by remember { mutableStateOf(state.selectedTimeframe) }
    var dialogBottom by remember {
        mutableStateOf(defaultDialogTimeframes(state.selectedTimeframe).second)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationReady = granted
        val pending = pendingAlert
        pendingAlert = null
        val wantsNotification = pending != null || pendingTest
        if (pendingTest) {
            pendingTest = false
            if (granted) {
                SidewayAlertNotifier.notifyTest(
                    context,
                    state.candles.lastOrNull()?.close,
                )
            }
        }
        if (pending != null) {
            val next = if (granted) pending else pending.copy(alertMode = AlertMode.OFF)
            settings = next
            saveIndicatorSettings(context, next)
            SidewayAlertService.start(context, state.selectedTimeframe, next.alertMode)
        }
        if (!granted && wantsNotification) {
            Toast.makeText(context, R.string.alert_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (!notificationReady && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(
        state.selectedTimeframe,
        settings.alertMode,
        settings.rsiLength,
        notificationReady,
    ) {
        if (notificationReady) {
            SidewayAlertService.start(context, state.selectedTimeframe, settings.alertMode)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onPause()
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onResume()
                    // The user may have granted or revoked the permission in system settings.
                    notificationReady = hasNotificationPermission(context)
                }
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
            TextButton(onClick = {
                history = loadAlertHistory(context)
                showHistory = true
            }) {
                Text(stringResource(R.string.chart_history))
            }
            TextButton(onClick = { showIndicators = true }) {
                Text(stringResource(R.string.chart_indicators))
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
            settings = settings,
            darkTheme = isSystemInDarkTheme(),
            onFullscreen = {
                val pair = defaultDialogTimeframes(state.selectedTimeframe)
                dialogTop = pair.first
                dialogBottom = pair.second
                fullscreen = true
            },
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

    if (fullscreen) {
        val topCandles by rememberCandles(dialogTop)
        val bottomCandles by rememberCandles(dialogBottom)
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "BTCUSDT.P · 2 khung thời gian",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { fullscreen = false }) { Text("Đóng ✕") }
                    }
                    TimeframeSelector(
                        selected = dialogTop,
                        onSelect = { dialogTop = it },
                    )
                    Text(
                        text = stringResource(dialogTop.displayLabelRes()),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    LwcChart(
                        candles = topCandles,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        settings = settings,
                        darkTheme = isSystemInDarkTheme(),
                        onFullscreen = { fullscreen = false },
                    )
                    TimeframeSelector(
                        selected = dialogBottom,
                        onSelect = { dialogBottom = it },
                    )
                    Text(
                        text = stringResource(dialogBottom.displayLabelRes()),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    LwcChart(
                        candles = bottomCandles,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        settings = settings,
                        darkTheme = isSystemInDarkTheme(),
                        onFullscreen = { fullscreen = false },
                    )
                }
            }
        }
    }

    if (showIndicators) {
        IndicatorSheet(
            initial = settings,
            onDismiss = { showIndicators = false },
            onTestNotification = {
                if (hasNotificationPermission(context)) {
                    SidewayAlertNotifier.notifyTest(
                        context,
                        state.candles.lastOrNull()?.close,
                    )
                } else {
                    pendingTest = true
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onApply = { next ->
                if (next.alertMode != AlertMode.OFF && !hasNotificationPermission(context)) {
                    pendingAlert = next
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    settings = next
                    saveIndicatorSettings(context, next)
                    SidewayAlertService.start(
                        context,
                        state.selectedTimeframe,
                        next.alertMode,
                    )
                }
                showIndicators = false
            },
        )
    }

    if (showHistory) {
        AlertHistorySheet(
            records = history,
            onRefresh = { history = loadAlertHistory(context) },
            onDismiss = { showHistory = false },
            onClear = {
                clearAlertHistory(context)
                history = emptyList()
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertHistorySheet(
    records: List<AlertRecord>,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    // Alerts can arrive while the sheet is open; the stored history is cheap to re-read.
    LaunchedEffect(Unit) {
        while (true) {
            delay(2_000)
            onRefresh()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
    ) {
        val locale = LocalLocale.current.platformLocale
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.alert_history_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onClear, enabled = records.isNotEmpty()) {
                    Text(stringResource(R.string.alert_history_clear))
                }
            }
            if (records.isEmpty()) {
                Text(
                    text = stringResource(R.string.alert_history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                ) {
                    records.forEach { record ->
                        val direction = stringResource(
                            if (record.direction == AlertDirection.UP) {
                                R.string.alert_direction_up
                            } else {
                                R.string.alert_direction_down
                            },
                        )
                        Text(
                            text = stringResource(
                                R.string.alert_history_item,
                                SimpleDateFormat("HH:mm:ss dd/MM", locale)
                                    .format(Date(record.postedAt)),
                                if (record.isBreakout) "Br" else "Re",
                                direction,
                                String.format(Locale.US, "%.2f", record.price),
                                record.rsi?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        )
                        HorizontalDivider()
                    }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            ) {
                Text(stringResource(R.string.alert_history_close))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndicatorSheet(
    initial: IndicatorSettings,
    onDismiss: () -> Unit,
    onTestNotification: () -> Unit,
    onApply: (IndicatorSettings) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.chart_indicators),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionTitle(R.string.indicator_section_swing)
                ToggleRow(R.string.indicator_sonic, draft.sonicEnabled) {
                    draft = draft.copy(sonicEnabled = it)
                }
                LengthRow(R.string.indicator_pac_length, draft.pacLength) {
                    draft = draft.copy(pacLength = it)
                }
                LengthRow(R.string.indicator_signal_length, draft.signalLength) {
                    draft = draft.copy(signalLength = it)
                }
                ToggleRow(R.string.indicator_bar_colors, draft.barColorsEnabled) {
                    draft = draft.copy(barColorsEnabled = it)
                }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                SectionTitle(R.string.indicator_section_rsi)
                ToggleRow(R.string.indicator_rsi, draft.rsiEnabled) {
                    draft = draft.copy(rsiEnabled = it)
                }
                LengthRow(R.string.indicator_rsi_length, draft.rsiLength) {
                    draft = draft.copy(rsiLength = it)
                }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                SectionTitle(R.string.indicator_section_box)
                ToggleRow(R.string.indicator_boxes, draft.boxesEnabled) {
                    draft = draft.copy(boxesEnabled = it)
                }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))

                SectionTitle(R.string.indicator_section_alerts)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    alertModeOptions.forEach { (mode, label) ->
                        FilterChip(
                            selected = draft.alertMode == mode,
                            onClick = { draft = draft.copy(alertMode = mode) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                OutlinedButton(
                    onClick = onTestNotification,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.indicator_test_notification))
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = { onApply(draft.clamped()) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            ) {
                Text(stringResource(R.string.indicator_apply))
            }
        }
    }
}

@Composable
private fun SectionTitle(labelRes: Int) {
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ToggleRow(labelRes: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LengthRow(labelRes: Int, value: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = value.toString(),
            onValueChange = { text -> text.toIntOrNull()?.let(onChange) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.width(110.dp),
        )
    }
}

private val alertModeOptions = listOf(
    AlertMode.OFF to R.string.alert_mode_off,
    AlertMode.BREAKOUT to R.string.alert_mode_breakout,
    AlertMode.RETEST to R.string.alert_mode_retest,
    AlertMode.BOTH to R.string.alert_mode_both,
)

private fun statusLabelRes(status: ChartStatus): Int = when (status) {
    ChartStatus.LOADING -> R.string.chart_status_loading
    ChartStatus.CONNECTED -> R.string.chart_status_connected
    ChartStatus.RECONNECTING -> R.string.chart_status_reconnecting
    ChartStatus.OFFLINE -> R.string.chart_status_offline
    ChartStatus.ERROR -> R.string.chart_status_error
    ChartStatus.EMPTY -> R.string.chart_status_empty
}

private fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

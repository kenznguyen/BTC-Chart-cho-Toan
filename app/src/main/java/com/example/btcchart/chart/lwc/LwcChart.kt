package com.example.btcchart.chart.lwc

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.example.btcchart.R
import com.example.btcchart.domain.Candle
import com.tradingview.lightweightcharts.api.chart.models.color.IntColor
import com.tradingview.lightweightcharts.api.chart.models.color.toIntColor
import com.tradingview.lightweightcharts.api.exception.ChartBridgeException
import com.tradingview.lightweightcharts.api.interfaces.PaneApi
import com.tradingview.lightweightcharts.api.interfaces.SeriesApi
import com.tradingview.lightweightcharts.api.options.models.applyLineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.candlestickSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.chartOptions
import com.tradingview.lightweightcharts.api.options.models.layoutOptions
import com.tradingview.lightweightcharts.api.options.models.lineSeriesOptions
import com.tradingview.lightweightcharts.api.options.models.priceLineOptions
import com.tradingview.lightweightcharts.api.options.models.timeScaleOptions
import com.tradingview.lightweightcharts.api.series.common.PriceLine
import com.tradingview.lightweightcharts.api.series.common.SeriesData
import com.tradingview.lightweightcharts.api.series.enums.LineStyle
import com.tradingview.lightweightcharts.api.series.enums.SeriesMarkerPosition
import com.tradingview.lightweightcharts.api.series.enums.SeriesMarkerShape
import com.tradingview.lightweightcharts.api.series.enums.SeriesType
import com.tradingview.lightweightcharts.api.series.models.CandlestickData
import com.tradingview.lightweightcharts.api.series.models.LineData
import com.tradingview.lightweightcharts.api.series.models.LogicalRange
import com.tradingview.lightweightcharts.api.series.models.SeriesMarker
import com.tradingview.lightweightcharts.api.series.models.Time
import com.tradingview.lightweightcharts.api.series.models.WhitespaceData
import com.tradingview.lightweightcharts.view.ChartsView

private val UP = 0xFF26A69A.toInt().toIntColor()
private val DOWN = 0xFFEF5350.toInt().toIntColor()
private val PAC = 0xFFF59E0B.toInt().toIntColor()
private val SIGNAL = 0xFF475569.toInt().toIntColor()
private val RSI_LINE = 0xFF7C3AED.toInt().toIntColor()
private val SUPPORT_BOX = 0xFFEF4444.toInt().toIntColor()
private val RESISTANCE_BOX = 0xFF089981.toInt().toIntColor()

internal fun SwingBarColor.toChartColor(): IntColor = when (this) {
    SwingBarColor.LIME -> 0xFF84CC16.toInt().toIntColor()
    SwingBarColor.RED -> 0xFFEF4444.toInt().toIntColor()
    SwingBarColor.GREEN -> 0xFF16A34A.toInt().toIntColor()
    SwingBarColor.ORANGE -> 0xFFF97316.toInt().toIntColor()
}

/** LWC treats numeric time as Unix seconds; app candles are epoch milliseconds. */
internal fun toUnixSeconds(epochMs: Long): Long = epochMs / 1000L

/** LWC treats numeric time as Unix seconds; app candles are epoch milliseconds. */
internal fun toCandlestickData(
    candles: List<LwcCandle>,
    barColors: List<SwingBarColor> = emptyList(),
): List<CandlestickData> =
    candles.mapIndexed { index, candle ->
        val upDown = if (candle.close >= candle.open) UP else DOWN
        val color = barColors.getOrNull(index)?.toChartColor() ?: upDown
        CandlestickData(
            time = Time.Utc(toUnixSeconds(candle.time)),
            open = candle.open.toFloat(),
            high = candle.high.toFloat(),
            low = candle.low.toFloat(),
            close = candle.close.toFloat(),
            color = color,
            borderColor = color,
            wickColor = color,
        )
    }

internal fun toLineData(candles: List<LwcCandle>, values: List<Double>): List<LineData> =
    candles.mapIndexedNotNull { index, candle ->
        val value = values.getOrNull(index)
        if (value == null || !value.isFinite()) {
            null
        } else {
            LineData(time = Time.Utc(toUnixSeconds(candle.time)), value = value.toFloat())
        }
    }

/** Keeps NaN bars as LWC whitespace so separate box segments are not joined by a step line. */
internal fun toGapLineData(candles: List<LwcCandle>, values: List<Double>): List<SeriesData> =
    candles.mapIndexed { index, candle ->
        val time = Time.Utc(toUnixSeconds(candle.time))
        val value = values.getOrNull(index)
        if (value != null && value.isFinite()) {
            LineData(time = time, value = value.toFloat())
        } else {
            WhitespaceData(time = time)
        }
    }

internal fun toMarkers(candles: List<LwcCandle>, swing: SwingToolResult): List<SeriesMarker> =
    buildList {
        candles.forEachIndexed { index, candle ->
            val time = Time.Utc(toUnixSeconds(candle.time))
            if (swing.buy.getOrElse(index) { false }) {
                add(
                    SeriesMarker(
                        time = time,
                        position = SeriesMarkerPosition.BELOW_BAR,
                        shape = SeriesMarkerShape.ARROW_UP,
                        color = UP,
                        text = "B",
                    ),
                )
            }
            if (swing.sell.getOrElse(index) { false }) {
                add(
                    SeriesMarker(
                        time = time,
                        position = SeriesMarkerPosition.ABOVE_BAR,
                        shape = SeriesMarkerShape.ARROW_DOWN,
                        color = DOWN,
                        text = "S",
                    ),
                )
            }
        }
    }

private fun ChartsView.applyDefaultRange(total: Int) {
    val range = initialRange(total)
    if (!range.isEmpty()) {
        api.timeScale.setVisibleLogicalRange(
            LogicalRange(range.first.toFloat(), (range.last + 1).toFloat()),
        )
    }
}

/**
 * Hosts TradingView Lightweight Charts with candlesticks, Swing Tool overlays (PAC ×3, signal
 * EMA), Swing Tool buy/sell markers and bar colors, pivot break/retest box edges, and a Wilder
 * RSI pane. The library owns
 * crosshair, tooltip, axes, pan and pinch. WebView bridge errors are surfaced, never allowed to
 * crash the main thread. [resetRequest] is an incrementing token: any change resets to latest 80.
 */
@Composable
internal fun LwcChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    isEmpty: Boolean = false,
    resetRequest: Int = 0,
    settings: IndicatorSettings = IndicatorSettings.Default,
    onError: (ChartBridgeException) -> Unit = {},
) {
    var chartsView by remember { mutableStateOf<ChartsView?>(null) }
    var rsiPane by remember { mutableStateOf<PaneApi?>(null) }
    val series = remember { mutableMapOf<String, SeriesApi>() }
    var readyCount by remember { mutableIntStateOf(0) }
    var priceLine by remember { mutableStateOf<PriceLine?>(null) }
    var chartError by remember { mutableStateOf<String?>(null) }

    val ordered = remember(candles) { orderedCandles(candles) }
    val lwcCandles = remember(ordered) { toLwcCandles(ordered) }
    val swing = remember(ordered, settings.pacLength, settings.signalLength) {
        swingTool(ordered, settings.pacLength, settings.signalLength)
    }
    val rsi = remember(ordered, settings.rsiLength) { rsiSeries(ordered, settings.rsiLength) }
    val retests = remember(ordered) { analyzeBreaksAndRetests(ordered) }
    val lastClose = remember(lwcCandles) { lwcCandles.lastOrNull()?.close }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ChartsView(context).apply {
                    chartsView = this
                    setOnErrorListener { error ->
                        chartError = error.message
                        onError(error)
                    }
                    subscribeOnChartStateChange { state ->
                        when (state) {
                            is ChartsView.State.Ready -> {
                                api.applyOptions(
                                    chartOptions {
                                        autoSize = true
                                        layout = layoutOptions {
                                            textColor = 0xFF1F2937.toInt().toIntColor()
                                        }
                                        timeScale = timeScaleOptions {
                                            timeVisible = true
                                            secondsVisible = false
                                        }
                                    },
                                )
                                api.addCandlestickSeries(
                                    candlestickSeriesOptions {
                                        upColor = UP
                                        downColor = DOWN
                                        priceLineVisible = false
                                        lastValueVisible = false
                                    },
                                ) { created ->
                                    series["candles"] = created
                                    readyCount++
                                }
                                fun line(name: String, color: IntColor, dotted: Boolean = false) {
                                    api.addLineSeries(
                                        lineSeriesOptions {
                                            this.color = color
                                            lineWidth = com.tradingview.lightweightcharts.api.series.enums.LineWidth.ONE
                                            if (dotted) lineStyle = LineStyle.DOTTED
                                        },
                                    ) { created ->
                                        series[name] = created
                                        readyCount++
                                    }
                                }
                                line("pacLow", PAC)
                                line("pacClose", PAC)
                                line("pacHigh", PAC)
                                line("signal", SIGNAL)
                                line("resTop", RESISTANCE_BOX, dotted = true)
                                line("resBottom", RESISTANCE_BOX, dotted = true)
                                line("supTop", SUPPORT_BOX, dotted = true)
                                line("supBottom", SUPPORT_BOX, dotted = true)
                                api.addPane(preserveEmptyPane = true) { pane ->
                                    rsiPane = pane
                                    pane.setStretchFactor(0.35f)
                                    pane.addSeries(SeriesType.LINE, lineSeriesOptions { color = RSI_LINE }) { created ->
                                        created.createPriceLine(
                                            priceLineOptions {
                                                price = 70f
                                                axisLabelVisible = true
                                            },
                                        )
                                        created.createPriceLine(
                                            priceLineOptions {
                                                price = 30f
                                                axisLabelVisible = true
                                            },
                                        )
                                        series["rsi"] = created
                                        readyCount++
                                    }
                                }
                            }
                            is ChartsView.State.Error -> chartError = state.exception.message
                            is ChartsView.State.Preparing -> Unit
                        }
                    }
                }
            },
        )

        if (isEmpty || lwcCandles.isEmpty() || chartError != null) {
            Text(
                text = chartError
                    ?: stringResource(if (isLoading) R.string.chart_loading else R.string.chart_no_data),
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    LaunchedEffect(readyCount, ordered, settings) {
        if (readyCount == 0) return@LaunchedEffect
        val sonic = settings.sonicEnabled
        val candlesSeries = series["candles"]
        candlesSeries?.setData(
            toCandlestickData(
                lwcCandles,
                if (sonic && settings.barColorsEnabled) swing.barColors else emptyList(),
            ),
        )
        candlesSeries?.setMarkers(
            if (sonic && settings.markersEnabled) toMarkers(lwcCandles, swing) else emptyList(),
        )
        fun update(name: String, values: List<Double>, visible: Boolean, gaps: Boolean = false) {
            val target = series[name] ?: return
            target.setData(
                if (gaps) toGapLineData(lwcCandles, values) else toLineData(lwcCandles, values),
            )
            target.applyLineSeriesOptions { lineVisible = visible }
        }
        update("pacLow", swing.pacLow, sonic)
        update("pacClose", swing.pacClose, sonic)
        update("pacHigh", swing.pacHigh, sonic)
        update("signal", swing.signalMA, sonic)
        update("resTop", retests.resistanceTop, settings.alertEnabled, gaps = true)
        update("resBottom", retests.resistanceBottom, settings.alertEnabled, gaps = true)
        update("supTop", retests.supportTop, settings.alertEnabled, gaps = true)
        update("supBottom", retests.supportBottom, settings.alertEnabled, gaps = true)
        update("rsi", rsi, settings.rsiEnabled)
        rsiPane?.setStretchFactor(if (settings.rsiEnabled) 0.35f else 0f)
    }

    // One price line per candle series, moved by applyOptions; createPriceLine is additive.
    LaunchedEffect(readyCount, lastClose) {
        val current = series["candles"] ?: return@LaunchedEffect
        val price = lastClose
        val existing = priceLine
        when {
            price == null && existing != null -> {
                current.removePriceLine(existing)
                priceLine = null
            }
            price == null -> Unit
            existing == null -> {
                priceLine = current.createPriceLine(
                    priceLineOptions {
                        this.price = price.toFloat()
                        axisLabelVisible = true
                    },
                )
            }
            else -> existing.applyOptions(
                priceLineOptions {
                    this.price = price.toFloat()
                    axisLabelVisible = true
                },
            )
        }
    }

    // Default and Reset viewport: latest 80 candles, still pannable back through all data.
    LaunchedEffect(resetRequest, readyCount, lwcCandles.size) {
        val view = chartsView ?: return@LaunchedEffect
        if (readyCount == 0) return@LaunchedEffect
        view.applyDefaultRange(lwcCandles.size)
    }
}
package com.example.btcchart.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.btcchart.domain.Candle
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.TextComponent

/** Giá close cuối cùng sau cùng một bước sort/dedupe dùng cho nến. */
internal fun lastPrice(candles: List<Candle>): Double? = lastPriceInfo(candles)?.first

/** Giá close + hướng tăng/giảm của nến cuối, nguồn duy nhất cho line và decoration extras. */
internal fun lastPriceInfo(candles: List<Candle>): Pair<Double, Boolean>? =
    CandleChartModel.orderedCandles(candles)
        .lastOrNull { it.close.isFinite() }
        ?.let { it.close to (it.close >= it.open) }

/** Đường ngang tại giá hiện tại; giá được đưa vào model extras cùng transaction với nến. */
@Composable
internal fun rememberLastPriceLine(isUp: Boolean): HorizontalLine {
    val color = if (isUp) Color(0xFF26A69A) else Color(0xFFEF5350)
    val line = remember(isUp) { LineComponent(fill = Fill(color)) }
    val label = remember { TextComponent(lineCount = 1) }
    return remember(isUp) {
        HorizontalLine(
            y = { store -> store.getOrNull(CandleChartModel.LastPriceKey)?.price ?: 0.0 },
            line = line,
            labelComponent = label,
            label = { store ->
                store.getOrNull(CandleChartModel.LastPriceKey)
                    ?.let { formatAxisPrice(it.price) }
                    ?: ""
            },
            verticalAxisPosition = Axis.Position.Vertical.End,
        )
    }
}

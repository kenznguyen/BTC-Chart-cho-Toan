package com.example.btcchart.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.example.btcchart.domain.Candle
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine

/** Giá close cuối cùng sau cùng một bước sort/dedupe dùng cho nến. */
internal fun lastPrice(candles: List<Candle>): Double? =
    CandleChartModel.orderedCandles(candles).lastOrNull { it.close.isFinite() }?.close

/** Đường ngang tại giá hiện tại; giá được đưa vào model extras cùng transaction với nến. */
@Composable
internal fun rememberLastPriceLine(): HorizontalLine {
    val line = remember { LineComponent(fill = Fill(Color(0xFF26A69A))) }
    return remember {
        HorizontalLine(
            y = { store -> store.getOrNull(CandleChartModel.LastPriceKey) ?: 0.0 },
            line = line,
        )
    }
}

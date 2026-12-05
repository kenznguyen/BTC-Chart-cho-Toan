package com.example.btcchart.chart

import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.common.data.ExtraStore

/**
 * Giữ y-range ổn định trong lúc nến realtime cập nhật. Vico's `auto` đưa 0 vào range
 * (làm nến BTC bị nén), còn `Intrinsic` bám sát min/max từng tick (làm chart nhảy).
 * Provider này chỉ mở rộng range khi giá đi ra ngoài vùng hiện tại và không thu hẹp lại.
 */
internal class StableCandleRangeProvider : CartesianLayerRangeProvider {
    private data class Range(val min: Double, val max: Double)

    @Volatile
    private var current: Range? = null

    @Synchronized
    fun reset() {
        current = null
    }

    @Synchronized
    internal fun adjust(minY: Double, maxY: Double): Pair<Double, Double> {
        val existing = current
        val rawMin = if (minY.isFinite()) minY else existing?.min ?: 0.0
        val rawMax = if (maxY.isFinite()) maxY else existing?.max ?: 1.0
        // Vico calls the provider with a zero range while the model is empty/placeholder.
        // Caching that would expand the first real update from zero and squash the candles.
        if (rawMin == 0.0 && rawMax == 0.0) {
            return existing?.let { it.min to it.max } ?: (-1.0 to 1.0)
        }
        val low = minOf(rawMin, rawMax)
        val high = maxOf(rawMin, rawMax)

        val next = when {
            existing == null -> {
                val span = maxOf(high - low, 1.0)
                val pad = span * PADDING_RATIO
                Range(low - pad, high + pad)
            }
            low >= existing.min && high <= existing.max -> return existing.min to existing.max
            else -> {
                val span = maxOf(existing.max - existing.min, 1.0)
                val pad = span * EXPAND_RATIO
                Range(
                    min = minOf(existing.min, low - pad),
                    max = maxOf(existing.max, high + pad),
                )
            }
        }

        current = next
        return next.min to next.max
    }

    override fun getMinY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        adjust(minY, maxY).first

    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        adjust(minY, maxY).second

    private companion object {
        const val PADDING_RATIO = 0.05
        const val EXPAND_RATIO = 0.02
    }
}

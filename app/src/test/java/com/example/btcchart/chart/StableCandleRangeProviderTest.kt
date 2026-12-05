package com.example.btcchart.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StableCandleRangeProviderTest {
    @Test
    fun initialRangeHasPaddingAndContainsPrices() {
        val provider = StableCandleRangeProvider()
        val (min, max) = provider.adjust(43_000.0, 43_100.0)

        assertTrue(min < 43_000.0)
        assertTrue(max > 43_100.0)
        assertTrue(max - min > 100.0)
    }

    @Test
    fun rangeStaysStableWhilePricesRemainInside() {
        val provider = StableCandleRangeProvider()
        val initial = provider.adjust(43_000.0, 43_100.0)

        assertEquals(initial, provider.adjust(43_020.0, 43_080.0))
        assertEquals(initial, provider.adjust(43_000.0, 43_100.0))
    }

    @Test
    fun rangeExpandsForNewExtremesAndDoesNotShrinkBack() {
        val provider = StableCandleRangeProvider()
        val initial = provider.adjust(43_000.0, 43_100.0)
        val expanded = provider.adjust(42_900.0, 43_200.0)

        assertTrue(expanded.first < initial.first)
        assertTrue(expanded.second > initial.second)
        assertEquals(expanded, provider.adjust(43_000.0, 43_100.0))
    }

    @Test
    fun resetRebuildsRangeFromNewSnapshot() {
        val provider = StableCandleRangeProvider()
        provider.adjust(43_000.0, 43_100.0)
        provider.adjust(42_900.0, 43_200.0)
        provider.reset()

        val afterReset = provider.adjust(43_100.0, 43_200.0)
        assertTrue(afterReset.first > 42_900.0)
        assertTrue(afterReset.second < 43_300.0)
    }

    @Test
    fun zeroRangeIsNotCached() {
        val provider = StableCandleRangeProvider()

        assertEquals(-1.0 to 1.0, provider.adjust(0.0, 0.0))
        val real = provider.adjust(43_000.0, 43_100.0)
        assertTrue(real.first > 40_000.0)
        assertTrue(real.second > 43_100.0)
    }

    @Test
    fun nonFiniteInputsProduceFiniteRange() {
        val provider = StableCandleRangeProvider()
        val (min, max) = provider.adjust(Double.NaN, Double.POSITIVE_INFINITY)

        assertTrue(min.isFinite())
        assertTrue(max.isFinite())
        assertTrue(min < max)
    }
}

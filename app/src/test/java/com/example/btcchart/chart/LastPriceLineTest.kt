package com.example.btcchart.chart

import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastPriceLineTest {
    @Test
    fun emptySnapshotHasNoPrice() {
        assertNull(lastPrice(emptyList()))
    }

    @Test
    fun priceUsesLatestOpenTimeNotListOrder() {
        val candles = listOf(
            candle(openTime = 2_000, close = 100.0),
            candle(openTime = 1_000, close = 50.0),
        )
        assertEquals(100.0, lastPrice(candles)!!, 0.0)
    }

    @Test
    fun duplicateKeyUsesDeterministicMergedClose() {
        val candles = listOf(
            candle(openTime = 1_000, close = 50.0),
            candle(openTime = 1_000, close = 60.0),
        )
        assertEquals(60.0, lastPrice(candles)!!, 0.0)
    }

    @Test
    fun nonFiniteCloseIsIgnored() {
        val candles = listOf(
            candle(openTime = 1_000, close = 50.0),
            candle(openTime = 2_000, close = Double.NaN),
        )
        assertEquals(50.0, lastPrice(candles)!!, 0.0)
    }

    @Test
    fun directionFollowsLastCloseVersusOpen() {
        val up = lastPriceInfo(listOf(candle(openTime = 1_000, close = 101.0)))!!
        assertEquals(true, up.second)
        val down = lastPriceInfo(
            listOf(candle(openTime = 1_000, close = 99.0).copy(open = 100.0)),
        )!!
        assertEquals(false, down.second)
    }

    private fun candle(openTime: Long, close: Double): Candle = Candle(
        symbol = "BTCUSDT",
        interval = Timeframe.M1,
        openTime = openTime,
        closeTime = openTime + 59_999,
        open = close - 1.0,
        high = close + 1.0,
        low = close - 2.0,
        close = close,
        volume = 1.0,
        isClosed = false,
    )
}

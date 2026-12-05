package com.example.btcchart.chart

import com.example.btcchart.domain.BtcUsdt
import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.Timeframe
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the app-owned Candle → Vico series conversion and the producer update
 * entry point. No network, no Android runtime, no Compose, no fake market data: all values are
 * synthetic test inputs. The Vico producer is only used to verify that update submission works;
 * model internals are not read back (that is Task 8's manual chart smoke).
 */
class CandleChartModelTest {

    private fun candle(
        openTime: Long = 1_700_000_000_000L,
        symbol: String = BtcUsdt.EXCHANGE_SYMBOL,
        interval: Timeframe = Timeframe.M1,
        open: Double = 100.0,
        high: Double = 110.0,
        low: Double = 90.0,
        close: Double = 105.0,
        volume: Double = 1.0,
        isClosed: Boolean = true,
    ): Candle = Candle(
        symbol = symbol,
        interval = interval,
        openTime = openTime,
        closeTime = openTime + 59_999L,
        open = open,
        high = high,
        low = low,
        close = close,
        volume = volume,
        isClosed = isClosed,
    )

    @Test
    fun emptyCandlesProduceEmptySeries() {
        val series = CandleChartModel.toVicoCandles(emptyList())

        assertTrue(series.x.isEmpty())
        assertTrue(series.opening.isEmpty())
        assertTrue(series.closing.isEmpty())
        assertTrue(series.low.isEmpty())
        assertTrue(series.high.isEmpty())
    }

    @Test
    fun toVicoCandlesSortsByOpenTimeThenSymbolThenInterval() {
        val input = listOf(
            candle(openTime = 300L, interval = Timeframe.M5, open = 3.0),
            candle(openTime = 100L, symbol = "ETHUSDT", open = 1.0),
            candle(openTime = 300L, symbol = "AAAUSDT", open = 2.0),
            candle(openTime = 300L, interval = Timeframe.M1, open = 4.0),
            candle(openTime = 200L, open = 5.0),
        )

        val series = CandleChartModel.toVicoCandles(input)

        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0), series.x)
        assertEquals(listOf(1.0, 5.0, 2.0, 4.0, 3.0), series.opening)
    }

    @Test
    fun toVicoCandlesDeduplicatesBySymbolIntervalOpenTime() {
        val input = listOf(
            candle(openTime = 1L, close = 100.0, isClosed = true),
            candle(openTime = 1L, close = 999.0, isClosed = false),
            candle(openTime = 1L, close = 101.0, isClosed = true),
        )

        val series = CandleChartModel.toVicoCandles(input)

        assertEquals(listOf(0.0), series.x)
        assertEquals(listOf(101.0), series.closing)
    }

    @Test
    fun toVicoCandlesUsesStableChronologicalXDespiteTimeGaps() {
        val input = listOf(
            candle(openTime = 100L, open = 1.0),
            candle(openTime = 900_000L, open = 2.0),
            candle(openTime = 900_001L, open = 3.0),
        )

        val series = CandleChartModel.toVicoCandles(input)

        assertEquals(listOf(0.0, 1.0, 2.0), series.x)
    }

    @Test
    fun toVicoCandlesMapsOhlcFieldsExactly() {
        val input = listOf(
            candle(openTime = 1L, open = 101.0, high = 119.0, low = 88.0, close = 117.0),
            candle(openTime = 2L, open = 201.0, high = 229.0, low = 188.0, close = 217.0),
        )

        val series = CandleChartModel.toVicoCandles(input)

        assertEquals(listOf(101.0, 201.0), series.opening)
        assertEquals(listOf(117.0, 217.0), series.closing)
        assertEquals(listOf(88.0, 188.0), series.low)
        assertEquals(listOf(119.0, 229.0), series.high)
    }

    @Test
    fun toVicoCandlesSupportsD1Timeframe() {
        val input = listOf(
            candle(openTime = 1L, interval = Timeframe.D1, open = 10.0, high = 25.0, low = 5.0, close = 20.0),
            candle(openTime = 2L, interval = Timeframe.D1, open = 20.0, high = 35.0, low = 15.0, close = 30.0),
        )

        val series = CandleChartModel.toVicoCandles(input)

        assertEquals(listOf(0.0, 1.0), series.x)
        assertEquals(listOf(10.0, 20.0), series.opening)
        assertEquals(listOf(20.0, 30.0), series.closing)
    }

    @Test
    fun toVicoCandlesDoesNotPassVolumeToVicoModel() {
        // Kotlin's Compose stability plugin adds a synthetic `$stable` field; ignore `$` fields.
        val fieldNames = CandleChartModel.Series::class.java.declaredFields
            .map { it.name }
            .filterNot { it.startsWith('$') }
            .toSet()

        assertEquals(setOf("x", "opening", "closing", "low", "high"), fieldNames)
        assertFalse(fieldNames.contains("volume"))

        val withVolume = CandleChartModel.toVicoCandles(listOf(candle(volume = 1.0)))
        val withoutVolume = CandleChartModel.toVicoCandles(listOf(candle(volume = 999.0)))
        assertEquals(withVolume, withoutVolume)
    }

    @Test
    fun toVicoCandlesKeepsDifferentSymbolsAndIntervalsSeparate() {
        val input = listOf(
            candle(openTime = 1L, symbol = BtcUsdt.EXCHANGE_SYMBOL, interval = Timeframe.M1, open = 1.0),
            candle(openTime = 1L, symbol = "ETHUSDT", interval = Timeframe.M1, open = 2.0),
            candle(openTime = 1L, symbol = BtcUsdt.EXCHANGE_SYMBOL, interval = Timeframe.M5, open = 3.0),
        )

        val series = CandleChartModel.toVicoCandles(input)

        // Same openTime: BTCUSDT/M1, BTCUSDT/M5, then ETHUSDT/M1 (symbol, then interval name).
        assertEquals(listOf(0.0, 1.0, 2.0), series.x)
        assertEquals(listOf(1.0, 3.0, 2.0), series.opening)
    }

    @Test
    fun toVicoCandlesDoesNotFabricateCandles() {
        val unique = listOf(
            candle(openTime = 1L),
            candle(openTime = 2L),
        )

        val series = CandleChartModel.toVicoCandles(unique)

        assertEquals(unique.size, series.x.size)
        assertTrue(CandleChartModel.toVicoCandles(emptyList()).x.isEmpty())
    }

    @Test
    fun toVicoCandlesIsPureAndSafeFromBackgroundThreads() = runBlocking {
        val input = mutableListOf(candle(openTime = 2L), candle(openTime = 1L))
        val original = input.toList()

        val expected = CandleChartModel.toVicoCandles(original)
        val fromBackground = withContext(Dispatchers.Default) {
            CandleChartModel.toVicoCandles(input)
        }

        assertEquals(expected, fromBackground)
        assertEquals(original, input)
    }

    @Test
    fun hasCandlesRequiresSnapshotPresentAndNotMarkedEmpty() {
        val candles = listOf(candle(openTime = 1L))

        assertTrue(hasCandles(isEmpty = false, candles = candles))
        assertFalse(hasCandles(isEmpty = true, candles = candles))
        assertFalse(hasCandles(isEmpty = false, candles = emptyList()))
        assertFalse(hasCandles(isEmpty = true, candles = emptyList()))
    }

    @Test
    fun updateCandlesWithEmptySnapshotIsNoOp() = runBlocking {
        val producer = CartesianChartModelProducer()
        val valid = candle(
            openTime = 1L,
            open = 9.0,
            high = 11.0,
            low = 8.0,
            close = 10.0,
        )

        // Vico throws `Series can't be empty` if an empty model is submitted. Both calls must
        // complete normally: empty snapshots leave the producer untouched, including after data.
        producer.updateCandles(emptyList())
        producer.updateCandles(listOf(valid))
        producer.updateCandles(emptyList())
    }

    @Test
    fun updateCandlesSubmitsOrderedSnapshotsFromCallerThread() = runBlocking {
        val producer = CartesianChartModelProducer()
        val callerThread = Thread.currentThread()
        // Vico validates OHLC consistency, so these fixtures use a valid low <= open/close <= high.
        val first = candle(
            openTime = 1L,
            open = 9.0,
            high = 11.0,
            low = 8.0,
            close = 10.0,
        )
        val second = candle(
            openTime = 2L,
            open = 19.0,
            high = 21.0,
            low = 18.0,
            close = 20.0,
        )

        // Guarded list fails if the app reads candles from Vico's background transaction thread.
        val guarded = object : AbstractList<Candle>() {
            override val size: Int = 2
            override fun get(index: Int): Candle {
                check(Thread.currentThread() === callerThread) {
                    "candles were read off the caller thread"
                }
                return listOf(first, second)[index]
            }
        }

        producer.updateCandles(guarded)
        producer.updateCandles(listOf(second))

        // Reaching here means both transactions were accepted and serialized by Vico.
        assertEquals(2, guarded.size)
    }

    @Test
    fun timeAxisExtrasCarryOrderedTimesAndInterval() {
        val first = candle(openTime = 2L, open = 9.0, high = 11.0, low = 8.0, close = 10.0)
        val last = candle(openTime = 1L, open = 19.0, high = 21.0, low = 18.0, close = 20.0)

        val extras = CandleChartModel.timeAxisExtras(listOf(first, last))

        assertEquals(listOf(1L, 2L), extras.openTimes)
        assertEquals(com.example.btcchart.domain.Timeframe.M1, extras.interval)
    }
}

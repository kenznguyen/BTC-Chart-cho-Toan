package com.example.btcchart.data.binance

import com.example.btcchart.data.FakeCandleRepository
import com.example.btcchart.domain.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedCandleStreamsTest {
    @Test
    fun sameKeySharesOneUpstreamAndDifferentKeysDoNot() {
        val fake = FakeCandleRepository()
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val shared = SharedCandleStreams(fake, scope)

        shared.observeCandles("BTCUSDT", Timeframe.M1, 500)
        shared.observeCandles("BTCUSDT", Timeframe.M1, 500)
        assertEquals(1, fake.calls.size)

        shared.observeCandles("BTCUSDT", Timeframe.M5, 500)
        shared.observeCandles("BTCUSDT", Timeframe.M1, 1_500)
        assertEquals(3, fake.calls.size)
        scope.cancel()
    }
}

package com.example.btcchart.ui

import com.example.btcchart.data.ConnectionState
import com.example.btcchart.domain.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure UI-status mapping tests: no Compose, no Android runtime, no network, no snapshots.
 * The mapping derives EMPTY from "no candles" rather than treating it as a connection state,
 * and never reports a false CONNECTED when there is no data. Stale data stays a separate UI
 * concern: a non-terminal connection with candles keeps its connection label.
 */
class ChartScreenStateTest {

    @Test
    fun loadingIsShownWithOrWithoutCandles() {
        assertEquals(ChartStatus.LOADING, statusLabel(ConnectionState.LOADING, false))
        assertEquals(ChartStatus.LOADING, statusLabel(ConnectionState.LOADING, true))
    }

    @Test
    fun connectedWithoutCandlesIsEmptyNeverFalseConnected() {
        assertEquals(ChartStatus.EMPTY, statusLabel(ConnectionState.CONNECTED, false))
        assertEquals(ChartStatus.CONNECTED, statusLabel(ConnectionState.CONNECTED, true))
    }

    @Test
    fun reconnectingOfflineAndErrorMapDirectlyWithStaleShownSeparately() {
        assertEquals(ChartStatus.RECONNECTING, statusLabel(ConnectionState.RECONNECTING, true))
        assertEquals(ChartStatus.RECONNECTING, statusLabel(ConnectionState.RECONNECTING, false))
        assertEquals(ChartStatus.OFFLINE, statusLabel(ConnectionState.OFFLINE, true))
        assertEquals(ChartStatus.OFFLINE, statusLabel(ConnectionState.OFFLINE, false))
        assertEquals(ChartStatus.ERROR, statusLabel(ConnectionState.ERROR, true))
        assertEquals(ChartStatus.ERROR, statusLabel(ConnectionState.ERROR, false))
    }

    @Test
    fun defaultDialogTimeframesUsesM15H1Pair() {
        assertEquals(Timeframe.M15 to Timeframe.H1, defaultDialogTimeframes(Timeframe.M15))
        assertEquals(Timeframe.H1 to Timeframe.M15, defaultDialogTimeframes(Timeframe.H1))
        assertEquals(Timeframe.D1 to Timeframe.M15, defaultDialogTimeframes(Timeframe.D1))
    }
}

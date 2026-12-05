package com.example.btcchart.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.btcchart.data.CandleRepository
import com.example.btcchart.data.CandleStreamEvent
import com.example.btcchart.data.ConnectionState
import com.example.btcchart.domain.BtcUsdt
import com.example.btcchart.domain.Candle
import com.example.btcchart.domain.CandleMerger
import com.example.btcchart.domain.Timeframe
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the immutable chart state and the single Vico model producer. Networking stays in the
 * repository; Vico transactions are performed by `CandleChartModel.updateCandles` from the UI.
 *
 * The dispatcher is injectable only so JVM tests can drive collection synchronously with
 * `Dispatchers.Unconfined` without a `kotlinx-coroutines-test` dependency; production uses IO.
 */
class ChartViewModel(
    private val repository: CandleRepository,
    private val collectionDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChartUiState())
    val uiState: StateFlow<ChartUiState> = _uiState.asStateFlow()

    /** Created once and never replaced; safe to hand to the chart host for the whole lifetime. */
    val chartModelProducer: CartesianChartModelProducer = CartesianChartModelProducer()

    private var collectionJob: Job? = null
    private var paused = false

    /**
     * Invalidation token for in-flight collectors. `@Volatile` so a callback already running on
     * [collectionDispatcher] observes a `generation` bump from a serialized state transition.
     */
    @Volatile
    private var generation: Long = 0L

    init {
        startCollection()
    }

    @Synchronized
    fun onTimeframeSelected(timeframe: Timeframe) {
        if (timeframe == _uiState.value.selectedTimeframe) return
        generation++
        _uiState.update { current ->
            if (timeframe == current.selectedTimeframe) current
            else ChartUiState(
                selectedTimeframe = timeframe,
                loading = false,
                refreshing = true,
                connectionState = ConnectionState.LOADING,
            )
        }
        startCollection()
    }

    @Synchronized
    fun retry() {
        generation++
        _uiState.update { state ->
            state.copy(
                loading = false,
                refreshing = true,
                error = null,
                connectionState = ConnectionState.LOADING,
            )
        }
        startCollection()
    }

    @Synchronized
    fun onPause() {
        paused = true
        generation++
        collectionJob?.cancel()
        collectionJob = null
        _uiState.update { state ->
            val reconnecting =
                state.connectionState == ConnectionState.CONNECTED ||
                    state.connectionState == ConnectionState.LOADING
            state.copy(
                connectionState = if (reconnecting) ConnectionState.RECONNECTING else state.connectionState,
                refreshing = false,
            )
        }
    }

    @Synchronized
    fun onResume() {
        if (!paused) return
        paused = false
        retry()
    }

    @Synchronized
    override fun onCleared() {
        generation++
        collectionJob?.cancel()
        collectionJob = null
        closeModelProducer()
        super.onCleared()
    }

    private fun closeModelProducer() {
        // Vico 3.4.0's CartesianChartModelProducer exposes no close/dispose API and must not be
        // replaced after creation. onCleared is the explicit end of its lifetime: no further
        // transactions are submitted because the UI is gone and no new collection is started.
    }

    private fun startCollection() {
        collectionJob?.cancel()
        val token = generation
        val timeframe = _uiState.value.selectedTimeframe
        collectionJob = viewModelScope.launch(collectionDispatcher) {
            repository.observeCandles(
                BtcUsdt.EXCHANGE_SYMBOL,
                timeframe,
                BtcUsdt.historyLimit,
            ).collect { event -> applyEvent(event, token, timeframe) }
        }
    }

    /**
     * Single serialized state-transition path. The fast check below is not authoritative: every
     * branch re-checks the token and the timeframe inside the atomic [MutableStateFlow.update],
     * so a callback that was already running when a newer selection/pause invalidated it cannot
     * overwrite the newer state. `internal` only so the concurrency test can drive stale events.
     */
    @Synchronized
    internal fun applyEvent(event: CandleStreamEvent, token: Long, timeframe: Timeframe) {
        if (token != generation || timeframe != _uiState.value.selectedTimeframe) return
        when (event) {
            is CandleStreamEvent.Candles -> {
                _uiState.update { state ->
                    if (token != generation || state.selectedTimeframe != timeframe) {
                        state
                    } else {
                        val next = event.candles.forSelection(state.selectedTimeframe)
                        state.copy(
                            candles = next,
                            loading = false,
                            refreshing = false,
                            error = if (
                                state.connectionState == ConnectionState.CONNECTED ||
                                state.connectionState == ConnectionState.LOADING
                            ) null else state.error,
                            lastUpdateAt = if (next.isEmpty()) {
                                state.lastUpdateAt
                            } else {
                                System.currentTimeMillis()
                            },
                        )
                    }
                }
            }

            is CandleStreamEvent.CandleUpdate -> {
                val candle = event.candle
                if (candle.symbol != BtcUsdt.EXCHANGE_SYMBOL || candle.interval != timeframe) return
                _uiState.update { state ->
                    if (token != generation || state.selectedTimeframe != timeframe ||
                        candle.symbol != BtcUsdt.EXCHANGE_SYMBOL ||
                        candle.interval != state.selectedTimeframe
                    ) {
                        state
                    } else {
                        val merged = CandleMerger.merge(state.candles, listOf(candle))
                        if (merged == state.candles) state
                        else state.copy(candles = merged, lastUpdateAt = System.currentTimeMillis())
                    }
                }
            }

            is CandleStreamEvent.Connection -> {
                _uiState.update { state ->
                    if (token != generation || state.selectedTimeframe != timeframe) {
                        state
                    } else {
                        when {
                            event.state != ConnectionState.CONNECTED ->
                                state.copy(connectionState = event.state)

                            state.candles.isEmpty() ->
                                state.copy(loading = false, refreshing = false)

                            else ->
                                state.copy(
                                    connectionState = ConnectionState.CONNECTED,
                                    loading = false,
                                    refreshing = false,
                                    error = null,
                                )
                        }
                    }
                }
            }

            is CandleStreamEvent.Error -> {
                _uiState.update { state ->
                    if (token != generation || state.selectedTimeframe != timeframe) {
                        state
                    } else {
                        val connection = when {
                            !event.retryable -> ConnectionState.ERROR
                            state.candles.isEmpty() -> ConnectionState.OFFLINE
                            else -> ConnectionState.RECONNECTING
                        }
                        state.copy(
                            error = event.message,
                            connectionState = connection,
                            loading = false,
                            refreshing = false,
                        )
                    }
                }
            }
        }
    }

    private fun List<Candle>.forSelection(timeframe: Timeframe): List<Candle> =
        filter { it.symbol == BtcUsdt.EXCHANGE_SYMBOL && it.interval == timeframe }
}

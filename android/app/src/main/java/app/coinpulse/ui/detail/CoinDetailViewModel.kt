package app.coinpulse.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.coinpulse.core.Clock
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Token
import app.coinpulse.data.repository.AlertRepository
import app.coinpulse.data.repository.MarketRepository
import app.coinpulse.data.repository.MarketState
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.WatchlistRepository
import app.coinpulse.domain.AlertEngine
import app.coinpulse.domain.AlertKind
import app.coinpulse.domain.PriceAlert
import app.coinpulse.domain.Repeat
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CoinDetailUiState(
    val token: Token? = null,
    val tick: Tick? = null,
    val price: Double? = null,
    val change24h: Double? = null,
    val history: List<Double> = emptyList(),
    val alerts: List<PriceAlert> = emptyList()
)

@HiltViewModel(assistedFactory = CoinDetailViewModel.Factory::class)
class CoinDetailViewModel @AssistedInject constructor(
    @Assisted private val symbol: String,
    private val watchlist: WatchlistRepository,
    private val alerts: AlertRepository,
    private val clock: Clock,
    market: MarketRepository,
    quotes: QuoteRepository
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(symbol: String): CoinDetailViewModel
    }

    val uiState: StateFlow<CoinDetailUiState> = combine(
        watchlist.tokens,
        market.state.onStart { emit(MarketState()) },
        quotes.quotes,
        alerts.alerts
    ) { tokens, state, saved, allAlerts ->
        val tick = state.ticks[symbol]
        CoinDetailUiState(
            token = tokens.firstOrNull { it.symbol == symbol },
            tick = tick,
            price = tick?.price ?: saved[symbol]?.price,
            change24h = tick?.change24h ?: saved[symbol]?.change24h,
            history = state.history[symbol].orEmpty(),
            alerts = allAlerts.filter { it.symbol == symbol }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CoinDetailUiState())

    fun togglePin() = viewModelScope.launch { watchlist.togglePin(symbol) }

    fun remove() = viewModelScope.launch { watchlist.remove(symbol) }

    /** Price alert in the right direction for [target], compared with the current price. */
    fun addPriceAlert(target: Double, repeat: Repeat) {
        val current = uiState.value.price ?: return
        addAlert(AlertEngine.kindFor(target, current), target, PriceAlert.DEFAULT_WINDOW_MINUTES, repeat)
    }

    /** Preset like +5% / −10% from the current price. */
    fun addPercentAlert(percent: Int) {
        val current = uiState.value.price ?: return
        val target = current * (1 + percent / PERCENT)
        addAlert(if (percent > 0) AlertKind.ABOVE else AlertKind.BELOW, target, PriceAlert.DEFAULT_WINDOW_MINUTES, Repeat.ONCE)
    }

    fun addMoveAlert(percent: Double, windowMinutes: Int, repeat: Repeat) = addAlert(AlertKind.MOVE, percent, windowMinutes, repeat)

    fun setAlertEnabled(id: String, enabled: Boolean) = viewModelScope.launch { alerts.setEnabled(id, enabled) }

    fun deleteAlert(id: String) = viewModelScope.launch { alerts.delete(id) }

    private fun addAlert(kind: AlertKind, target: Double, windowMinutes: Int, repeat: Repeat) {
        viewModelScope.launch {
            alerts.add(
                PriceAlert(
                    id = UUID.randomUUID().toString(),
                    symbol = symbol,
                    kind = kind,
                    target = target,
                    windowMinutes = windowMinutes,
                    repeat = repeat,
                    createdAt = clock.now()
                )
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val PERCENT = 100.0
    }
}

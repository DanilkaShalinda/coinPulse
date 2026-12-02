package app.coinpulse.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.coinpulse.data.model.Token
import app.coinpulse.data.model.Venue
import app.coinpulse.data.repository.AddTokenResult
import app.coinpulse.data.repository.MarketRepository
import app.coinpulse.data.repository.MarketState
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.WatchlistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TokenRowState(
    val token: Token,
    val price: Double?,
    val change24h: Double?,
    val history: List<Double>,
    val live: Boolean
)

data class SuggestionState(
    val symbol: String,
    val name: String?,
    val logoUrl: String?,
    val volume: Double,
    val futures: Boolean
)

data class WatchlistUiState(
    val loading: Boolean = true,
    val rows: List<TokenRowState> = emptyList(),
    val connected: Boolean = false,
    val lastUpdate: Long? = null,
    val unreachable: Boolean = false,
    val refreshing: Boolean = false
) {
    val pinnedCount: Int get() = rows.count { it.token.pinned }
}

data class SearchUiState(
    val query: String = "",
    val adding: Boolean = false,
    val catalogLoaded: Boolean = false,
    val suggestions: List<SuggestionState> = emptyList()
)

/** One-off messages for the user. Shown once, then cleared with [WatchlistViewModel.messageShown]. */
sealed interface WatchlistMessage {
    data class AlreadyAdded(val symbol: String) : WatchlistMessage

    data class NotListed(val symbol: String) : WatchlistMessage

    data object Unreachable : WatchlistMessage

    data object Invalid : WatchlistMessage
}

@HiltViewModel
class WatchlistViewModel @Inject constructor(
    private val watchlist: WatchlistRepository,
    private val market: MarketRepository,
    quotes: QuoteRepository
) : ViewModel() {

    val uiState: StateFlow<WatchlistUiState> = combine(
        watchlist.tokens,
        market.state.onStart { emit(MarketState()) },
        quotes.quotes
    ) { tokens, state, saved ->
        WatchlistUiState(
            loading = false,
            rows = tokens.map { t ->
                val tick = state.ticks[t.symbol]
                TokenRowState(
                    token = t,
                    price = tick?.price ?: saved[t.symbol]?.price,
                    change24h = tick?.change24h ?: saved[t.symbol]?.change24h,
                    history = state.history[t.symbol].orEmpty(),
                    live = tick?.live == true
                )
            },
            connected = state.connected,
            lastUpdate = state.lastUpdate,
            unreachable = state.unreachable,
            refreshing = state.refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), WatchlistUiState())

    private val query = MutableStateFlow("")
    private val adding = MutableStateFlow(false)

    val searchState: StateFlow<SearchUiState> = combine(
        query,
        adding,
        market.catalog,
        market.assets,
        watchlist.tokens
    ) { q, isAdding, catalog, assets, tokens ->
        val owned = tokens.map { it.symbol }.toSet()
        SearchUiState(
            query = q,
            adding = isAdding,
            catalogLoaded = catalog.isNotEmpty(),
            suggestions = SearchRanking.rank(q, catalog, assets, owned).map { s ->
                SuggestionState(s, assets[s]?.name, assets[s]?.logoUrl, catalog[s]?.volume ?: 0.0, catalog[s]?.venue == Venue.FUTURES)
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SearchUiState())

    private val _message = MutableStateFlow<WatchlistMessage?>(null)
    val message: StateFlow<WatchlistMessage?> = _message.asStateFlow()

    fun onQueryChange(value: String) = query.update { value }

    /** Enter key: the exact symbol if it's listed, otherwise the best suggestion (e.g. "solana" adds SOL). */
    fun submitQuery() {
        val q = query.value.trim().uppercase()
        if (q.isEmpty()) return
        val best = searchState.value.suggestions.firstOrNull()?.symbol
        add(if (market.catalog.value[q] == null && best != null) best else q)
    }

    fun add(symbol: String) {
        if (adding.value) return
        adding.value = true
        viewModelScope.launch {
            val result = watchlist.add(symbol, market.assets.value[symbol.uppercase()])
            adding.value = false
            _message.value = when (result) {
                is AddTokenResult.Added -> {
                    query.value = ""
                    null
                }

                is AddTokenResult.AlreadyAdded -> WatchlistMessage.AlreadyAdded(result.symbol)

                is AddTokenResult.NotListed -> WatchlistMessage.NotListed(result.symbol)

                AddTokenResult.Unreachable -> WatchlistMessage.Unreachable

                AddTokenResult.Invalid -> WatchlistMessage.Invalid
            }
        }
    }

    fun messageShown() {
        _message.value = null
    }

    fun togglePin(symbol: String) = launch { watchlist.togglePin(symbol) }

    fun move(symbol: String, by: Int) = launch { watchlist.move(symbol, by) }

    fun remove(symbol: String) = launch { watchlist.remove(symbol) }

    fun refresh() = market.refresh()

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

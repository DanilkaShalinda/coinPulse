package app.coinpulse.fakes

import app.coinpulse.data.model.AppSettings
import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.Candle
import app.coinpulse.data.model.CatalogEntry
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Token
import app.coinpulse.data.model.Venue
import app.coinpulse.data.remote.MarketDataSource
import app.coinpulse.data.repository.AddTokenResult
import app.coinpulse.data.repository.AlertRepository
import app.coinpulse.data.repository.MarketRepository
import app.coinpulse.data.repository.MarketState
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.data.repository.WatchlistRepository
import app.coinpulse.domain.AlertNotifier
import app.coinpulse.domain.FiredAlert
import app.coinpulse.domain.PriceAlert
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

fun tick(price: Double, open: Double = price, now: Long = 0L, live: Boolean = false) =
    Tick(price, open, price, price, 1_000_000.0, now, live)

class FakeWatchlistRepository(initial: List<Token> = emptyList()) : WatchlistRepository {
    val state = MutableStateFlow(initial)
    var nextAddResult: AddTokenResult? = null
    override val tokens: Flow<List<Token>> = state

    override suspend fun add(rawSymbol: String, asset: AssetInfo?): AddTokenResult {
        val result = nextAddResult ?: AddTokenResult.Added(Token(rawSymbol, asset?.name ?: rawSymbol), tick(1.0))
        if (result is AddTokenResult.Added) state.update { it + result.token }
        return result
    }

    override suspend fun remove(symbol: String) = state.update { list -> list.filterNot { it.symbol == symbol } }

    override suspend fun togglePin(symbol: String) =
        state.update { list -> list.map { if (it.symbol == symbol) it.copy(pinned = !it.pinned) else it } }

    override suspend fun move(symbol: String, by: Int) = Unit

    override suspend fun applyMetadata(assets: Map<String, AssetInfo>) = Unit
}

class FakeAlertRepository(initial: List<PriceAlert> = emptyList()) : AlertRepository {
    val state = MutableStateFlow(initial)
    override val alerts: Flow<List<PriceAlert>> = state

    override suspend fun add(alert: PriceAlert) = state.update { it + alert }

    override suspend fun setEnabled(id: String, enabled: Boolean) =
        state.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled, armed = true) else it } }

    override suspend fun delete(id: String) = state.update { list -> list.filterNot { it.id == id } }

    override suspend fun applyEvaluations(updated: List<PriceAlert>) {
        val byId = updated.associateBy { it.id }
        state.update { list -> list.map { a -> byId[a.id]?.takeIf { a.enabled } ?: a } }
    }
}

class FakeQuoteRepository : QuoteRepository {
    val state = MutableStateFlow<Map<String, Quote>>(emptyMap())
    override val quotes: Flow<Map<String, Quote>> = state

    override suspend fun save(quotes: Collection<Quote>) = state.update { it + quotes.associateBy { q -> q.symbol } }
}

class FakeSettingsRepository(initial: AppSettings = AppSettings(), var last: Long = 0L) : SettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings: Flow<AppSettings> = state

    override suspend fun setTickerNotification(enabled: Boolean) = state.update { it.copy(tickerNotification = enabled) }

    override suspend fun setStatusBarPrice(enabled: Boolean) = state.update { it.copy(statusBarPrice = enabled) }

    override suspend fun setLiveAlerts(enabled: Boolean) = state.update { it.copy(liveAlerts = enabled) }

    override suspend fun lastCheck(): Long = last

    override suspend fun setLastCheck(time: Long) {
        last = time
    }
}

class FakeMarketDataSource : MarketDataSource {
    var tickers: Map<String, Tick> = emptyMap()
    var candles: Map<String, List<Candle>> = emptyMap()
    var unreachable = false

    override suspend fun ticker(symbol: String, venue: Venue): Tick? = tickers[symbol]

    override suspend fun tickers(symbols: List<String>, venue: Venue): Map<String, Tick> {
        if (unreachable) throw IOException("offline")
        return tickers.filterKeys { it in symbols }
    }

    override suspend fun catalog(): Map<String, CatalogEntry> = emptyMap()

    override suspend fun assets(): Map<String, AssetInfo> = emptyMap()

    override suspend fun candles(symbol: String, venue: Venue, startTime: Long?, limit: Int): List<Candle> {
        if (unreachable) throw IOException("offline")
        return candles[symbol].orEmpty().filter { startTime == null || it.openTime >= startTime }
    }
}

class FakeMarketRepository : MarketRepository {
    val stateFlow = MutableStateFlow(MarketState())
    override val state: Flow<MarketState> = stateFlow
    override val catalog: StateFlow<Map<String, CatalogEntry>> = MutableStateFlow(emptyMap())
    override val assets: StateFlow<Map<String, AssetInfo>> = MutableStateFlow(emptyMap())
    var refreshed = 0

    override fun refresh() {
        refreshed++
    }
}

class FakeNotifier : AlertNotifier {
    val fired = mutableListOf<FiredAlert>()
    var tickerShown: Boolean? = null

    override fun notifyFired(fired: FiredAlert, change24h: Double?) {
        this.fired += fired
    }

    override suspend fun showTicker(live: Boolean) {
        tickerShown = live
    }

    override fun hideTicker() {
        tickerShown = null
    }
}

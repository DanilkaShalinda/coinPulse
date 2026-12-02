package app.coinpulse.data.repository

import app.coinpulse.core.ApplicationScope
import app.coinpulse.core.Clock
import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.CatalogEntry
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Venue
import app.coinpulse.data.remote.MarketDataSource
import app.coinpulse.data.remote.MarketStream
import app.coinpulse.data.remote.StreamEvent
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Live market data for the watchlist while the app is on screen. */
data class MarketState(
    val ticks: Map<String, Tick> = emptyMap(),
    /** Recent prices per symbol for sparklines, oldest first. */
    val history: Map<String, List<Double>> = emptyMap(),
    /** Every market we're subscribed to is streaming. */
    val connected: Boolean = false,
    val lastUpdate: Long? = null,
    val unreachable: Boolean = false,
    val refreshing: Boolean = false
)

interface MarketRepository {
    /** Hot while collected: WebSocket stream + REST fallback every 60 s. Stops 5 s after the last collector. */
    val state: Flow<MarketState>

    /** Tokens tradable against USDT, for search. Empty until loaded. */
    val catalog: StateFlow<Map<String, CatalogEntry>>

    /** Names and logos for search results. Empty until loaded. */
    val assets: StateFlow<Map<String, AssetInfo>>

    fun refresh()
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class LiveMarketRepository @Inject constructor(
    watchlist: WatchlistRepository,
    private val quotes: QuoteRepository,
    private val source: MarketDataSource,
    private val stream: MarketStream,
    private val clock: Clock,
    @param:ApplicationScope private val scope: CoroutineScope
) : MarketRepository {

    // Kept across sessions so sparklines survive a reconnect or a pin toggle.
    private val ticks = ConcurrentHashMap<String, Tick>()
    private val history = ConcurrentHashMap<String, List<Double>>()
    private val lastSample = ConcurrentHashMap<String, Long>()
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val refreshing = MutableStateFlow(false)

    override val state: Flow<MarketState> = watchlist.tokens
        .map { tokens -> tokens.map { it.symbol to it.venue } }
        .distinctUntilChanged()
        .flatMapLatest { markets -> session(markets) }
        .shareIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), replay = 1)

    override val catalog: StateFlow<Map<String, CatalogEntry>> = flow {
        while (true) {
            val catalog = source.catalog()
            if (catalog.isNotEmpty()) {
                emit(catalog)
                break
            }
            delay(RETRY_MS)
        }
    }.stateIn(scope, SharingStarted.Lazily, emptyMap())

    override val assets: StateFlow<Map<String, AssetInfo>> = flow { emit(source.assets()) }
        .onEach { if (it.isNotEmpty()) watchlist.applyMetadata(it) }
        .stateIn(scope, SharingStarted.Lazily, emptyMap())

    override fun refresh() {
        refreshing.value = true
        refreshRequests.tryEmit(Unit)
    }

    /** One connection session for a fixed set of (symbol, venue) markets. */
    private fun session(markets: List<Pair<String, Venue>>): Flow<MarketState> = channelFlow {
        val symbols = markets.map { it.first }.toSet()
        ticks.keys.retainAll(symbols)
        history.keys.retainAll(symbols)
        val byVenue = markets.groupBy({ it.second }, { it.first })
        val status = ConcurrentHashMap<Venue, Boolean>()
        val lastUpdate = AtomicLong(0)
        val unreachable = AtomicBoolean(false)
        val dirty = AtomicBoolean(true)

        fun snapshot() = MarketState(
            ticks = HashMap(ticks),
            history = HashMap(history),
            connected = byVenue.isNotEmpty() && byVenue.keys.all { status[it] == true },
            lastUpdate = lastUpdate.get().takeIf { it > 0 },
            unreachable = unreachable.get(),
            refreshing = refreshing.value
        )

        // Seed sparklines with the last hour of closes so they aren't empty on open.
        for ((symbol, venue) in markets) {
            if (history.containsKey(symbol)) continue
            launch {
                val closes = safely { source.candles(symbol, venue).map { it.close } } ?: return@launch
                history.compute(symbol) { _, existing -> (closes + existing.orEmpty()).takeLast(MAX_HISTORY) }
                dirty.set(true)
            }
        }

        for ((venue, list) in byVenue) {
            launch {
                stream.events(venue, list).collect { event ->
                    when (event) {
                        is StreamEvent.Status -> status[venue] = event.connected

                        is StreamEvent.Update -> {
                            ticks[event.symbol] = event.tick
                            sample(event.symbol, event.tick.price)
                            lastUpdate.set(clock.now())
                        }
                    }
                    dirty.set(true)
                }
            }
        }

        launch {
            merge(
                flow {
                    while (true) {
                        emit(Unit)
                        delay(POLL_MS)
                    }
                },
                refreshRequests
            ).collect {
                val reachable = poll(byVenue, status)
                if (reachable) lastUpdate.set(clock.now())
                unreachable.set(!reachable && ticks.isEmpty() && markets.isNotEmpty())
                refreshing.value = false
                dirty.set(true)
            }
        }

        // Emit at most once per second so the UI isn't redrawn for every message.
        var sinceSave = 0L
        while (isActive) {
            if (dirty.getAndSet(false)) send(snapshot())
            delay(EMIT_MS)
            sinceSave += EMIT_MS
            if (sinceSave >= SAVE_MS) {
                sinceSave = 0
                saveQuotes()
            }
        }
    }

    /** REST snapshot for every market. Returns whether Binance was reachable. */
    private suspend fun poll(byVenue: Map<Venue, List<String>>, status: Map<Venue, Boolean>): Boolean {
        var reachable = false
        val now = clock.now()
        for ((venue, list) in byVenue) {
            val result = safely { source.tickers(list, venue) } ?: continue
            reachable = true
            for ((symbol, tick) in result) {
                val current = ticks[symbol]
                if (current != null && current.live && now - current.receivedAt < FRESH_STREAM_MS) continue
                ticks[symbol] = tick
                if (status[venue] != true) sample(symbol, tick.price)
            }
        }
        if (reachable) saveQuotes()
        return reachable
    }

    private fun sample(symbol: String, price: Double) {
        val now = clock.now()
        if (now - (lastSample[symbol] ?: 0L) < HISTORY_STEP_MS) return
        lastSample[symbol] = now
        history.compute(symbol) { _, existing -> (existing.orEmpty() + price).takeLast(MAX_HISTORY) }
    }

    private suspend fun saveQuotes() {
        quotes.save(ticks.map { (symbol, t) -> Quote(symbol, t.price, t.change24h, t.receivedAt) })
    }

    private suspend fun <T> safely(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("SwallowedException") e: IOException) {
        null
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val POLL_MS = 60_000L
        const val RETRY_MS = 30_000L
        const val EMIT_MS = 1_000L
        const val SAVE_MS = 30_000L
        const val FRESH_STREAM_MS = 10_000L
        const val HISTORY_STEP_MS = 5_000L
        const val MAX_HISTORY = 180 // ~15 min at one sample per 5 s
    }
}

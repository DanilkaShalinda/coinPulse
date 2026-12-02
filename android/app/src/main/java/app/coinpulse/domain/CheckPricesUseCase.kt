package app.coinpulse.domain

import app.coinpulse.core.Clock
import app.coinpulse.data.model.Candle
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Venue
import app.coinpulse.data.remote.MarketDataSource
import app.coinpulse.data.repository.AlertRepository
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.data.repository.WatchlistRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One background check: fetch prices, save them for widgets and the notification, and evaluate
 * every enabled alert. Run about every 15 minutes by the worker, or every ~20 s in Live alerts mode.
 */
@Singleton
class CheckPricesUseCase @Inject constructor(
    private val watchlist: WatchlistRepository,
    private val alerts: AlertRepository,
    private val quotes: QuoteRepository,
    private val settings: SettingsRepository,
    private val market: MarketDataSource,
    private val notifier: AlertNotifier,
    private val widgets: WidgetUpdater,
    private val clock: Clock
) {
    private val mutex = Mutex()

    /** @return false if Binance couldn't be reached, so the caller can retry. */
    suspend operator fun invoke(live: Boolean): Boolean = mutex.withLock {
        val now = clock.now()
        val tokens = watchlist.tokens.first()

        val prices = fetchPrices(tokens.groupBy({ it.venue }, { it.symbol }), now)
        quotes.save(prices.values)

        val lastCheck = settings.lastCheck().takeIf { it > 0 } ?: (now - DEFAULT_LOOKBACK_MS)
        val venues = tokens.associate { it.symbol to it.venue }
        val enabled = alerts.alerts.first().filter { it.enabled }
        val results = enabled.groupBy { it.symbol }.flatMap { (symbol, list) ->
            val venue = venues[symbol] ?: return@flatMap emptyList()
            evaluateSymbol(symbol, venue, list, prices[symbol]?.price, lastCheck, now)
        }

        val changed = results.filter { (before, after) -> before != after.first }.map { it.second.first }
        if (changed.isNotEmpty()) alerts.applyEvaluations(changed)
        results.mapNotNull { it.second.second }.forEach { fired ->
            notifier.notifyFired(fired, prices[fired.alert.symbol]?.change24h)
        }

        if (live || settings.settings.first().tickerNotification) notifier.showTicker(live)
        widgets.updateAll()

        val reachable = prices.isNotEmpty() || tokens.isEmpty()
        if (reachable) settings.setLastCheck(now)
        reachable
    }

    private suspend fun fetchPrices(byVenue: Map<Venue, List<String>>, now: Long): Map<String, Quote> {
        val out = HashMap<String, Quote>()
        for ((venue, symbols) in byVenue) {
            try {
                market.tickers(symbols, venue).forEach { (s, t) -> out[s] = Quote(s, t.price, t.change24h, now) }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
                // Unreachable market: try the other one; prices stay as last saved.
            }
        }
        return out
    }

    /** Returns (alert before, (alert after, fired?)) for each alert of one symbol. */
    private suspend fun evaluateSymbol(
        symbol: String,
        venue: Venue,
        list: List<PriceAlert>,
        currentPrice: Double?,
        lastCheck: Long,
        now: Long
    ): List<Pair<PriceAlert, Pair<PriceAlert, FiredAlert?>>> {
        val longestWindow = list.filter { it.kind == AlertKind.MOVE }.maxOfOrNull { it.windowMinutes } ?: 0
        val since = maxOf(now - MAX_LOOKBACK_MS, minOf(lastCheck, now - longestWindow * MINUTE_MS)) - MINUTE_MS
        val candles: List<Candle> = try {
            market.candles(symbol, venue, since, ((now - since) / MINUTE_MS + 2).toInt())
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: Exception) {
            return emptyList()
        }
        val price = currentPrice ?: candles.lastOrNull()?.close ?: return emptyList()
        return list.map { alert -> alert to AlertEngine.evaluate(alert, observe(alert, candles, price, lastCheck, now), now) }
    }

    private fun observe(alert: PriceAlert, candles: List<Candle>, price: Double, lastCheck: Long, now: Long): Observation {
        val from = maxOf(lastCheck, alert.createdAt)
        val recent = candles.filter { it.openTime + MINUTE_MS > from }
        val windowOpen = if (alert.kind == AlertKind.MOVE) {
            val windowStart = now - alert.windowMinutes * MINUTE_MS
            candles.firstOrNull { it.openTime >= windowStart - MINUTE_MS }
                ?.takeIf { it.openTime <= windowStart + 2 * MINUTE_MS }
                ?.open
        } else {
            null
        }
        return Observation(
            price = price,
            high = maxOf(price, recent.maxOfOrNull { it.high } ?: price),
            low = minOf(price, recent.minOfOrNull { it.low } ?: price),
            windowOpen = windowOpen
        )
    }

    companion object {
        const val MINUTE_MS = 60_000L
        const val DEFAULT_LOOKBACK_MS = 15 * MINUTE_MS

        /** Never look back further than this, e.g. after the phone was off for a day. */
        const val MAX_LOOKBACK_MS = 4 * 60 * MINUTE_MS
    }
}

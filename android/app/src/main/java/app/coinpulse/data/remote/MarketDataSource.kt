package app.coinpulse.data.remote

import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.Candle
import app.coinpulse.data.model.CatalogEntry
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Venue
import java.io.IOException
import kotlinx.coroutines.flow.Flow

/** Market data over HTTP. Implemented by [BinanceDataSource]. */
interface MarketDataSource {
    /** 24h ticker for one token, or null when that market has no SYMBOL/USDT pair. */
    suspend fun ticker(symbol: String, venue: Venue): Tick?

    /** Finds a token on spot first, then on perpetual futures. */
    suspend fun find(symbol: String): Pair<Tick, Venue>? {
        ticker(symbol, Venue.SPOT)?.let { return it to Venue.SPOT }
        ticker(symbol, Venue.FUTURES)?.let { return it to Venue.FUTURES }
        return null
    }

    /** 24h tickers for many tokens on one market. Missing symbols are absent from the result. */
    suspend fun tickers(symbols: List<String>, venue: Venue): Map<String, Tick>

    /** Every token tradable against USDT. */
    suspend fun catalog(): Map<String, CatalogEntry>

    /** Names and logos (best effort, may be empty). */
    suspend fun assets(): Map<String, AssetInfo>

    /** 1-minute candles, oldest first. */
    suspend fun candles(symbol: String, venue: Venue, startTime: Long? = null, limit: Int = DEFAULT_CANDLES): List<Candle>

    companion object {
        const val DEFAULT_CANDLES = 60
    }
}

/** Live market updates over WebSocket. Implemented by [BinanceStream]. */
interface MarketStream {
    /** Cold flow: connects when collected, reconnects with backoff, disconnects when cancelled. */
    fun events(venue: Venue, symbols: List<String>): Flow<StreamEvent>
}

sealed interface StreamEvent {
    data class Status(val connected: Boolean) : StreamEvent

    data class Update(val symbol: String, val tick: Tick) : StreamEvent
}

class MarketHttpException(val code: Int, val body: String) : IOException("Market API returned HTTP $code") {
    /** Binance error -1121: the symbol doesn't exist on this market. */
    val invalidSymbol: Boolean get() = code == HTTP_BAD_REQUEST && body.contains("-1121")

    private companion object {
        const val HTTP_BAD_REQUEST = 400
    }
}

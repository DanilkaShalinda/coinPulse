package app.coinpulse.data.model

/** Which Binance market a token is priced from. Futures = USDⓈ-M perpetuals, for tokens not on spot. */
enum class Venue { SPOT, FUTURES }

/** A token on the watchlist, keyed by symbol (e.g. "BTC"). */
data class Token(
    val symbol: String,
    val name: String,
    val venue: Venue = Venue.SPOT,
    val pinned: Boolean = false,
    val cmcId: Int? = null,
    val logoUrl: String? = null
) {
    /** CoinMarketCap's static logo when we know the id, otherwise Binance's. */
    val logo: String?
        get() = cmcId?.let { "https://s2.coinmarketcap.com/static/img/coins/64x64/$it.png" } ?: logoUrl
}

/** Binance market data for a SYMBOL/USDT pair, from the live stream or a REST snapshot. */
data class Tick(
    val price: Double,
    val open24h: Double,
    val high24h: Double,
    val low24h: Double,
    val quoteVolume: Double?,
    val receivedAt: Long,
    val live: Boolean
) {
    val change24h: Double get() = if (open24h > 0) (price - open24h) / open24h * 100 else 0.0
}

/** One 1-minute candle. */
data class Candle(val openTime: Long, val open: Double, val high: Double, val low: Double, val close: Double)

/** A tradable token from Binance's market list, with its 24h quote volume for ranking search results. */
data class CatalogEntry(val volume: Double, val venue: Venue)

data class AssetInfo(val name: String?, val logoUrl: String?)

/** Last known price, saved for widgets and the lock screen notification. */
data class Quote(val symbol: String, val price: Double, val change24h: Double, val updatedAt: Long)

data class AppSettings(
    /** Permanent notification with pinned prices (lock screen and notification shade). */
    val tickerNotification: Boolean = false,
    /** Draw the first pinned price as the status bar icon. */
    val statusBarPrice: Boolean = true,
    /** Check every ~20 s in a foreground service instead of every 15 min. */
    val liveAlerts: Boolean = false
)

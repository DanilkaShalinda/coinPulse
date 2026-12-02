package app.coinpulse.data.remote

import app.coinpulse.core.Clock
import app.coinpulse.core.IoDispatcher
import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.Candle
import app.coinpulse.data.model.CatalogEntry
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Venue
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Binance endpoints the app uses. Overridable in tests (MockWebServer). */
data class BinanceEndpoints(
    val spotRest: String = "https://api.binance.com/api/v3",
    val futuresRest: String = "https://fapi.binance.com/fapi/v1",
    val spotStream: String = "wss://stream.binance.com:9443/stream",
    val futuresStream: String = "wss://fstream.binance.com/market/stream",
    val assetList: String = "https://www.binance.com/bapi/asset/v2/public/asset/asset/get-all-asset",
    val alphaList: String = "https://www.binance.com/bapi/defi/v1/public/wallet-direct/buw/wallet/cex/alpha/all/token/list"
) {
    fun rest(venue: Venue) = if (venue == Venue.SPOT) spotRest else futuresRest

    fun stream(venue: Venue) = if (venue == Venue.SPOT) spotStream else futuresStream
}

/**
 * Free public Binance REST API, no key (the same endpoints as the macOS app).
 * Spot: https://developers.binance.com/docs/binance-spot-api-docs/rest-api
 * Futures: https://developers.binance.com/docs/derivatives/usds-margined-futures
 */
@Singleton
class BinanceDataSource @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val endpoints: BinanceEndpoints,
    private val clock: Clock,
    @param:IoDispatcher private val io: CoroutineDispatcher
) : MarketDataSource {

    private suspend fun get(url: HttpUrl): String = withContext(io) {
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        client.newCall(request).execute().use { response ->
            val body = response.body.string()
            if (!response.isSuccessful) throw MarketHttpException(response.code, body)
            body
        }
    }

    private fun url(venue: Venue, path: String) = "${endpoints.rest(venue)}/$path".toHttpUrl().newBuilder()

    override suspend fun ticker(symbol: String, venue: Venue): Tick? = try {
        val body = get(url(venue, "ticker/24hr").addQueryParameter("symbol", "${symbol}USDT").build())
        BinanceParser.ticker(json.parseToJsonElement(body).jsonObject, clock.now())?.second
    } catch (e: MarketHttpException) {
        if (e.invalidSymbol) null else throw e
    }

    override suspend fun tickers(symbols: List<String>, venue: Venue): Map<String, Tick> {
        if (symbols.isEmpty()) return emptyMap()
        val now = clock.now()
        if (venue == Venue.FUTURES) {
            // The futures API has no multi-symbol filter; the full list is one request.
            val wanted = symbols.toSet()
            return json.parseToJsonElement(get(url(venue, "ticker/24hr").build())).jsonArray
                .mapNotNull { BinanceParser.ticker(it.jsonObject, now) }
                .filter { it.first in wanted }
                .toMap()
        }
        val list = symbols.joinToString(",", "[", "]") { "\"${it}USDT\"" }
        return try {
            json.parseToJsonElement(get(url(venue, "ticker/24hr").addQueryParameter("symbols", list).build())).jsonArray
                .mapNotNull { BinanceParser.ticker(it.jsonObject, now) }
                .toMap()
        } catch (e: MarketHttpException) {
            if (!e.invalidSymbol) throw e
            // One unknown symbol fails the whole batch, so fall back to one request each.
            symbols.mapNotNull { s -> ticker(s, venue)?.let { s to it } }.toMap()
        }
    }

    override suspend fun catalog(): Map<String, CatalogEntry> = coroutineScope {
        val spot = async { volumes(url(Venue.SPOT, "ticker/24hr").addQueryParameter("type", "MINI").build()) }
        val futures = async { volumes(url(Venue.FUTURES, "ticker/24hr").build()) }
        val out = HashMap<String, CatalogEntry>()
        futures.await().forEach { (s, v) -> out[s] = CatalogEntry(v, Venue.FUTURES) }
        spot.await().forEach { (s, v) -> out[s] = CatalogEntry(v, Venue.SPOT) } // spot wins
        out
    }

    private suspend fun volumes(url: HttpUrl): Map<String, Double> = bestEffort(emptyMap()) {
        BinanceParser.volumes(json.parseToJsonElement(get(url)).jsonArray)
    }

    /** Merges two undocumented Binance website lists. Best effort: the app works without them. */
    override suspend fun assets(): Map<String, AssetInfo> = coroutineScope {
        val alpha = async { dataArray(endpoints.alphaList) }
        val main = async { dataArray(endpoints.assetList) }
        BinanceParser.assets(alpha = alpha.await(), main = main.await())
    }

    private suspend fun dataArray(url: String): JsonArray? = bestEffort(null) {
        json.parseToJsonElement(get(url.toHttpUrl())).jsonObject["data"]?.jsonArray
    }

    override suspend fun candles(symbol: String, venue: Venue, startTime: Long?, limit: Int): List<Candle> {
        val builder = url(venue, "klines")
            .addQueryParameter("symbol", "${symbol}USDT")
            .addQueryParameter("interval", "1m")
            .addQueryParameter("limit", limit.coerceIn(1, MAX_CANDLES).toString())
        startTime?.let { builder.addQueryParameter("startTime", it.toString()) }
        return BinanceParser.candles(json.parseToJsonElement(get(builder.build())).jsonArray)
    }

    private suspend fun <T> bestEffort(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("SwallowedException") e: IOException) {
        fallback
    } catch (@Suppress("SwallowedException") e: SerializationException) {
        fallback
    } catch (@Suppress("SwallowedException") e: IllegalArgumentException) {
        fallback
    }

    private companion object {
        const val MAX_CANDLES = 1000
    }
}

/** Pure JSON → model parsing, kept separate so it can be unit tested. */
internal object BinanceParser {
    private const val QUOTE = "USDT"

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.content

    private fun JsonObject.num(key: String): Double? = str(key)?.toDoubleOrNull()

    fun ticker(o: JsonObject, now: Long): Pair<String, Tick>? {
        val symbol = o.str("symbol")?.takeIf { it.endsWith(QUOTE) } ?: return null
        val tick = Tick(
            price = o.num("lastPrice") ?: return null,
            open24h = o.num("openPrice") ?: return null,
            high24h = o.num("highPrice") ?: return null,
            low24h = o.num("lowPrice") ?: return null,
            quoteVolume = o.num("quoteVolume"),
            receivedAt = now,
            live = false
        )
        return symbol.removeSuffix(QUOTE) to tick
    }

    fun volumes(rows: JsonArray): Map<String, Double> = rows.mapNotNull {
        val o = it.jsonObject
        val symbol = o.str("symbol")?.takeIf { s -> s.endsWith(QUOTE) } ?: return@mapNotNull null
        val volume = o.num("quoteVolume")?.takeIf { v -> v > 0 } ?: return@mapNotNull null
        symbol.removeSuffix(QUOTE) to volume
    }.toMap()

    fun assets(alpha: JsonArray?, main: JsonArray?): Map<String, AssetInfo> {
        val out = HashMap<String, AssetInfo>()
        alpha?.forEach {
            val o = it.jsonObject
            val symbol = o.str("symbol")?.uppercase() ?: return@forEach
            out[symbol] = AssetInfo(o.str("name"), o.str("iconUrl"))
        }
        main?.forEach {
            val o = it.jsonObject
            val symbol = o.str("assetCode")?.uppercase() ?: return@forEach
            val old = out[symbol]
            out[symbol] = AssetInfo(o.str("assetName") ?: old?.name, o.str("logoUrl") ?: old?.logoUrl)
        }
        return out
    }

    @Suppress("MagicNumber") // Binance kline array positions
    fun candles(rows: JsonArray): List<Candle> = rows.mapNotNull { row ->
        val a = row.jsonArray
        Candle(
            openTime = a[0].jsonPrimitive.long,
            open = a[1].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null,
            high = a[2].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null,
            low = a[3].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null,
            close = a[4].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null
        )
    }

    /** Combined-stream miniTicker frame → (symbol, tick). */
    fun miniTicker(o: JsonObject, now: Long): Pair<String, Tick>? {
        val d = o["data"]?.jsonObject ?: return null
        val symbol = d.str("s")?.takeIf { it.endsWith(QUOTE) } ?: return null
        return symbol.removeSuffix(QUOTE) to Tick(
            price = d.num("c") ?: return null,
            open24h = d.num("o") ?: return null,
            high24h = d.num("h") ?: return null,
            low24h = d.num("l") ?: return null,
            quoteVolume = d.num("q"),
            receivedAt = now,
            live = true
        )
    }
}

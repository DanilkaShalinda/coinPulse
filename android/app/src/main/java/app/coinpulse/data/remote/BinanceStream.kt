package app.coinpulse.data.remote

import app.coinpulse.core.Clock
import app.coinpulse.data.model.Venue
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.isActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Binance public WebSocket, SYMBOL/USDT miniTicker (about one update per second). */
@Singleton
class BinanceStream @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val endpoints: BinanceEndpoints,
    private val clock: Clock
) : MarketStream {

    override fun events(venue: Venue, symbols: List<String>): Flow<StreamEvent> {
        val wanted = symbols.map { it.uppercase() }.distinct().sorted()
        if (wanted.isEmpty()) return emptyFlow()
        val url = endpoints.stream(venue) + "?streams=" + wanted.joinToString("/") { "${it.lowercase()}usdt@miniTicker" }

        return channelFlow {
            var attempt = 0
            while (isActive) {
                val closed = CompletableDeferred<Unit>()
                var received = false
                val listener = object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        received = true
                        parse(text)?.let { (symbol, tick) -> trySendBlocking(StreamEvent.Update(symbol, tick)) }
                        trySendBlocking(StreamEvent.Status(connected = true))
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        trySendBlocking(StreamEvent.Status(connected = false))
                        closed.complete(Unit)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        trySendBlocking(StreamEvent.Status(connected = false))
                        closed.complete(Unit)
                    }
                }
                val socket = client.newWebSocket(Request.Builder().url(url).build(), listener)
                try {
                    closed.await()
                } finally {
                    socket.cancel()
                }
                attempt = if (received) 1 else attempt + 1
                delay(backoffMs(attempt))
            }
        }
    }

    private fun parse(text: String) = try {
        BinanceParser.miniTicker(json.parseToJsonElement(text).jsonObject, clock.now())
    } catch (@Suppress("SwallowedException") e: SerializationException) {
        null
    } catch (@Suppress("SwallowedException") e: IllegalArgumentException) {
        null
    }

    internal companion object {
        private const val BASE_DELAY_MS = 1_000L
        private const val MAX_DELAY_MS = 30_000L
        private const val MAX_SHIFT = 5

        /** Exponential backoff: 2 s, 4 s, 8 s … capped at 30 s. */
        fun backoffMs(attempt: Int): Long = min(MAX_DELAY_MS, BASE_DELAY_MS shl min(attempt, MAX_SHIFT))
    }
}

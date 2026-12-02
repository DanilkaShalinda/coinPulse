package app.coinpulse.data

import app.coinpulse.data.model.Venue
import app.coinpulse.data.remote.BinanceDataSource
import app.coinpulse.data.remote.BinanceEndpoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BinanceDataSourceTest {
    private val server = MockWebServer()
    private lateinit var source: BinanceDataSource

    @Before
    fun setUp() {
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        source = BinanceDataSource(
            client = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true },
            endpoints = BinanceEndpoints(spotRest = "$base/spot", futuresRest = "$base/futures"),
            clock = { 42L },
            io = Dispatchers.Unconfined
        )
    }

    @After
    fun tearDown() = server.close()

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `parses a 24h ticker`() = runTest {
        respond(
            """{"symbol":"BTCUSDT","openPrice":"100","highPrice":"110","lowPrice":"90","lastPrice":"105","quoteVolume":"5000"}"""
        )
        val tick = source.ticker("BTC", Venue.SPOT)!!
        assertEquals(105.0, tick.price, 0.0)
        assertEquals(5.0, tick.change24h, 1e-9)
        assertEquals(42L, tick.receivedAt)
        val request = server.takeRequest()
        assertEquals("/spot/ticker/24hr?symbol=BTCUSDT", request.target)
    }

    @Test
    fun `unknown symbol returns null instead of failing`() = runTest {
        respond("""{"code":-1121,"msg":"Invalid symbol."}""", code = 400)
        assertNull(source.ticker("NOPE", Venue.SPOT))
    }

    @Test
    fun `batch falls back to one request each when a symbol is invalid`() = runTest {
        respond("""{"code":-1121,"msg":"Invalid symbol."}""", code = 400)
        respond("""{"symbol":"BTCUSDT","openPrice":"1","highPrice":"1","lowPrice":"1","lastPrice":"1","quoteVolume":"1"}""")
        respond("""{"code":-1121,"msg":"Invalid symbol."}""", code = 400)
        val result = source.tickers(listOf("BTC", "NOPE"), Venue.SPOT)
        assertEquals(setOf("BTC"), result.keys)
    }

    @Test
    fun `futures tickers are filtered from the full list`() = runTest {
        respond(
            """[{"symbol":"BTCUSDT","openPrice":"1","highPrice":"1","lowPrice":"1","lastPrice":"1","quoteVolume":"1"},
               {"symbol":"IRYSUSDT","openPrice":"2","highPrice":"2","lowPrice":"2","lastPrice":"2","quoteVolume":"2"},
               {"symbol":"ETHBTC","openPrice":"3","highPrice":"3","lowPrice":"3","lastPrice":"3","quoteVolume":"3"}]"""
        )
        assertEquals(setOf("IRYS"), source.tickers(listOf("IRYS"), Venue.FUTURES).keys)
    }

    @Test
    fun `parses candles oldest first`() = runTest {
        respond("""[[1000,"1","3","0.5","2",""],[61000,"2","4","1","3",""]]""")
        val candles = source.candles("BTC", Venue.SPOT, startTime = 1000, limit = 2)
        assertEquals(listOf(1000L, 61000L), candles.map { it.openTime })
        assertEquals(4.0, candles[1].high, 0.0)
        assertTrue(server.takeRequest().target.contains("startTime=1000"))
    }

    @Test
    fun `catalog prefers spot over futures for the same token`() = runTest {
        // Spot and futures requests run concurrently, so answer by path.
        server.dispatcher = object : mockwebserver3.Dispatcher() {
            override fun dispatch(request: mockwebserver3.RecordedRequest): MockResponse {
                val body = if (request.target.startsWith("/spot")) {
                    """[{"symbol":"BTCUSDT","quoteVolume":"10"}]"""
                } else {
                    """[{"symbol":"BTCUSDT","quoteVolume":"99"},{"symbol":"IRYSUSDT","quoteVolume":"5"}]"""
                }
                return MockResponse.Builder().body(body).build()
            }
        }
        val catalog = source.catalog()
        assertEquals(Venue.SPOT, catalog["BTC"]!!.venue)
        assertEquals(Venue.FUTURES, catalog["IRYS"]!!.venue)
    }
}

package app.coinpulse.domain

import app.coinpulse.data.model.AppSettings
import app.coinpulse.data.model.Candle
import app.coinpulse.data.model.Token
import app.coinpulse.fakes.FakeAlertRepository
import app.coinpulse.fakes.FakeMarketDataSource
import app.coinpulse.fakes.FakeNotifier
import app.coinpulse.fakes.FakeQuoteRepository
import app.coinpulse.fakes.FakeSettingsRepository
import app.coinpulse.fakes.FakeWatchlistRepository
import app.coinpulse.fakes.tick
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckPricesUseCaseTest {
    private val now = 10 * 60 * 60_000L
    private val minute = 60_000L
    private val watchlist = FakeWatchlistRepository(listOf(Token("BTC", "Bitcoin", pinned = true)))
    private val alerts = FakeAlertRepository()
    private val quotes = FakeQuoteRepository()
    private val settings = FakeSettingsRepository(last = now - 15 * minute)
    private val market = FakeMarketDataSource()
    private val notifier = FakeNotifier()
    private var widgetUpdates = 0

    private val useCase = CheckPricesUseCase(watchlist, alerts, quotes, settings, market, notifier, { widgetUpdates++ }, { now })

    private fun candlesAround(vararg highs: Double) = highs.mapIndexed { i, h ->
        Candle(openTime = now - (highs.size - i) * minute, open = 100.0, high = h, low = 95.0, close = 100.0)
    }

    private fun alert(kind: AlertKind, target: Double, window: Int = 60) =
        PriceAlert(id = "a", symbol = "BTC", kind = kind, target = target, windowMinutes = window, createdAt = 0)

    @Test
    fun `saves prices, updates widgets and records the check time`() = runTest {
        market.tickers = mapOf("BTC" to tick(100.0, open = 98.0, now = now))
        assertTrue(useCase(live = false))
        assertEquals(100.0, quotes.state.value["BTC"]!!.price, 0.0)
        assertEquals(1, widgetUpdates)
        assertEquals(now, settings.last)
    }

    @Test
    fun `fires an alert crossed by a spike between checks`() = runTest {
        market.tickers = mapOf("BTC" to tick(100.0, now = now))
        market.candles = mapOf("BTC" to candlesAround(101.0, 111.0, 102.0))
        alerts.add(alert(AlertKind.ABOVE, 110.0))

        useCase(live = false)

        assertEquals(1, notifier.fired.size)
        assertEquals(Signal.UP, notifier.fired.single().signal)
        assertFalse(alerts.alerts.first().single().enabled) // once
    }

    @Test
    fun `does not fire when the line was never touched`() = runTest {
        market.tickers = mapOf("BTC" to tick(100.0, now = now))
        market.candles = mapOf("BTC" to candlesAround(101.0, 105.0))
        alerts.add(alert(AlertKind.ABOVE, 110.0))

        useCase(live = false)

        assertTrue(notifier.fired.isEmpty())
        assertTrue(alerts.alerts.first().single().enabled)
    }

    @Test
    fun `big move uses the price at the start of the window`() = runTest {
        market.tickers = mapOf("BTC" to tick(107.0, now = now))
        market.candles = mapOf("BTC" to (0..60).map { i -> Candle(now - (60 - i) * minute, 100.0, 100.0, 100.0, 100.0) })
        alerts.add(alert(AlertKind.MOVE, 5.0, window = 60))

        useCase(live = false)

        assertEquals(Signal.BIG_UP, notifier.fired.single().signal)
    }

    @Test
    fun `reports failure and keeps the old check time when Binance is unreachable`() = runTest {
        market.unreachable = true
        val before = settings.last
        assertFalse(useCase(live = false))
        assertEquals(before, settings.last)
    }

    @Test
    fun `shows the ticker only when enabled or live`() = runTest {
        market.tickers = mapOf("BTC" to tick(100.0, now = now))
        useCase(live = false)
        assertNull(notifier.tickerShown)

        settings.state.value = AppSettings(tickerNotification = true)
        useCase(live = false)
        assertEquals(false, notifier.tickerShown)

        useCase(live = true)
        assertEquals(true, notifier.tickerShown)
    }
}

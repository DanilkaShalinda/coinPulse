package app.coinpulse.ui

import app.cash.turbine.test
import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.CatalogEntry
import app.coinpulse.data.model.Token
import app.coinpulse.data.model.Venue
import app.coinpulse.data.repository.AddTokenResult
import app.coinpulse.data.repository.MarketState
import app.coinpulse.fakes.FakeMarketRepository
import app.coinpulse.fakes.FakeQuoteRepository
import app.coinpulse.fakes.FakeWatchlistRepository
import app.coinpulse.fakes.MainDispatcherRule
import app.coinpulse.fakes.tick
import app.coinpulse.ui.watchlist.SearchRanking
import app.coinpulse.ui.watchlist.WatchlistMessage
import app.coinpulse.ui.watchlist.WatchlistViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class WatchlistViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val watchlist = FakeWatchlistRepository(listOf(Token("BTC", "Bitcoin", pinned = true), Token("ETH", "Ethereum")))
    private val market = FakeMarketRepository()
    private val quotes = FakeQuoteRepository()
    private lateinit var viewModel: WatchlistViewModel

    // Created after MainDispatcherRule has replaced Dispatchers.Main, so viewModelScope uses the test dispatcher.
    @Before
    fun setUp() {
        viewModel = WatchlistViewModel(watchlist, market, quotes)
    }

    @Test
    fun `rows combine tokens with live prices`() = runTest {
        viewModel.uiState.test {
            market.stateFlow.value = MarketState(ticks = mapOf("BTC" to tick(100.0, open = 80.0, live = true)), connected = true)
            val state = expectMostRecentItem()
            assertEquals(listOf("BTC", "ETH"), state.rows.map { it.token.symbol })
            assertEquals(100.0, state.rows[0].price!!, 0.0)
            assertEquals(25.0, state.rows[0].change24h!!, 1e-9)
            assertTrue(state.rows[0].live)
            assertNull(state.rows[1].price)
            assertEquals(1, state.pinnedCount)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `adding a token clears the query`() = runTest {
        viewModel.onQueryChange("sol")
        viewModel.add("SOL")
        assertEquals(3, watchlist.state.value.size)
        assertNull(viewModel.message.value)
    }

    @Test
    fun `failed add shows a message once`() = runTest {
        watchlist.nextAddResult = AddTokenResult.NotListed("XYZ")
        viewModel.add("XYZ")
        assertEquals(WatchlistMessage.NotListed("XYZ"), viewModel.message.value)
        viewModel.messageShown()
        assertNull(viewModel.message.value)
    }

    @Test
    fun `refresh asks the market repository`() {
        viewModel.refresh()
        assertEquals(1, market.refreshed)
    }
}

class SearchRankingTest {
    private val catalog = mapOf(
        "SOL" to CatalogEntry(500.0, Venue.SPOT),
        "SOLV" to CatalogEntry(900.0, Venue.SPOT),
        "PEPE" to CatalogEntry(100.0, Venue.SPOT),
        "PENG" to CatalogEntry(50.0, Venue.FUTURES)
    )
    private val assets = mapOf("SOL" to AssetInfo("Solana", null), "PEPE" to AssetInfo("Pepe", null))

    @Test
    fun `exact symbol first, then by volume`() {
        assertEquals(listOf("SOL", "SOLV"), SearchRanking.rank("sol", catalog, assets, owned = emptySet()))
    }

    @Test
    fun `matches names and skips owned tokens`() {
        assertEquals(listOf("SOL"), SearchRanking.rank("solana", catalog, assets, owned = emptySet()))
        assertEquals(listOf("PENG"), SearchRanking.rank("pe", catalog, assets, owned = setOf("PEPE")))
    }

    @Test
    fun `blank query returns nothing`() {
        assertTrue(SearchRanking.rank("  ", catalog, assets, owned = emptySet()).isEmpty())
    }
}

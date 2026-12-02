package app.coinpulse.data.repository

import androidx.room.withTransaction
import app.coinpulse.data.local.AppDatabase
import app.coinpulse.data.local.toEntity
import app.coinpulse.data.local.toModel
import app.coinpulse.data.model.AssetInfo
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Tick
import app.coinpulse.data.model.Token
import app.coinpulse.data.remote.MarketDataSource
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface WatchlistRepository {
    val tokens: Flow<List<Token>>

    /** Looks the symbol up on Binance and adds it. [asset] supplies a display name and logo if known. */
    suspend fun add(rawSymbol: String, asset: AssetInfo?): AddTokenResult

    suspend fun remove(symbol: String)

    suspend fun togglePin(symbol: String)

    suspend fun move(symbol: String, by: Int)

    /** Fills in names and logos for tokens added before Binance's asset list loaded. */
    suspend fun applyMetadata(assets: Map<String, AssetInfo>)
}

sealed interface AddTokenResult {
    data class Added(val token: Token, val tick: Tick) : AddTokenResult

    data object Invalid : AddTokenResult

    data class AlreadyAdded(val symbol: String) : AddTokenResult

    data class NotListed(val symbol: String) : AddTokenResult

    data object Unreachable : AddTokenResult
}

class OfflineFirstWatchlistRepository @Inject constructor(
    private val db: AppDatabase,
    private val market: MarketDataSource
) : WatchlistRepository {
    private val tokenDao = db.tokenDao()

    override val tokens: Flow<List<Token>> = tokenDao.observeAll().map { list -> list.map { it.toModel() } }

    override suspend fun add(rawSymbol: String, asset: AssetInfo?): AddTokenResult {
        val symbol = rawSymbol.uppercase().filter { it.isLetterOrDigit() }
        if (symbol.isEmpty()) return AddTokenResult.Invalid
        if (tokenDao.getAll().any { it.symbol == symbol }) return AddTokenResult.AlreadyAdded(symbol)

        val found = try {
            market.find(symbol)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("SwallowedException") e: IOException) {
            return AddTokenResult.Unreachable
        } ?: return AddTokenResult.NotListed(symbol)

        val (tick, venue) = found
        val token = Token(symbol, asset?.name ?: symbol, venue, logoUrl = asset?.logoUrl)
        db.withTransaction {
            tokenDao.insert(token.toEntity(tokenDao.nextPosition()))
            db.quoteDao().upsertAll(listOf(Quote(symbol, tick.price, tick.change24h, tick.receivedAt).toEntity()))
        }
        return AddTokenResult.Added(token, tick)
    }

    override suspend fun remove(symbol: String) = db.withTransaction {
        tokenDao.delete(symbol)
        db.alertDao().deleteForSymbol(symbol)
        db.quoteDao().delete(symbol)
    }

    override suspend fun togglePin(symbol: String) = tokenDao.togglePin(symbol)

    override suspend fun move(symbol: String, by: Int) = tokenDao.move(symbol, by)

    override suspend fun applyMetadata(assets: Map<String, AssetInfo>) {
        val updated = tokenDao.getAll().mapNotNull { t ->
            val info = assets[t.symbol] ?: return@mapNotNull null
            val name = if (t.name == t.symbol) info.name ?: t.name else t.name
            val logo = t.logoUrl ?: info.logoUrl
            if (name == t.name && logo == t.logoUrl) null else t.copy(name = name, logoUrl = logo)
        }
        if (updated.isNotEmpty()) tokenDao.upsertAll(updated)
    }
}

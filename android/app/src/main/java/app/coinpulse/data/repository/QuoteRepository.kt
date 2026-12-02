package app.coinpulse.data.repository

import app.coinpulse.data.local.QuoteDao
import app.coinpulse.data.local.toEntity
import app.coinpulse.data.local.toModel
import app.coinpulse.data.model.Quote
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Last known prices, shown by widgets and the lock screen notification when the app is closed. */
interface QuoteRepository {
    val quotes: Flow<Map<String, Quote>>

    suspend fun save(quotes: Collection<Quote>)
}

class OfflineFirstQuoteRepository @Inject constructor(private val dao: QuoteDao) : QuoteRepository {
    override val quotes: Flow<Map<String, Quote>> =
        dao.observeAll().map { list -> list.associate { it.symbol to it.toModel() } }

    override suspend fun save(quotes: Collection<Quote>) {
        if (quotes.isNotEmpty()) dao.upsertAll(quotes.map { it.toEntity() })
    }
}

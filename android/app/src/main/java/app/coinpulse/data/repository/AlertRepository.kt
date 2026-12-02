package app.coinpulse.data.repository

import app.coinpulse.data.local.AlertDao
import app.coinpulse.data.local.toEntity
import app.coinpulse.data.local.toModel
import app.coinpulse.domain.PriceAlert
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface AlertRepository {
    val alerts: Flow<List<PriceAlert>>

    suspend fun add(alert: PriceAlert)

    suspend fun setEnabled(id: String, enabled: Boolean)

    suspend fun delete(id: String)

    /** Saves the result of a price check without overriding the user's own changes. */
    suspend fun applyEvaluations(updated: List<PriceAlert>)
}

class OfflineFirstAlertRepository @Inject constructor(private val dao: AlertDao) : AlertRepository {
    override val alerts: Flow<List<PriceAlert>> = dao.observeAll().map { list -> list.map { it.toModel() } }

    override suspend fun add(alert: PriceAlert) = dao.upsert(alert.toEntity())

    override suspend fun setEnabled(id: String, enabled: Boolean) = dao.setEnabled(id, enabled)

    override suspend fun delete(id: String) = dao.delete(id)

    override suspend fun applyEvaluations(updated: List<PriceAlert>) = dao.applyEvaluations(updated.map { it.toEntity() })
}

package app.coinpulse.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TokenDao {
    @Query("SELECT * FROM tokens ORDER BY position")
    fun observeAll(): Flow<List<TokenEntity>>

    @Query("SELECT * FROM tokens ORDER BY position")
    suspend fun getAll(): List<TokenEntity>

    @Query("SELECT COUNT(*) FROM tokens")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(token: TokenEntity): Long

    @Upsert
    suspend fun upsertAll(tokens: List<TokenEntity>)

    @Query("DELETE FROM tokens WHERE symbol = :symbol")
    suspend fun delete(symbol: String)

    @Query("UPDATE tokens SET pinned = NOT pinned WHERE symbol = :symbol")
    suspend fun togglePin(symbol: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM tokens")
    suspend fun nextPosition(): Int

    /** Swaps the token with its neighbour [by] places away, if there is one. */
    @Transaction
    suspend fun move(symbol: String, by: Int) {
        val all = getAll()
        val i = all.indexOfFirst { it.symbol == symbol }
        val j = i + by
        if (i < 0 || j !in all.indices) return
        upsertAll(listOf(all[i].copy(position = all[j].position), all[j].copy(position = all[i].position)))
    }
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM alerts ORDER BY createdAt")
    fun observeAll(): Flow<List<AlertEntity>>

    @Upsert
    suspend fun upsert(alert: AlertEntity)

    @Query("UPDATE alerts SET enabled = :enabled, armed = 1 WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM alerts WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM alerts WHERE symbol = :symbol")
    suspend fun deleteForSymbol(symbol: String)

    @Query("SELECT * FROM alerts WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<AlertEntity>

    @Upsert
    suspend fun upsertAll(alerts: List<AlertEntity>)

    /**
     * Saves alert states from a check. Skips alerts the user deleted or switched off meanwhile,
     * so their edits always win.
     */
    @Transaction
    suspend fun applyEvaluations(updated: List<AlertEntity>) {
        val stillEnabled = getByIds(updated.map { it.id }).filter { it.enabled }.map { it.id }.toSet()
        upsertAll(updated.filter { it.id in stillEnabled })
    }
}

@Dao
interface QuoteDao {
    @Query("SELECT * FROM quotes")
    fun observeAll(): Flow<List<QuoteEntity>>

    @Upsert
    suspend fun upsertAll(quotes: List<QuoteEntity>)

    @Query("DELETE FROM quotes WHERE symbol = :symbol")
    suspend fun delete(symbol: String)
}

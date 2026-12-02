package app.coinpulse.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [TokenEntity::class, AlertEntity::class, QuoteEntity::class],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tokenDao(): TokenDao

    abstract fun alertDao(): AlertDao

    abstract fun quoteDao(): QuoteDao

    companion object {
        const val NAME = "coinpulse.db"
    }
}

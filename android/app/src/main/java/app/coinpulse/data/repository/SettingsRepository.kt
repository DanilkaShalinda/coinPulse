package app.coinpulse.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import app.coinpulse.data.model.AppSettings
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setTickerNotification(enabled: Boolean)

    suspend fun setStatusBarPrice(enabled: Boolean)

    suspend fun setLiveAlerts(enabled: Boolean)

    /** When the background check last reached Binance (epoch ms), 0 if never. */
    suspend fun lastCheck(): Long

    suspend fun setLastCheck(time: Long)
}

class DataStoreSettingsRepository @Inject constructor(
    private val store: DataStore<Preferences>
) : SettingsRepository {
    private object Keys {
        val TICKER = booleanPreferencesKey("ticker_notification")
        val STATUS_BAR_PRICE = booleanPreferencesKey("status_bar_price")
        val LIVE_ALERTS = booleanPreferencesKey("live_alerts")
        val LAST_CHECK = longPreferencesKey("last_check")
    }

    override val settings: Flow<AppSettings> = store.data.map { p ->
        val defaults = AppSettings()
        AppSettings(
            tickerNotification = p[Keys.TICKER] ?: defaults.tickerNotification,
            statusBarPrice = p[Keys.STATUS_BAR_PRICE] ?: defaults.statusBarPrice,
            liveAlerts = p[Keys.LIVE_ALERTS] ?: defaults.liveAlerts
        )
    }

    override suspend fun setTickerNotification(enabled: Boolean) = set(Keys.TICKER, enabled)

    override suspend fun setStatusBarPrice(enabled: Boolean) = set(Keys.STATUS_BAR_PRICE, enabled)

    override suspend fun setLiveAlerts(enabled: Boolean) = set(Keys.LIVE_ALERTS, enabled)

    override suspend fun lastCheck(): Long = store.data.first()[Keys.LAST_CHECK] ?: 0L

    override suspend fun setLastCheck(time: Long) = set(Keys.LAST_CHECK, time)

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }
}

package app.coinpulse.di

import app.coinpulse.data.remote.BinanceDataSource
import app.coinpulse.data.remote.BinanceStream
import app.coinpulse.data.remote.MarketDataSource
import app.coinpulse.data.remote.MarketStream
import app.coinpulse.data.repository.AlertRepository
import app.coinpulse.data.repository.DataStoreSettingsRepository
import app.coinpulse.data.repository.LiveMarketRepository
import app.coinpulse.data.repository.MarketRepository
import app.coinpulse.data.repository.OfflineFirstAlertRepository
import app.coinpulse.data.repository.OfflineFirstQuoteRepository
import app.coinpulse.data.repository.OfflineFirstWatchlistRepository
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.data.repository.WatchlistRepository
import app.coinpulse.domain.AlertNotifier
import app.coinpulse.domain.WidgetUpdater
import app.coinpulse.notifications.AndroidAlertNotifier
import app.coinpulse.widget.GlanceWidgetUpdater
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface BindingsModule {
    @Binds
    fun marketDataSource(impl: BinanceDataSource): MarketDataSource

    @Binds
    fun marketStream(impl: BinanceStream): MarketStream

    @Binds
    @Singleton
    fun watchlistRepository(impl: OfflineFirstWatchlistRepository): WatchlistRepository

    @Binds
    @Singleton
    fun alertRepository(impl: OfflineFirstAlertRepository): AlertRepository

    @Binds
    @Singleton
    fun quoteRepository(impl: OfflineFirstQuoteRepository): QuoteRepository

    @Binds
    @Singleton
    fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    fun marketRepository(impl: LiveMarketRepository): MarketRepository

    @Binds
    fun alertNotifier(impl: AndroidAlertNotifier): AlertNotifier

    @Binds
    fun widgetUpdater(impl: GlanceWidgetUpdater): WidgetUpdater
}

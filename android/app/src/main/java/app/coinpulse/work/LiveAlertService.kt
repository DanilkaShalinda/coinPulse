package app.coinpulse.work

import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import app.coinpulse.core.ApplicationScope
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.domain.CheckPricesUseCase
import app.coinpulse.notifications.AndroidAlertNotifier
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * "Live alerts": checks every ~20 s while switched on. Runs as a foreground service, so its
 * notification (the lock screen price ticker) stays visible while it's active.
 *
 * Android 15+ limits this service type to about 6 hours a day. When the system stops it, alerts
 * fall back to the 15-minute worker until the app is opened again.
 */
@AndroidEntryPoint
class LiveAlertService : LifecycleService() {
    @Inject lateinit var checkPrices: CheckPricesUseCase

    @Inject lateinit var notifier: AndroidAlertNotifier

    @Inject lateinit var settings: SettingsRepository

    @Inject @ApplicationScope
    lateinit var appScope: CoroutineScope

    private var loop: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        try {
            ServiceCompat.startForeground(this, AndroidAlertNotifier.TICKER_ID, notifier.startingNotification(), type)
        } catch (@Suppress("SwallowedException") e: IllegalStateException) {
            // Not allowed now (started from the background, or the daily limit was reached).
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        if (loop?.isActive != true) {
            loop = lifecycleScope.launch {
                while (isActive) {
                    checkPrices(live = true)
                    delay(INTERVAL_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        // Put back the plain price notification, or remove it, now that live mode is off.
        appScope.launch {
            if (settings.settings.first().tickerNotification) notifier.showTicker(live = false) else notifier.hideTicker()
        }
        super.onDestroy()
    }

    companion object {
        private const val INTERVAL_MS = 20_000L

        @Volatile
        var isRunning: Boolean = false
            private set
    }
}

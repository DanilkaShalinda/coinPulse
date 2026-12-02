package app.coinpulse.work

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Starts and stops background price checks. */
@Singleton
class AlertScheduler @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<PriceCheckWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(online)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun checkNow() {
        val request = OneTimeWorkRequestBuilder<PriceCheckWorker>().setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
    }

    /** Must be called while the app is visible: Android blocks starting it from the background. */
    fun startLiveAlerts() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, LiveAlertService::class.java))
        } catch (@Suppress("SwallowedException") e: IllegalStateException) {
            // Not allowed right now; it starts the next time the app is opened.
        }
    }

    fun stopLiveAlerts() {
        context.stopService(Intent(context, LiveAlertService::class.java))
    }

    private companion object {
        const val PERIODIC = "price-check"
        const val NOW = "price-check-now"
        const val PERIOD_MINUTES = 15L
    }
}

package app.coinpulse.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.coinpulse.domain.CheckPricesUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Default alert mode: Android runs this about every 15 minutes, even when the app is closed. */
@HiltWorker
class PriceCheckWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val checkPrices: CheckPricesUseCase
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (checkPrices(live = LiveAlertService.isRunning)) Result.success() else Result.retry()
}

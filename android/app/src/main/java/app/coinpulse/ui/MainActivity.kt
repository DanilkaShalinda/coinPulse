package app.coinpulse.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.domain.AlertNotifier
import app.coinpulse.ui.navigation.CoinPulseApp
import app.coinpulse.ui.theme.CoinPulseColors
import app.coinpulse.ui.theme.CoinPulseTheme
import app.coinpulse.work.AlertScheduler
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var scheduler: AlertScheduler

    @Inject lateinit var notifier: AlertNotifier

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(CoinPulseColors.Background.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(CoinPulseColors.Surface.toArgb())
        )
        super.onCreate(savedInstanceState)
        setContent { CoinPulseTheme { CoinPulseApp() } }
    }

    override fun onStart() {
        super.onStart()
        // Android only allows (re)starting the foreground service while the app is visible.
        lifecycleScope.launch {
            val s = settings.settings.first()
            if (s.liveAlerts) {
                scheduler.startLiveAlerts()
            } else if (s.tickerNotification) {
                notifier.showTicker(live = false)
            }
        }
    }
}

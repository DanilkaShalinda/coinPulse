package app.coinpulse.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.coinpulse.data.model.AppSettings
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.domain.Signal
import app.coinpulse.notifications.AndroidAlertNotifier
import app.coinpulse.work.AlertScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Settings tab. Also owns the Live alerts switch shown on the Alerts tab. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val scheduler: AlertScheduler,
    private val notifier: AndroidAlertNotifier
) : ViewModel() {

    val uiState: StateFlow<AppSettings> =
        settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppSettings())

    fun setTickerNotification(enabled: Boolean) = viewModelScope.launch {
        settings.setTickerNotification(enabled)
        if (enabled) notifier.showTicker(live = false) else notifier.hideTicker()
    }

    fun setStatusBarPrice(enabled: Boolean) = viewModelScope.launch {
        settings.setStatusBarPrice(enabled)
        val s = uiState.value
        if (s.liveAlerts || s.tickerNotification) notifier.showTicker(live = s.liveAlerts)
    }

    fun setLiveAlerts(enabled: Boolean) = viewModelScope.launch {
        settings.setLiveAlerts(enabled)
        if (enabled) scheduler.startLiveAlerts() else scheduler.stopLiveAlerts()
    }

    fun sendTest(signal: Signal) = notifier.sendTest(signal)

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

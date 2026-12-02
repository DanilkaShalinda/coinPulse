package app.coinpulse.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.coinpulse.data.repository.AlertRepository
import app.coinpulse.domain.PriceAlert
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AlertsUiState(val loading: Boolean = true, val alerts: List<PriceAlert> = emptyList())

@HiltViewModel
class AlertsViewModel @Inject constructor(private val repository: AlertRepository) : ViewModel() {

    /** Active alerts first, then by coin. */
    val uiState: StateFlow<AlertsUiState> = repository.alerts
        .map { list -> AlertsUiState(false, list.sortedWith(compareByDescending<PriceAlert> { it.enabled }.thenBy { it.symbol })) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AlertsUiState())

    fun setEnabled(id: String, enabled: Boolean) = viewModelScope.launch { repository.setEnabled(id, enabled) }

    fun delete(id: String) = viewModelScope.launch { repository.delete(id) }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

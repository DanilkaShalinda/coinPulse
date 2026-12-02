package app.coinpulse.ui.alerts

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.coinpulse.R
import app.coinpulse.ui.components.AlertRow
import app.coinpulse.ui.components.EmptyState
import app.coinpulse.ui.settings.LiveAlertsCard
import app.coinpulse.ui.settings.SettingsViewModel
import app.coinpulse.ui.theme.CoinPulseColors

@Composable
fun AlertsRoute(viewModel: AlertsViewModel = hiltViewModel(), settingsViewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by settingsViewModel.uiState.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Text(
                stringResource(R.string.tab_alerts),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = CoinPulseColors.Text,
                modifier = Modifier.padding(top = 16.dp, start = 4.dp, bottom = 12.dp)
            )
            LiveAlertsCard(settings.liveAlerts, settingsViewModel::setLiveAlerts)
            Spacer(Modifier.height(14.dp))
        }
        if (!state.loading && state.alerts.isEmpty()) {
            item {
                EmptyState(stringResource(R.string.alerts_empty_title), stringResource(R.string.alerts_empty_body), Modifier.fillMaxWidth())
            }
        }
        items(state.alerts, key = { it.id }) { alert ->
            AlertRow(alert, onEnabledChange = { viewModel.setEnabled(alert.id, it) }, onDelete = { viewModel.delete(alert.id) })
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

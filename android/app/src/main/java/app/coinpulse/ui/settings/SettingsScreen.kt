package app.coinpulse.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.coinpulse.R
import app.coinpulse.domain.Signal
import app.coinpulse.ui.components.rememberNotificationPermission
import app.coinpulse.ui.theme.CoinPulseColors

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestPermission = rememberNotificationPermission()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Text(
            stringResource(R.string.tab_settings),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = CoinPulseColors.Text,
            modifier = Modifier.padding(top = 16.dp, start = 4.dp)
        )

        SectionTitle(stringResource(R.string.settings_lock_screen))
        Card {
            SwitchRow(
                title = stringResource(R.string.settings_ticker),
                subtitle = stringResource(R.string.settings_ticker_desc),
                checked = settings.tickerNotification || settings.liveAlerts,
                enabled = !settings.liveAlerts
            ) { on ->
                if (on) requestPermission { if (it) viewModel.setTickerNotification(true) } else viewModel.setTickerNotification(false)
            }
            SwitchRow(
                title = stringResource(R.string.settings_status_bar),
                subtitle = stringResource(R.string.settings_status_bar_desc),
                checked = settings.statusBarPrice,
                onChange = viewModel::setStatusBarPrice
            )
        }
        Footnote(stringResource(R.string.settings_pin_hint))

        SectionTitle(stringResource(R.string.tab_alerts))
        LiveAlertsCard(settings.liveAlerts, viewModel::setLiveAlerts)
        Footnote(stringResource(R.string.settings_alerts_hint))

        SectionTitle(stringResource(R.string.settings_sounds))
        Card {
            Text(
                stringResource(R.string.settings_sounds_desc),
                fontSize = 13.sp,
                color = CoinPulseColors.Muted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                listOf(R.string.test_up to Signal.UP, R.string.test_down to Signal.DOWN, R.string.test_big to Signal.BIG_UP)
                    .forEach { (label, signal) ->
                        FilledTonalButton(onClick = { requestPermission { if (it) viewModel.sendTest(signal) } }) {
                            Text(stringResource(label), fontSize = 13.sp)
                        }
                    }
            }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text(stringResource(R.string.settings_open_system)) }
        }

        SectionTitle(stringResource(R.string.settings_about))
        Card {
            Text(
                stringResource(R.string.settings_about_data),
                fontSize = 13.sp,
                color = CoinPulseColors.Muted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Text(
                stringResource(R.string.settings_about_privacy),
                fontSize = 13.sp,
                color = CoinPulseColors.Muted,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Live alerts switch. Turning it on asks for notification permission first. */
@Composable
fun LiveAlertsCard(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val requestPermission = rememberNotificationPermission()
    Card {
        SwitchRow(
            title = stringResource(R.string.live_alerts),
            subtitle = stringResource(R.string.live_alerts_desc),
            checked = enabled
        ) { on -> if (on) requestPermission { granted -> if (granted) onChange(true) } else onChange(false) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = CoinPulseColors.Muted,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp)
    )
}

@Composable
private fun Footnote(text: String) {
    Text(text, color = CoinPulseColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(6.dp))
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(
            RoundedCornerShape(16.dp)
        ).background(CoinPulseColors.Card).padding(horizontal = 14.dp, vertical = 6.dp),
        content = content
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 15.sp, color = if (enabled) CoinPulseColors.Text else CoinPulseColors.Muted)
            Text(subtitle, fontSize = 12.sp, color = CoinPulseColors.Muted)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = CoinPulseColors.Accent)
        )
    }
}

package app.coinpulse.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.coinpulse.R
import app.coinpulse.core.Format
import app.coinpulse.domain.AlertKind
import app.coinpulse.domain.PriceAlert
import app.coinpulse.domain.Repeat
import app.coinpulse.ui.theme.CoinPulseColors

@Composable
fun alertDescription(alert: PriceAlert): String = when (alert.kind) {
    AlertKind.ABOVE -> stringResource(R.string.alert_above, Format.price(alert.target))
    AlertKind.BELOW -> stringResource(R.string.alert_below, Format.price(alert.target))
    AlertKind.MOVE -> stringResource(R.string.alert_move, Format.plain(alert.target), Format.window(alert.windowMinutes))
}

/** One alert, with an on/off switch and delete. Used on the coin sheet and the Alerts tab. */
@Composable
fun AlertRow(
    alert: PriceAlert,
    onEnabledChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showSymbol: Boolean = true
) {
    val color = when (alert.kind) {
        AlertKind.ABOVE -> CoinPulseColors.Up
        AlertKind.BELOW -> CoinPulseColors.Down
        AlertKind.MOVE -> CoinPulseColors.Orange
    }
    val icon = when (alert.kind) {
        AlertKind.ABOVE -> "▲"
        AlertKind.BELOW -> "▼"
        AlertKind.MOVE -> "⚡"
    }
    val repeat = stringResource(if (alert.repeat == Repeat.ONCE) R.string.repeat_once else R.string.repeat_every_time)
    val status = buildList {
        add(repeat)
        alert.lastFiredAt?.let { add(stringResource(R.string.alert_last_fired, RelativeTime.format(it))) }
        if (!alert.enabled && alert.firedCount > 0 && alert.repeat == Repeat.ONCE) add(stringResource(R.string.alert_done))
    }.joinToString(" · ")

    Row(
        modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(14.dp)).background(CoinPulseColors.Subtle)
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, color = color, fontSize = 16.sp)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                (if (showSymbol) alert.symbol + "  " else "") + alertDescription(alert),
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = CoinPulseColors.Text
            )
            Text(status, color = CoinPulseColors.Muted, fontSize = 12.sp)
        }
        Switch(
            checked = alert.enabled,
            onCheckedChange = onEnabledChange,
            colors = SwitchDefaults.colors(checkedTrackColor = CoinPulseColors.Accent)
        )
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.action_delete_alert),
                tint = CoinPulseColors.Muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

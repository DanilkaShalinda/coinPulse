package app.coinpulse.ui.detail

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.coinpulse.R
import app.coinpulse.core.Format
import app.coinpulse.data.model.Venue
import app.coinpulse.domain.Repeat
import app.coinpulse.ui.components.AlertRow
import app.coinpulse.ui.components.ChangePill
import app.coinpulse.ui.components.CoinIcon
import app.coinpulse.ui.components.PerpBadge
import app.coinpulse.ui.components.Sparkline
import app.coinpulse.ui.components.StatCell
import app.coinpulse.ui.components.rememberNotificationPermission
import app.coinpulse.ui.theme.CoinPulseColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoinDetailSheet(symbol: String, onDismiss: () -> Unit) {
    val viewModel = hiltViewModel<CoinDetailViewModel, CoinDetailViewModel.Factory>(key = symbol) { it.create(symbol) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val token = state.token ?: return
    val context = LocalContext.current
    val requestPermission = rememberNotificationPermission()
    val notificationsOff = stringResource(R.string.msg_notifications_off)

    /** Saves an alert, asking for notification permission first if needed. */
    fun withPermission(save: () -> Unit) = requestPermission { granted ->
        save()
        if (!granted) Toast.makeText(context, notificationsOff, Toast.LENGTH_LONG).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = CoinPulseColors.Surface
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .navigationBarsPadding().padding(bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoinIcon(token.logo, token.symbol, size = 44.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(token.symbol, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = CoinPulseColors.Text)
                        if (token.venue == Venue.FUTURES) PerpBadge(Modifier.padding(start = 6.dp))
                    }
                    Text(token.name, color = CoinPulseColors.Muted, fontSize = 13.sp)
                }
            }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Format.price(state.price), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = CoinPulseColors.Text)
                ChangePill(state.change24h, Modifier.padding(start = 10.dp), large = true)
            }
            Sparkline(
                state.history,
                CoinPulseColors.trend(state.change24h),
                Modifier.fillMaxWidth().height(90.dp).padding(vertical = 10.dp),
                strokeWidth = 2.dp
            )
            Stats(state)
            Actions(
                pinned = token.pinned,
                onTogglePin = viewModel::togglePin,
                onOpenBinance = {
                    val path = if (token.venue == Venue.FUTURES) "futures/${token.symbol}USDT" else "trade/${token.symbol}_USDT"
                    context.startActivity(Intent(Intent.ACTION_VIEW, "https://www.binance.com/en/$path".toUri()))
                },
                onRemove = {
                    viewModel.remove()
                    onDismiss()
                }
            )

            Text(
                stringResource(R.string.alerts_title_coin),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = CoinPulseColors.Text,
                modifier = Modifier.padding(top = 18.dp)
            )
            Text(
                stringResource(R.string.alerts_coin_body, token.symbol),
                color = CoinPulseColors.Muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
            state.alerts.forEach { alert ->
                AlertRow(
                    alert = alert,
                    onEnabledChange = { viewModel.setAlertEnabled(alert.id, it) },
                    onDelete = { viewModel.deleteAlert(alert.id) },
                    showSymbol = false
                )
            }
            AlertPresets(
                symbol = token.symbol,
                price = state.price,
                onPercent = { p -> withPermission { viewModel.addPercentAlert(p) } },
                onPrice = { target, repeat -> withPermission { viewModel.addPriceAlert(target, repeat) } },
                onMove = { pct, window, repeat -> withPermission { viewModel.addMoveAlert(pct, window, repeat) } }
            )
        }
    }
}

@Composable
private fun Stats(state: CoinDetailUiState) {
    val tick = state.tick
    val token = state.token ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatCell(stringResource(R.string.stat_high), Format.price(tick?.high24h), Modifier.weight(1f))
        StatCell(stringResource(R.string.stat_low), Format.price(tick?.low24h), Modifier.weight(1f))
        StatCell(stringResource(R.string.stat_volume), Format.large(tick?.quoteVolume), Modifier.weight(1f))
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatCell(stringResource(R.string.stat_open), Format.price(tick?.open24h), Modifier.weight(1f))
        val pair = stringResource(if (token.venue == Venue.FUTURES) R.string.pair_perp else R.string.pair_spot, token.symbol)
        StatCell(stringResource(R.string.stat_pair), pair, Modifier.weight(1f))
        StatCell(
            stringResource(R.string.stat_change),
            Format.percent(state.change24h),
            Modifier.weight(1f),
            CoinPulseColors.trend(state.change24h)
        )
    }
}

@Composable
private fun Actions(pinned: Boolean, onTogglePin: () -> Unit, onOpenBinance: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = onTogglePin) {
            Icon(if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin, null, Modifier.size(16.dp))
            Text(stringResource(if (pinned) R.string.action_unpin else R.string.action_pin), Modifier.padding(start = 6.dp))
        }
        OutlinedButton(onClick = onOpenBinance) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp))
            Text(stringResource(R.string.action_open_binance), Modifier.padding(start = 6.dp))
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onRemove) { Text(stringResource(R.string.action_remove), color = CoinPulseColors.Down) }
    }
}

private enum class AlertDialogType { PRICE, MOVE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlertPresets(
    symbol: String,
    price: Double?,
    onPercent: (Int) -> Unit,
    onPrice: (Double, Repeat) -> Unit,
    onMove: (Double, Int, Repeat) -> Unit
) {
    var dialog by remember { mutableStateOf<AlertDialogType?>(null) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (price != null) {
            PRESET_PERCENTS.forEach { p ->
                PresetChip("+$p%  ${Format.price(price * (1 + p / 100.0), compact = true)}", CoinPulseColors.Up) { onPercent(p) }
                PresetChip("−$p%  ${Format.price(price * (1 - p / 100.0), compact = true)}", CoinPulseColors.Down) { onPercent(-p) }
            }
            PresetChip(stringResource(R.string.preset_custom_price), CoinPulseColors.Accent) { dialog = AlertDialogType.PRICE }
        }
        PresetChip(stringResource(R.string.preset_big_move), CoinPulseColors.Orange) { dialog = AlertDialogType.MOVE }
    }
    when (dialog) {
        AlertDialogType.PRICE -> PriceDialog(symbol, price ?: 0.0, onDismiss = { dialog = null }) { target, repeat ->
            onPrice(target, repeat)
            dialog = null
        }

        AlertDialogType.MOVE -> MoveDialog(symbol, onDismiss = { dialog = null }) { pct, window, repeat ->
            onMove(pct, window, repeat)
            dialog = null
        }

        null -> Unit
    }
}

@Composable
private fun PresetChip(label: String, color: Color, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium) },
        colors = AssistChipDefaults.assistChipColors(containerColor = color.copy(alpha = 0.12f), labelColor = color),
        border = null
    )
}

@Composable
private fun RepeatPicker(repeat: Repeat, onChange: (Repeat) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = repeat == Repeat.ONCE, onClick = {
            onChange(Repeat.ONCE)
        }, label = { Text(stringResource(R.string.repeat_once)) })
        FilterChip(
            selected = repeat == Repeat.EVERY_TIME,
            onClick = { onChange(Repeat.EVERY_TIME) },
            label = { Text(stringResource(R.string.repeat_every_time)) }
        )
    }
}

@Composable
private fun PriceDialog(symbol: String, current: Double, onDismiss: () -> Unit, onSave: (Double, Repeat) -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) String.format(Locale.US, "%.6g", current) else "") }
    var repeat by remember { mutableStateOf(Repeat.ONCE) }
    val target = text.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CoinPulseColors.Card,
        title = { Text(stringResource(R.string.dialog_price_title, symbol)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    prefix = { Text("$") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                val hint = when {
                    target == null || current <= 0 -> stringResource(R.string.dialog_now, Format.price(current))
                    target >= current -> stringResource(R.string.dialog_rises_above, Format.price(current))
                    else -> stringResource(R.string.dialog_falls_below, Format.price(current))
                }
                Text(hint, color = CoinPulseColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                RepeatPicker(repeat) { repeat = it }
            }
        },
        confirmButton = {
            TextButton(enabled = target != null, onClick = {
                target?.let { onSave(it, repeat) }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveDialog(symbol: String, onDismiss: () -> Unit, onSave: (Double, Int, Repeat) -> Unit) {
    var percent by remember { mutableDoubleStateOf(DEFAULT_MOVE) }
    var window by remember { mutableIntStateOf(DEFAULT_WINDOW) }
    var repeat by remember { mutableStateOf(Repeat.EVERY_TIME) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CoinPulseColors.Card,
        title = { Text(stringResource(R.string.dialog_move_title, symbol)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.dialog_moves_at_least), color = CoinPulseColors.Muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MOVE_OPTIONS.forEach { p ->
                        FilterChip(selected = percent == p, onClick = { percent = p }, label = { Text("±${Format.plain(p)}%") })
                    }
                }
                Text(stringResource(R.string.dialog_within), color = CoinPulseColors.Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WINDOW_OPTIONS.forEach { w ->
                        FilterChip(selected = window == w, onClick = { window = w }, label = { Text(Format.window(w)) })
                    }
                }
                RepeatPicker(repeat) { repeat = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(percent, window, repeat) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

private val PRESET_PERCENTS = listOf(5, 10)
private val MOVE_OPTIONS = listOf(2.0, 3.0, 5.0, 10.0, 20.0)
private val WINDOW_OPTIONS = listOf(15, 60, 240)
private const val DEFAULT_MOVE = 5.0
private const val DEFAULT_WINDOW = 60

package app.coinpulse.ui.watchlist

import androidx.compose.animation.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.coinpulse.R
import app.coinpulse.core.Format
import app.coinpulse.data.model.Token
import app.coinpulse.ui.components.AppGlyph
import app.coinpulse.ui.components.ChangePill
import app.coinpulse.ui.components.CoinIcon
import app.coinpulse.ui.components.EmptyState
import app.coinpulse.ui.components.LiveBadge
import app.coinpulse.ui.components.PerpBadge
import app.coinpulse.ui.components.RelativeTime
import app.coinpulse.ui.components.Sparkline
import app.coinpulse.ui.detail.CoinDetailSheet
import app.coinpulse.ui.theme.CoinPulseColors
import app.coinpulse.ui.theme.CoinPulseTheme
import kotlinx.coroutines.delay

@Composable
fun WatchlistRoute(snackbar: SnackbarHostState, viewModel: WatchlistViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val search by viewModel.searchState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val resources = LocalResources.current

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        val text = when (m) {
            is WatchlistMessage.AlreadyAdded -> resources.getString(R.string.msg_already_added, m.symbol)
            is WatchlistMessage.NotListed -> resources.getString(R.string.msg_not_listed, m.symbol)
            WatchlistMessage.Unreachable -> resources.getString(R.string.msg_unreachable)
            WatchlistMessage.Invalid -> resources.getString(R.string.msg_invalid)
        }
        snackbar.showSnackbar(text)
        viewModel.messageShown()
    }

    WatchlistScreen(
        state = state,
        search = search,
        onQueryChange = viewModel::onQueryChange,
        onSubmit = viewModel::submitQuery,
        onAdd = viewModel::add,
        onOpen = { selected = it },
        onTogglePin = viewModel::togglePin,
        onMove = viewModel::move,
        onRemove = viewModel::remove,
        onRefresh = viewModel::refresh
    )

    selected?.let { symbol ->
        if (state.rows.none { it.token.symbol == symbol } && !state.loading) {
            selected = null
        } else {
            CoinDetailSheet(symbol = symbol, onDismiss = { selected = null })
        }
    }
}

@Composable
fun WatchlistScreen(
    state: WatchlistUiState,
    search: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onAdd: (String) -> Unit,
    onOpen: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        Header(state, onRefresh)
        if (state.unreachable) WarningBanner(stringResource(R.string.msg_unreachable))
        SearchField(search, onQueryChange, onSubmit)
        when {
            search.query.isNotBlank() -> Suggestions(search, onAdd)

            !state.loading && state.rows.isEmpty() -> EmptyState(
                stringResource(R.string.watchlist_empty_title),
                stringResource(R.string.watchlist_empty_body),
                Modifier.fillMaxWidth()
            )

            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                items(state.rows, key = { it.token.symbol }) { row ->
                    TokenRow(
                        row = row,
                        onClick = { onOpen(row.token.symbol) },
                        onTogglePin = { onTogglePin(row.token.symbol) },
                        onMove = { by -> onMove(row.token.symbol, by) },
                        onRemove = { onRemove(row.token.symbol) }
                    )
                }
                item {
                    Text(
                        pluralStringResource(R.plurals.watchlist_footer, state.rows.size, state.rows.size, state.pinnedCount),
                        color = CoinPulseColors.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(state: WatchlistUiState, onRefresh: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val updated = state.lastUpdate?.let { RelativeTime.format(it, now) } ?: stringResource(R.string.never)

    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppGlyph(size = 38.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.app_name), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CoinPulseColors.Text)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiveBadge(state.connected)
                Text(
                    stringResource(R.string.updated_ago, updated),
                    color = CoinPulseColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
        IconButton(onClick = onRefresh) {
            if (state.refreshing) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Filled.Refresh, stringResource(R.string.action_refresh), tint = CoinPulseColors.Muted)
            }
        }
    }
}

@Composable
private fun SearchField(search: SearchUiState, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    TextField(
        value = search.query,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, null, tint = CoinPulseColors.Muted) },
        trailingIcon = {
            when {
                search.adding -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)

                search.query.isNotEmpty() -> IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.action_clear), tint = CoinPulseColors.Muted)
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = CoinPulseColors.SubtleStrong,
            unfocusedContainerColor = CoinPulseColors.Subtle,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 8.dp)
    )
}

@Composable
private fun Suggestions(search: SearchUiState, onAdd: (String) -> Unit) {
    val hint = when {
        !search.catalogLoaded -> stringResource(R.string.search_loading)
        search.suggestions.isEmpty() -> stringResource(R.string.search_no_match, search.query.uppercase())
        else -> null
    }
    if (hint != null) {
        Text(hint, color = CoinPulseColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
        return
    }
    LazyColumn(
        Modifier.padding(horizontal = 14.dp).clip(RoundedCornerShape(16.dp)).background(CoinPulseColors.Subtle).padding(4.dp)
    ) {
        items(search.suggestions, key = { it.symbol }) { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onAdd(s.symbol) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoinIcon(s.logoUrl, s.symbol, size = 24.dp)
                Spacer(Modifier.width(10.dp))
                Text(s.symbol, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CoinPulseColors.Text)
                if (s.futures) PerpBadge(Modifier.padding(start = 6.dp))
                Text(
                    s.name.orEmpty(),
                    color = CoinPulseColors.Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
                Text(stringResource(R.string.search_volume, Format.large(s.volume)), color = CoinPulseColors.Muted, fontSize = 11.sp)
                Icon(
                    Icons.Filled.AddCircle,
                    stringResource(R.string.action_add),
                    tint = CoinPulseColors.Accent,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TokenRow(
    row: TokenRowState,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val token = row.token
    var menuOpen by remember { mutableStateOf(false) }

    // Flash green or red when the price ticks.
    val flash = remember { Animatable(CoinPulseColors.Text) }
    var previous by remember { mutableStateOf(row.price) }
    LaunchedEffect(row.price) {
        val old = previous
        previous = row.price
        if (old != null && row.price != null && old != row.price) {
            flash.snapTo(if (row.price > old) CoinPulseColors.Up else CoinPulseColors.Down)
            delay(FLASH_HOLD_MS)
            flash.animateTo(CoinPulseColors.Text, tween(FLASH_FADE_MS))
        }
    }

    Box {
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp))
                .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoinIcon(token.logo, token.symbol)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(token.symbol, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = CoinPulseColors.Text)
                    if (token.venue == app.coinpulse.data.model.Venue.FUTURES) PerpBadge()
                    if (row.live) Box(Modifier.size(5.dp).clip(CircleShape).background(CoinPulseColors.Up))
                }
                Text(token.name, color = CoinPulseColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Sparkline(row.history, CoinPulseColors.trend(row.change24h), Modifier.width(64.dp).height(26.dp))
            Column(Modifier.width(104.dp), horizontalAlignment = Alignment.End) {
                Text(Format.price(row.price), color = flash.value, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                ChangePill(row.change24h)
            }
            IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (token.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    stringResource(if (token.pinned) R.string.action_unpin else R.string.action_pin),
                    tint = if (token.pinned) CoinPulseColors.Accent else CoinPulseColors.Muted.copy(alpha = 0.5f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        RowMenu(token, menuOpen, onDismiss = { menuOpen = false }, onTogglePin, onMove, onRemove)
    }
}

@Composable
private fun RowMenu(
    token: Token,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (token.pinned) R.string.action_unpin else R.string.action_pin_long)) },
            onClick = {
                onTogglePin()
                onDismiss()
            }
        )
        DropdownMenuItem(text = { Text(stringResource(R.string.action_move_up)) }, onClick = {
            onMove(-1)
            onDismiss()
        })
        DropdownMenuItem(text = { Text(stringResource(R.string.action_move_down)) }, onClick = {
            onMove(1)
            onDismiss()
        })
        DropdownMenuItem(
            text = { Text(stringResource(R.string.action_remove_symbol, token.symbol), color = CoinPulseColors.Down) },
            onClick = {
                onRemove()
                onDismiss()
            }
        )
    }
}

@Composable
private fun WarningBanner(message: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp))
            .background(CoinPulseColors.Orange.copy(alpha = 0.13f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Warning, null, tint = CoinPulseColors.Orange, modifier = Modifier.size(16.dp))
        Text(message, fontSize = 13.sp, color = CoinPulseColors.Text, modifier = Modifier.padding(start = 8.dp))
    }
}

private const val FLASH_HOLD_MS = 250L
private const val FLASH_FADE_MS = 900

@Preview
@Composable
private fun WatchlistPreview() {
    val rows = listOf(
        TokenRowState(Token("BTC", "Bitcoin", pinned = true), 60_118.37, -0.8, listOf(1.0, 1.1, 1.05, 1.2), live = true),
        TokenRowState(Token("ETH", "Ethereum"), 1_672.99, 1.57, listOf(1.0, 0.9, 1.1), live = true)
    )
    CoinPulseTheme {
        Box(Modifier.background(CoinPulseColors.Background)) {
            WatchlistScreen(
                state = WatchlistUiState(loading = false, rows = rows, connected = true, lastUpdate = System.currentTimeMillis()),
                search = SearchUiState(catalogLoaded = true),
                onQueryChange = {},
                onSubmit = {},
                onAdd = {},
                onOpen = {},
                onTogglePin = {},
                onMove = { _, _ -> },
                onRemove = {},
                onRefresh = {}
            )
        }
    }
}

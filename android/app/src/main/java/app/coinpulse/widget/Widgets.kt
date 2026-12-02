package app.coinpulse.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.coinpulse.R
import app.coinpulse.core.Format
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Token
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.WatchlistRepository
import app.coinpulse.domain.WidgetUpdater
import app.coinpulse.ui.MainActivity
import app.coinpulse.ui.theme.CoinPulseColors
import app.coinpulse.work.AlertScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

/** Glance widgets can't use constructor injection, so they read repositories through this entry point. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun watchlist(): WatchlistRepository

    fun quotes(): QuoteRepository

    fun scheduler(): AlertScheduler
}

private fun Context.entryPoint() = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

class GlanceWidgetUpdater @Inject constructor(@param:ApplicationContext private val context: Context) : WidgetUpdater {
    override suspend fun updateAll() {
        WatchlistWidget().updateAll(context)
        CoinWidget().updateAll(context)
    }
}

/** The widgets are dark in both light and dark mode, like the app. */
private object WidgetColors {
    private fun fixed(color: Color) = ColorProvider(day = color, night = color)

    val background = fixed(CoinPulseColors.WidgetBackground)
    val text = fixed(Color.White)
    val muted = fixed(CoinPulseColors.Muted)
    val up = fixed(CoinPulseColors.Up)
    val down = fixed(CoinPulseColors.Down)
    val accent = fixed(CoinPulseColors.AccentLight)

    fun trend(value: Double?) = when {
        value == null || value == 0.0 -> muted
        value > 0 -> up
        else -> down
    }
}

private fun time(ms: Long?): String = ms?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: "—"

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.entryPoint().scheduler().checkNow()
    }
}

@Composable
private fun Header(updatedAt: Long?) {
    val context = LocalContext.current
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(R.drawable.ic_stat_pulse),
            contentDescription = null,
            modifier = GlanceModifier.size(14.dp),
            colorFilter = ColorFilter.tint(WidgetColors.accent)
        )
        Spacer(GlanceModifier.width(5.dp))
        Text(
            context.getString(R.string.app_name),
            style = TextStyle(color = WidgetColors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(time(updatedAt), style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp))
        Spacer(GlanceModifier.width(6.dp))
        Image(
            ImageProvider(R.drawable.ic_refresh),
            contentDescription = context.getString(R.string.action_refresh),
            modifier = GlanceModifier.size(18.dp).clickable(actionRunCallback<RefreshCallback>()),
            colorFilter = ColorFilter.tint(WidgetColors.muted)
        )
    }
}

// Watchlist widget: pinned coins (or the first few) with price and 24h change.

class WatchlistWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = context.entryPoint()
        provideContent {
            val tokens by entry.watchlist().tokens.collectAsState(initial = emptyList())
            val quotes by entry.quotes().quotes.collectAsState(initial = emptyMap())
            WatchlistContent(tokens, quotes)
        }
    }
}

@Composable
private fun WatchlistContent(tokens: List<Token>, quotes: Map<String, Quote>) {
    val context = LocalContext.current
    val height = LocalSize.current.height
    val rows = when {
        height < 130.dp -> 2
        height < 200.dp -> 3
        height < 260.dp -> 5
        else -> 7
    }
    val shown = tokens.filter { it.pinned }.ifEmpty { tokens }.take(rows)
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(WidgetColors.background)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Header(quotes.values.maxOfOrNull { it.updatedAt })
        Spacer(GlanceModifier.height(6.dp))
        if (shown.isEmpty()) {
            Text(context.getString(R.string.ticker_empty), style = TextStyle(color = WidgetColors.muted, fontSize = 13.sp))
        }
        shown.forEach { token ->
            val quote = quotes[token.symbol]
            Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(token.symbol, style = TextStyle(color = WidgetColors.text, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    Format.price(quote?.price, compact = true),
                    style = TextStyle(color = WidgetColors.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    Format.arrowPercent(quote?.change24h, 1),
                    style = TextStyle(color = WidgetColors.trend(quote?.change24h), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

class WatchlistWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WatchlistWidget()
}

// Single coin widget: one coin, large. Tap the coin name to switch to the next one.

private val CoinIndexKey = intPreferencesKey("coin_index")

class NextCoinCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, glanceId) { prefs -> prefs[CoinIndexKey] = (prefs[CoinIndexKey] ?: 0) + 1 }
        CoinWidget().update(context, glanceId)
    }
}

class CoinWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(180.dp, 110.dp)))
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry = context.entryPoint()
        provideContent {
            val tokens by entry.watchlist().tokens.collectAsState(initial = emptyList())
            val quotes by entry.quotes().quotes.collectAsState(initial = emptyMap())
            CoinContent(tokens, quotes, currentState<Preferences>()[CoinIndexKey] ?: 0)
        }
    }
}

@Composable
private fun CoinContent(tokens: List<Token>, quotes: Map<String, Quote>, index: Int) {
    val ordered = tokens.filter { it.pinned } + tokens.filterNot { it.pinned }
    val token = ordered.getOrNull(Math.floorMod(index, ordered.size.coerceAtLeast(1)))
    val quote = token?.let { quotes[it.symbol] }
    val wide = LocalSize.current.width >= 180.dp
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(WidgetColors.background).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Row(
            GlanceModifier.fillMaxWidth().clickable(actionRunCallback<NextCoinCallback>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(token?.symbol ?: "—", style = TextStyle(color = WidgetColors.text, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(4.dp))
            Text("›", style = TextStyle(color = WidgetColors.muted, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.defaultWeight())
            if (wide) Text(time(quote?.updatedAt), style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp))
        }
        if (wide && token != null) {
            Text(token.name, style = TextStyle(color = WidgetColors.muted, fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            Format.price(quote?.price, compact = !wide),
            style = TextStyle(color = WidgetColors.text, fontSize = if (wide) 24.sp else 19.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(
            Format.arrowPercent(quote?.change24h),
            style = TextStyle(color = WidgetColors.trend(quote?.change24h), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        )
    }
}

class CoinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoinWidget()
}

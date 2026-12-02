package app.coinpulse.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import app.coinpulse.R
import app.coinpulse.core.Format
import app.coinpulse.data.model.AppSettings
import app.coinpulse.data.model.Quote
import app.coinpulse.data.model.Token
import app.coinpulse.data.repository.QuoteRepository
import app.coinpulse.data.repository.SettingsRepository
import app.coinpulse.data.repository.WatchlistRepository
import app.coinpulse.domain.AlertKind
import app.coinpulse.domain.AlertNotifier
import app.coinpulse.domain.FiredAlert
import app.coinpulse.domain.PriceAlert
import app.coinpulse.domain.Repeat
import app.coinpulse.domain.Signal
import app.coinpulse.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/**
 * All CoinPulse notifications.
 *
 * Each alert type has its own channel, sound and heartbeat vibration, so users can tell "up" from
 * "down" without looking. Android locks a channel's sound once it's created, so channel ids carry
 * a version: bump it whenever the sounds change.
 */
class AndroidAlertNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val watchlist: WatchlistRepository,
    private val quotes: QuoteRepository,
    private val settings: SettingsRepository
) : AlertNotifier {

    override fun notifyFired(fired: FiredAlert, change24h: Double?) {
        val alert = fired.alert
        val window = Format.window(alert.windowMinutes)
        val title = when (fired.signal) {
            Signal.UP -> context.getString(R.string.notif_rose_above, alert.symbol, Format.price(alert.target))
            Signal.DOWN -> context.getString(R.string.notif_fell_below, alert.symbol, Format.price(alert.target))
            Signal.BIG_UP -> context.getString(R.string.notif_big_up, alert.symbol, movePercent(fired), window)
            Signal.BIG_DOWN -> context.getString(R.string.notif_big_down, alert.symbol, movePercent(fired), window)
        }
        val text = buildList {
            add(context.getString(R.string.notif_now, Format.price(fired.price)))
            change24h?.let { add(context.getString(R.string.notif_change_24h, Format.arrowPercent(it))) }
            if (alert.repeat == Repeat.ONCE) add(context.getString(R.string.notif_alert_done))
        }.joinToString(" · ")
        val rising = fired.signal == Signal.UP || fired.signal == Signal.BIG_UP

        val notification = NotificationCompat.Builder(context, channelFor(fired.signal))
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setColor(ContextCompat.getColor(context, if (rising) R.color.up else R.color.down))
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(GROUP_ALERTS)
            .setAutoCancel(true)
            .setContentIntent(openApp(alert.id.hashCode()))
            .build()
        post(ALERT_ID_BASE + (alert.id.hashCode() and ID_MASK), notification)
    }

    private fun movePercent(fired: FiredAlert) = String.format(java.util.Locale.US, "%.1f%%", abs(fired.movePercent ?: 0.0))

    override suspend fun showTicker(live: Boolean) {
        post(TICKER_ID, tickerNotification(live))
    }

    override fun hideTicker() {
        NotificationManagerCompat.from(context).cancel(TICKER_ID)
    }

    /** Lock screen and status bar notification with pinned prices. Also the Live alerts service's notification. */
    suspend fun tickerNotification(live: Boolean): Notification {
        val tokens = featured(watchlist.tokens.first())
        val saved = quotes.quotes.first()
        return buildTicker(tokens, saved, settings.settings.first(), live)
    }

    /** Quick placeholder for starting the foreground service before prices are loaded. */
    fun startingNotification(): Notification = NotificationCompat.Builder(context, CHANNEL_TICKER)
        .setSmallIcon(R.drawable.ic_stat_pulse)
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(context.getString(R.string.ticker_live_on))
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(openApp())
        .build()

    private fun buildTicker(tokens: List<Token>, saved: Map<String, Quote>, settings: AppSettings, live: Boolean): Notification {
        val lines = tokens.map { t ->
            val q = saved[t.symbol]
            if (q == null) t.symbol else "${t.symbol}  ${Format.price(q.price, compact = true)}  ${Format.arrowPercent(q.change24h, 1)}"
        }
        val first = tokens.firstOrNull()?.let { saved[it.symbol] }
        val icon = if (settings.statusBarPrice && first != null) {
            IconCompat.createWithBitmap(statusBitmap(Format.tiny(first.price)))
        } else {
            IconCompat.createWithResource(context, R.drawable.ic_stat_pulse)
        }
        val style = NotificationCompat.InboxStyle().also { s -> lines.forEach { s.addLine(it) } }
        if (live) style.setSummaryText(context.getString(R.string.ticker_live_on))
        val updatedAt = saved.values.maxOfOrNull { it.updatedAt } ?: System.currentTimeMillis()

        return NotificationCompat.Builder(context, CHANNEL_TICKER)
            .setSmallIcon(icon)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .setContentTitle(lines.firstOrNull() ?: context.getString(R.string.app_name))
            .setContentText(lines.drop(1).joinToString("  ·  ").ifEmpty { context.getString(R.string.ticker_empty) })
            .setStyle(style)
            .setWhen(updatedAt)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .build()
    }

    /** Sends a sample alert so the user can hear and feel each type. */
    fun sendTest(signal: Signal) {
        val now = System.currentTimeMillis()
        fun sample(symbol: String, kind: AlertKind, target: Double) =
            PriceAlert(id = "test-$signal", symbol = symbol, kind = kind, target = target, repeat = Repeat.EVERY_TIME, createdAt = now)
        val fired = when (signal) {
            Signal.UP -> FiredAlert(sample("BTC", AlertKind.ABOVE, SAMPLE_BTC_TARGET), signal, SAMPLE_BTC_PRICE)

            Signal.DOWN -> FiredAlert(sample("ETH", AlertKind.BELOW, SAMPLE_ETH_TARGET), signal, SAMPLE_ETH_PRICE)

            Signal.BIG_UP, Signal.BIG_DOWN ->
                FiredAlert(sample("SOL", AlertKind.MOVE, SAMPLE_MOVE), signal, SAMPLE_SOL_PRICE, SAMPLE_MOVE_ACTUAL)
        }
        notifyFired(fired, null)
    }

    private fun featured(tokens: List<Token>) = tokens.filter { it.pinned }.ifEmpty { tokens }.take(TICKER_LINES)

    private fun channelFor(signal: Signal) = when (signal) {
        Signal.UP -> CHANNEL_UP
        Signal.DOWN -> CHANNEL_DOWN
        Signal.BIG_UP, Signal.BIG_DOWN -> CHANNEL_BIG
    }

    private fun openApp(requestCode: Int = 0): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun post(id: Int, notification: Notification) {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (@Suppress("SwallowedException") e: SecurityException) {
            // Permission revoked between the check and the call; nothing to show.
        }
    }

    /**
     * Draws a short price ("60.1K") as a status bar icon. Android tints small icons using only the
     * alpha channel, so the text is solid white on transparent.
     */
    private fun statusBitmap(text: String): Bitmap {
        val bitmap = createBitmap(ICON_PX, ICON_PX)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = ICON_TEXT_MAX
        }
        while (paint.measureText(text) > ICON_PX - ICON_PADDING && paint.textSize > ICON_TEXT_MIN) paint.textSize -= 2f
        val y = ICON_PX / 2f - (paint.descent() + paint.ascent()) / 2f
        Canvas(bitmap).drawText(text, ICON_PX / 2f, y, paint)
        return bitmap
    }

    companion object {
        const val CHANNEL_UP = "alert_up_v1"
        const val CHANNEL_DOWN = "alert_down_v1"
        const val CHANNEL_BIG = "alert_big_v1"
        const val CHANNEL_TICKER = "ticker_v1"
        const val TICKER_ID = 1

        private const val GROUP_ALERTS = "price_alerts"
        private const val ALERT_ID_BASE = 1000
        private const val ID_MASK = 0xFFFF
        private const val TICKER_LINES = 5
        private const val ICON_PX = 96
        private const val ICON_PADDING = 4
        private const val ICON_TEXT_MAX = 64f
        private const val ICON_TEXT_MIN = 20f
        private const val SAMPLE_BTC_TARGET = 65_000.0
        private const val SAMPLE_BTC_PRICE = 65_012.0
        private const val SAMPLE_ETH_TARGET = 1_500.0
        private const val SAMPLE_ETH_PRICE = 1_498.6
        private const val SAMPLE_SOL_PRICE = 77.2
        private const val SAMPLE_MOVE = 5.0
        private const val SAMPLE_MOVE_ACTUAL = 6.3

        /** "ba-DUM": two quick beats, the second stronger. Pattern = off/on pairs in ms. */
        val VIBRATION_UP = longArrayOf(0, 55, 110, 120)

        /** "DUM… ba": a long beat fading into a short one. */
        val VIBRATION_DOWN = longArrayOf(0, 260, 140, 60)

        /** Racing heart: three fast beats and a long one. */
        val VIBRATION_BIG = longArrayOf(0, 50, 70, 50, 70, 50, 90, 240)

        fun canNotify(context: Context): Boolean {
            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        fun createChannels(context: Context) {
            val audio = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            fun alertChannel(id: String, name: Int, description: Int, sound: Int, vibration: LongArray) =
                NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_HIGH).apply {
                    this.description = context.getString(description)
                    setSound("android.resource://${context.packageName}/$sound".toUri(), audio)
                    enableVibration(true)
                    vibrationPattern = vibration
                    enableLights(true)
                    lightColor = ContextCompat.getColor(context, R.color.accent)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }

            val ticker = NotificationChannel(CHANNEL_TICKER, context.getString(R.string.channel_ticker), NotificationManager.IMPORTANCE_LOW)
                .apply {
                    description = context.getString(R.string.channel_ticker_desc)
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }

            context.getSystemService(NotificationManager::class.java).createNotificationChannels(
                listOf(
                    alertChannel(CHANNEL_UP, R.string.channel_up, R.string.channel_up_desc, R.raw.pulse_up, VIBRATION_UP),
                    alertChannel(CHANNEL_DOWN, R.string.channel_down, R.string.channel_down_desc, R.raw.pulse_down, VIBRATION_DOWN),
                    alertChannel(CHANNEL_BIG, R.string.channel_big, R.string.channel_big_desc, R.raw.pulse_big, VIBRATION_BIG),
                    ticker
                )
            )
        }
    }
}

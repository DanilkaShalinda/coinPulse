package app.coinpulse.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

/** Price and number formatting, matching the macOS app. Prices are USDT and shown as USD. */
object Format {
    private const val SIGNIFICANT_DIGITS = 4
    private const val COMPACT_THRESHOLD = 10_000.0
    private val units = listOf(1e12 to "T", 1e9 to "B", 1e6 to "M", 1e3 to "K")

    private fun usd(): NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

    fun price(value: Double?, compact: Boolean = false): String {
        if (value == null) return "—"
        val a = abs(value)
        val f = usd()
        when {
            a > 0 && a < 1 -> {
                // 2–4 significant digits for small prices, e.g. $0.05937
                val digits = (SIGNIFICANT_DIGITS - 1 - floor(log10(a)).toInt()).coerceIn(2, 10)
                f.minimumFractionDigits = 2
                f.maximumFractionDigits = digits
            }

            a >= COMPACT_THRESHOLD && compact -> f.maximumFractionDigits = 0

            else -> {
                f.minimumFractionDigits = 2
                f.maximumFractionDigits = 2
            }
        }
        return f.format(value)
    }

    fun large(value: Double?): String {
        if (value == null) return "—"
        for ((size, suffix) in units) {
            if (abs(value) >= size) return "$" + String.format(Locale.US, "%.2f", value / size) + suffix
        }
        return price(value)
    }

    fun percent(value: Double?): String =
        if (value == null) "—" else String.format(Locale.US, "%s%.2f%%", if (value >= 0) "+" else "", value)

    fun arrowPercent(value: Double?, decimals: Int = 2): String =
        if (value == null) "—" else (if (value >= 0) "▲" else "▼") + String.format(Locale.US, "%.${decimals}f%%", abs(value))

    /** Number for a percentage threshold without trailing zeros: 5.0 -> "5", 2.5 -> "2.5". */
    fun plain(value: Double): String =
        if (value == floor(value)) value.toLong().toString() else String.format(Locale.US, "%.1f", value)

    /** Very short price for the status bar icon: 60.1K, 1674, 72.7, .059 */
    @Suppress("MagicNumber")
    fun tiny(value: Double): String {
        val a = abs(value)
        return when {
            a >= 100_000 -> String.format(Locale.US, "%.0fK", value / 1000)
            a >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1000)
            a >= 100 -> String.format(Locale.US, "%.0f", value)
            a >= 1 -> String.format(Locale.US, "%.1f", value)
            else -> price(value).removePrefix("$0").removePrefix("$").take(5)
        }
    }

    /** "15m", "1h", "4h" */
    fun window(minutes: Int): String = if (minutes % 60 == 0) "${minutes / 60}h" else "${minutes}m"
}

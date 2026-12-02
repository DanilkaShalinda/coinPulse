package app.coinpulse.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** CoinPulse colors, matching the macOS app. */
object CoinPulseColors {
    val Background = Color(0xFF0E0E13)
    val Surface = Color(0xFF17171E)
    val Card = Color(0xFF1F1F27)
    val Text = Color(0xFFF2F2F5)
    val Muted = Color(0xFF8E8E99)
    val Up = Color(0xFF29C778)
    val Down = Color(0xFFF2545E)
    val Accent = Color(0xFF7B61FF)
    val AccentEnd = Color(0xFF9E55FA)
    val GlyphStart = Color(0xFF5C6BFF)
    val Orange = Color(0xFFFF9F0A)
    val AccentLight = Color(0xFF9E8CFF)
    val WidgetBackground = Color(0xFF15151C)
    val Subtle = Color(0x0DFFFFFF)
    val SubtleStrong = Color(0x17FFFFFF)

    fun trend(value: Double?): Color = when {
        value == null || value == 0.0 -> Muted
        value > 0 -> Up
        else -> Down
    }
}

private val DarkColors = darkColorScheme(
    primary = CoinPulseColors.Accent,
    onPrimary = Color.White,
    secondary = CoinPulseColors.AccentEnd,
    background = CoinPulseColors.Background,
    onBackground = CoinPulseColors.Text,
    surface = CoinPulseColors.Surface,
    onSurface = CoinPulseColors.Text,
    surfaceVariant = CoinPulseColors.Card,
    onSurfaceVariant = CoinPulseColors.Muted,
    surfaceContainer = CoinPulseColors.Surface,
    surfaceContainerLow = CoinPulseColors.Surface,
    surfaceContainerHigh = CoinPulseColors.Card,
    surfaceContainerHighest = CoinPulseColors.Card,
    secondaryContainer = Color(0xFF2E2650),
    onSecondaryContainer = Color.White,
    outline = Color(0x33FFFFFF),
    outlineVariant = Color(0x14FFFFFF),
    error = CoinPulseColors.Down
)

/** The app is dark-only by design, like a trading terminal. */
@Composable
fun CoinPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}

package app.coinpulse.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.coinpulse.R
import app.coinpulse.ui.theme.CoinPulseColors
import app.coinpulse.ui.theme.CoinPulseTheme
import coil3.compose.AsyncImage
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/** The CoinPulse glyph: purple gradient tile with a pulse line. */
@Composable
fun AppGlyph(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(CoinPulseColors.GlyphStart, CoinPulseColors.AccentEnd))),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size * 0.62f)) {
            val w = this.size.width
            val h = this.size.height
            val pulse = Path().apply {
                moveTo(0f, h * 0.55f)
                lineTo(w * 0.28f, h * 0.55f)
                lineTo(w * 0.38f, h * 0.25f)
                lineTo(w * 0.52f, h * 0.85f)
                lineTo(w * 0.64f, h * 0.1f)
                lineTo(w * 0.74f, h * 0.55f)
                lineTo(w, h * 0.55f)
            }
            drawPath(pulse, Color.White, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun LiveBadge(connected: Boolean, modifier: Modifier = Modifier) {
    val color = if (connected) CoinPulseColors.Up else CoinPulseColors.Orange
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1400), RepeatMode.Restart),
        label = "pulseScale"
    )
    Row(
        modifier.clip(CircleShape).background(color.copy(alpha = 0.13f)).padding(start = 5.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.size(10.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(10.dp).scale(pulse).clip(CircleShape).background(color.copy(alpha = 0.35f * (1 - pulse) + 0.05f)))
            Box(Modifier.size(5.dp).clip(CircleShape).background(color))
        }
        Text(
            stringResource(if (connected) R.string.status_live else R.string.status_connecting),
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Token logo with the first letter underneath as a fallback while loading or if it fails. */
@Composable
fun CoinIcon(url: String?, symbol: String, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size).clip(CircleShape).background(CoinPulseColors.Subtle), contentAlignment = Alignment.Center) {
        Text(symbol.take(1), color = CoinPulseColors.Muted, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp)
        if (url != null) AsyncImage(model = url, contentDescription = null, modifier = Modifier.size(size))
    }
}

@Composable
fun ChangePill(value: Double?, modifier: Modifier = Modifier, large: Boolean = false) {
    val color = CoinPulseColors.trend(value)
    val text = when {
        value == null -> "—"
        value > 0 -> "↗ " + String.format(Locale.US, "%.2f%%", value)
        value < 0 -> "↘ " + String.format(Locale.US, "%.2f%%", abs(value))
        else -> "0.00%"
    }
    Text(
        text = text,
        color = color,
        fontSize = if (large) 14.sp else 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(CircleShape).background(color.copy(alpha = 0.15f))
            .padding(horizontal = if (large) 10.dp else 7.dp, vertical = if (large) 4.dp else 2.dp)
    )
}

/** Marks tokens priced from Binance perpetual futures (not listed on spot). */
@Composable
fun PerpBadge(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.badge_perp),
        color = CoinPulseColors.Orange,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.clip(CircleShape).background(CoinPulseColors.Orange.copy(alpha = 0.15f))
            .padding(horizontal = 5.dp, vertical = 1.dp)
    )
}

@Composable
fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier, strokeWidth: Dp = 1.5.dp) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (values.size < 2) {
            drawLine(CoinPulseColors.Muted.copy(alpha = 0.3f), Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1.dp.toPx())
            return@Canvas
        }
        val lo = values.min()
        val hi = values.max()
        val range = max(hi - lo, abs(hi) * 0.0005).takeIf { it > 0 } ?: 1.0
        val points = values.mapIndexed { i, v ->
            Offset(w * i / (values.size - 1), (h * (1 - (v - lo) / range) * 0.9 + h * 0.05).toFloat())
        }
        val line = Path().apply {
            moveTo(points[0].x, points[0].y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent)))
        drawPath(line, color, style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun StatCell(label: String, value: String, modifier: Modifier = Modifier, color: Color = CoinPulseColors.Text) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(CoinPulseColors.Subtle).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            label.uppercase(LocalConfiguration.current.locales[0]),
            color = CoinPulseColors.Muted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = CoinPulseColors.Text)
        Text(
            body,
            color = CoinPulseColors.Muted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Preview
@Composable
private fun ComponentsPreview() {
    CoinPulseTheme {
        Column(Modifier.background(CoinPulseColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppGlyph()
            LiveBadge(connected = true)
            ChangePill(2.31)
            ChangePill(-1.07)
            PerpBadge()
            Sparkline(listOf(1.0, 1.2, 1.1, 1.4, 1.35, 1.6), CoinPulseColors.Up, Modifier.size(80.dp, 28.dp))
        }
    }
}

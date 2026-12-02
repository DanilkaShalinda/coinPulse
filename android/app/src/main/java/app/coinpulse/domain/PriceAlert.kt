package app.coinpulse.domain

enum class AlertKind {
    /** Price rises to or above [PriceAlert.target]. */
    ABOVE,

    /** Price falls to or below [PriceAlert.target]. */
    BELOW,

    /** Price moves at least [PriceAlert.target] percent, either way, within [PriceAlert.windowMinutes]. */
    MOVE
}

enum class Repeat { ONCE, EVERY_TIME }

data class PriceAlert(
    val id: String,
    val symbol: String,
    val kind: AlertKind,
    /** A price for ABOVE / BELOW, a percentage for MOVE. */
    val target: Double,
    val windowMinutes: Int = DEFAULT_WINDOW_MINUTES,
    val repeat: Repeat = Repeat.ONCE,
    val enabled: Boolean = true,
    /** False right after firing, until the price moves back far enough (see [AlertEngine]). */
    val armed: Boolean = true,
    val createdAt: Long,
    val lastFiredAt: Long? = null,
    val firedCount: Int = 0
) {
    companion object {
        const val DEFAULT_WINDOW_MINUTES = 60
    }
}

/** Which sound and vibration an alert uses. */
enum class Signal { UP, DOWN, BIG_UP, BIG_DOWN }

data class FiredAlert(val alert: PriceAlert, val signal: Signal, val price: Double, val movePercent: Double? = null)

/**
 * What a check saw for one alert since it was last checked.
 * [high] and [low] come from 1-minute candles, so a quick spike between two checks still counts.
 * [windowOpen] is the price [PriceAlert.windowMinutes] ago (MOVE alerts only).
 */
data class Observation(val price: Double, val high: Double, val low: Double, val windowOpen: Double? = null)

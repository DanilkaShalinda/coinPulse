package app.coinpulse.domain

import kotlin.math.abs

/** Pure alert rules: decides whether an alert fires and when it re-arms. */
object AlertEngine {
    /** An "every time" price alert re-arms only after the price moves back 0.5% past the line. */
    const val REARM_GAP = 0.005

    /** A big-move alert re-arms once the move has calmed down to this fraction of its threshold. */
    const val MOVE_REARM_FRACTION = 0.5

    fun evaluate(alert: PriceAlert, obs: Observation, now: Long): Pair<PriceAlert, FiredAlert?> {
        if (!alert.enabled) return alert to null
        return when (alert.kind) {
            AlertKind.ABOVE -> evaluateAbove(alert, obs, now)
            AlertKind.BELOW -> evaluateBelow(alert, obs, now)
            AlertKind.MOVE -> evaluateMove(alert, obs, now)
        }
    }

    private fun evaluateAbove(alert: PriceAlert, obs: Observation, now: Long): Pair<PriceAlert, FiredAlert?> = when {
        alert.armed && obs.high >= alert.target -> fire(alert, Signal.UP, obs.price, null, now)
        !alert.armed && obs.price <= alert.target * (1 - REARM_GAP) -> alert.copy(armed = true) to null
        else -> alert to null
    }

    private fun evaluateBelow(alert: PriceAlert, obs: Observation, now: Long): Pair<PriceAlert, FiredAlert?> = when {
        alert.armed && obs.low <= alert.target -> fire(alert, Signal.DOWN, obs.price, null, now)
        !alert.armed && obs.price >= alert.target * (1 + REARM_GAP) -> alert.copy(armed = true) to null
        else -> alert to null
    }

    private fun evaluateMove(alert: PriceAlert, obs: Observation, now: Long): Pair<PriceAlert, FiredAlert?> {
        val open = obs.windowOpen?.takeIf { it > 0 } ?: return alert to null
        val pct = (obs.price - open) / open * 100
        return when {
            alert.armed && abs(pct) >= alert.target ->
                fire(alert, if (pct > 0) Signal.BIG_UP else Signal.BIG_DOWN, obs.price, pct, now)

            !alert.armed && abs(pct) < alert.target * MOVE_REARM_FRACTION -> alert.copy(armed = true) to null

            else -> alert to null
        }
    }

    private fun fire(alert: PriceAlert, signal: Signal, price: Double, pct: Double?, now: Long): Pair<PriceAlert, FiredAlert> {
        val updated = alert.copy(
            armed = false,
            enabled = alert.repeat == Repeat.EVERY_TIME,
            lastFiredAt = now,
            firedCount = alert.firedCount + 1
        )
        return updated to FiredAlert(updated, signal, price, pct)
    }

    /** Direction for a price typed by the user: above or below the current price. */
    fun kindFor(target: Double, currentPrice: Double): AlertKind =
        if (target >= currentPrice) AlertKind.ABOVE else AlertKind.BELOW
}

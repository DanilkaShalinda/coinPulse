package app.coinpulse.domain

/** Shows alert and price notifications. Implemented with Android notifications. */
interface AlertNotifier {
    fun notifyFired(fired: FiredAlert, change24h: Double?)

    /** Posts or refreshes the lock screen / status bar price notification. */
    suspend fun showTicker(live: Boolean)

    fun hideTicker()
}

/** Refreshes home screen widgets. */
fun interface WidgetUpdater {
    suspend fun updateAll()
}

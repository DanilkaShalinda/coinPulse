package app.coinpulse.core

/** Current time in epoch milliseconds. Injected so time-dependent logic can be tested. */
fun interface Clock {
    fun now(): Long
}

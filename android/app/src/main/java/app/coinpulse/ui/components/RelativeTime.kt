package app.coinpulse.ui.components

import android.text.format.DateUtils

/** "just now", "5 minutes ago", localized by the system. */
object RelativeTime {
    fun format(time: Long, now: Long = System.currentTimeMillis()): String =
        DateUtils.getRelativeTimeSpanString(time, now, DateUtils.SECOND_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

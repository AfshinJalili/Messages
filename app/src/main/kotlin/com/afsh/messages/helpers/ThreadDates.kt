package com.afsh.messages.helpers

import java.util.Locale

object ThreadDates {
    /** A conversation's day pill: "11 September", with the year when it is not this year. */
    fun label(
        seconds: Int,
        calendar: CalendarSystem,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): String {
        val millis = seconds * 1000L
        return formatDate(if (sameYear(millis, now, calendar)) "d MMMM" else "d MMMM yyyy", millis, calendar, locale)
    }
}

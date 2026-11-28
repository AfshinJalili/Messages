package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.extensions.config

object ThreadDates {
    /** A conversation's day pill: "11 September", with the year when it is not this year, in the app's calendar. */
    fun label(context: Context, seconds: Int): String = label(seconds, context.config.calendarSystem)

    fun label(seconds: Int, calendar: CalendarSystem, now: Long = System.currentTimeMillis()): String {
        val millis = seconds * 1000L
        return formatDate(if (sameYear(millis, now, calendar)) "d MMMM" else "d MMMM yyyy", millis, calendar)
    }
}

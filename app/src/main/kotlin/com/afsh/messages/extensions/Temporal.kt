package com.afsh.messages.extensions

import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.formatDate
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.Temporal

/** A vCard date (a birthday, an anniversary) written with a date [pattern] in [calendar], read as a day in this zone. */
fun Temporal.formatDate(pattern: String, calendar: CalendarSystem): String =
    formatDate(pattern, LocalDate.from(this).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), calendar)

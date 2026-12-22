package com.afsh.messages.helpers

import androidx.annotation.StringRes
import com.afsh.messages.R
import java.util.Calendar

private const val EIGHT = 8
private const val MORNING_HOUR = 8

/** How long a conversation stays quiet. */
enum class MuteDuration(@StringRes val label: Int) {
    HOUR(R.string.mute_hour),
    EIGHT_HOURS(R.string.mute_eight_hours),
    TOMORROW(R.string.mute_tomorrow),
    ALWAYS(R.string.mute_always),
    ;

    /** When alerts come back, or null for never. */
    fun until(now: Long): Long? = Calendar.getInstance().run {
        timeInMillis = now
        when (this@MuteDuration) {
            HOUR -> add(Calendar.HOUR_OF_DAY, 1)
            EIGHT_HOURS -> add(Calendar.HOUR_OF_DAY, EIGHT)
            TOMORROW -> {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, MORNING_HOUR)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            ALWAYS -> return null
        }
        timeInMillis
    }
}

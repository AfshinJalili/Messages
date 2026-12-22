package com.afsh.messages.models

import androidx.room.ColumnInfo

/** How many of one thread's cached messages the user sent. */
data class ThreadSentCount(
    @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "sent_count") val sentCount: Int,
)

package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.deleteMessage
import com.afsh.messages.extensions.extractOtpCode
import com.afsh.messages.extensions.getMessagesDB
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.models.Message
import com.afsh.messages.models.RecycleBinMessage
import java.util.concurrent.TimeUnit

/** Clears one-time codes a day after they came: by then they open nothing and only bury real messages. */
class CodeCleanup(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val config = context.config

    /** Blocking. Codes older than a day, from services and unsaved numbers; starred ones and saved contacts' stay. */
    fun oldCodes(): List<Message> {
        val before = TimeUnit.MILLISECONDS.toSeconds(clock()).toInt() - DAY_SECONDS
        val personal = context.conversationsDB.getAll()
            .filter { it.category() == InboxFilter.PERSONAL }.mapTo(HashSet()) { it.threadId }
        val found = ArrayList<Message>()
        val dao = context.messagesDB
        var cursorDate = Int.MAX_VALUE
        var cursorId = Long.MAX_VALUE
        var page = dao.getReceivedTextsBeforePage(before, cursorDate, cursorId, PAGE_SIZE)
        while (page.isNotEmpty()) {
            page.forEach { message ->
                if (message.threadId !in personal &&
                    !config.isMessageStarred(message.id, message.isMMS) &&
                    message.body.extractOtpCode() != null
                ) {
                    found += message
                }
            }
            if (page.size < PAGE_SIZE) break
            val last = page.last()
            cursorDate = last.date
            cursorId = last.id
            page = dao.getReceivedTextsBeforePage(before, cursorDate, cursorId, PAGE_SIZE)
        }
        return found
    }

    /** Blocking. Moves the old codes to the recycle bin, or deletes them when the bin is off. Returns how many. */
    fun clear(): Int {
        val codes = oldCodes()
        if (codes.isNotEmpty()) {
            if (config.useRecycleBin) {
                val now = clock()
                val database = context.getMessagesDB()
                database.runInTransaction {
                    codes.chunked(PAGE_SIZE).forEach { batch ->
                        database.MessagesDao().insertRecycleBinEntries(
                            batch.map { RecycleBinMessage(it.id, it.isMMS, now) },
                        )
                    }
                }
            } else {
                codes.forEach { context.deleteMessage(it.id, it.isMMS) }
            }
            ConversationPreview.refresh(context, codes.map { it.threadId }.distinct())
        }
        config.lastCodeCleanup = clock()
        return codes.size
    }

    /** Blocking. [clear], when it is on and an hour has passed since the last time. */
    fun clearIfDue() {
        if (config.deleteOldCodes && clock() - config.lastCodeCleanup > TimeUnit.HOURS.toMillis(1)) clear()
    }

    private companion object {
        const val DAY_SECONDS = 24 * 60 * 60
        const val PAGE_SIZE = 200
    }
}

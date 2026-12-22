package com.afsh.messages.helpers

import android.content.Context
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.deleteMessage
import com.afsh.messages.extensions.extractOtpCode
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.models.Message
import java.util.concurrent.TimeUnit

/** Clears one-time codes a day after they came: by then they open nothing and only bury real messages. */
class CodeCleanup(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val config = context.config

    /** Blocking. Codes older than a day, from services and unsaved numbers; starred ones and saved contacts' stay. */
    fun oldCodes(): List<Message> {
        val before = TimeUnit.MILLISECONDS.toSeconds(clock()).toInt() - DAY_SECONDS
        val personal = context.conversationsDB.getAll()
            .filter { it.category() == InboxFilter.PERSONAL }.mapTo(HashSet()) { it.threadId }
        return context.messagesDB.getReceivedTextsBefore(before)
            .filter { it.threadId !in personal && !config.isMessageStarred(it.id, it.isMMS) }
            .filter { it.body.extractOtpCode() != null }
    }

    /** Blocking. Moves the old codes to the recycle bin, or deletes them when the bin is off. Returns how many. */
    fun clear(): Int {
        val codes = oldCodes()
        val bin = RecycleBinRepository.from(context)
        codes.forEach {
            if (config.useRecycleBin) bin.moveToRecycleBin(it.id, it.isMMS) else context.deleteMessage(it.id, it.isMMS)
        }
        codes.map { it.threadId }.distinct().forEach { ConversationPreview.refresh(context, it) }
        config.lastCodeCleanup = clock()
        return codes.size
    }

    /** Blocking. [clear], when it is on and an hour has passed since the last time. */
    fun clearIfDue() {
        if (config.deleteOldCodes && clock() - config.lastCodeCleanup > TimeUnit.HOURS.toMillis(1)) clear()
    }

    private companion object {
        const val DAY_SECONDS = 24 * 60 * 60
    }
}

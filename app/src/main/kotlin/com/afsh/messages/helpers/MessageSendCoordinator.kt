package com.afsh.messages.helpers

import android.app.AlarmManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.Telephony.Sms.MESSAGE_TYPE_QUEUED
import android.provider.Telephony.Sms.STATUS_NONE
import android.telephony.SmsManager
import androidx.documentfile.provider.DocumentFile
import com.afsh.commons.extensions.getFilenameFromPath
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.commons.helpers.isSPlus
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.copy
import com.afsh.messages.extensions.filterNotInByKey
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.removeDiacriticsIfNeeded
import com.afsh.messages.extensions.shouldUnarchive
import com.afsh.messages.messaging.ScheduledMessageSender
import com.afsh.messages.messaging.cancelScheduleSendPendingIntent
import com.afsh.messages.messaging.isLongMmsMessage
import com.afsh.messages.messaging.scheduleMessage
import com.afsh.messages.messaging.sendMessageCompat
import com.afsh.messages.models.Attachment
import com.afsh.messages.models.AttachmentSelection
import com.afsh.messages.models.Conversation
import com.afsh.messages.models.Message
import com.afsh.messages.models.MessageAttachment

/**
 * Owns sending from a conversation: sending now, scheduling with exact alarms, editing and sending a
 * scheduled message, retrying a failed one, and saving a message's attachments to files.
 *
 * Who the message goes to comes from [people]. What only the conversation screen knows (its thread, its
 * loaded messages, its composer) and what it shows goes through [host]; the transport, alarms and Room
 * go through [platform]. Calls start on the main thread; work that reads or writes storage runs on
 * [background], and [Host] calls made from there say so.
 */
class MessageSendCoordinator(
    private val platform: Platform,
    private val people: ParticipantResolver,
    private val host: Host,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> Long = { generateRandomId() },
    private val background: (() -> Unit) -> Unit = { ensureBackgroundThread(it) },
    private val onMain: (() -> Unit) -> Unit = { it() },
) {

    /** The SMS/MMS transport, alarms and storage. Blocking. */
    interface Platform {
        val useSimpleCharacters: Boolean
        val sendGroupAsMms: Boolean
        /** Whether [text] is long enough that the settings send it as MMS. */
        fun isLongMms(text: String): Boolean
        fun defaultSmsSubscriptionId(): Int
        fun transmit(text: String, addresses: List<String>, subscriptionId: Int, attachments: List<Attachment>, resend: Message?, forceMms: Boolean)
        /** The provider's newest [limit] messages of [threadId]. */
        fun latestMessages(threadId: Long, limit: Int): List<Message>
        /** Always true before Android 12. */
        fun canScheduleExactAlarms(): Boolean
        /** Sets the exact alarm that sends [message]; it replaces any alarm for the same id. */
        fun setAlarm(message: Message)
        /** How often scheduled message [messageId] goes again. */
        fun setRepeat(messageId: Long, repeat: ScheduleRepeat)
        /**
         * Cancels scheduled message [messageId]'s alarm and sends it now, on [subscriptionId] or its own SIM (see
         * [com.afsh.messages.messaging.ScheduledMessageSender.send]). True when it went.
         */
        fun sendScheduled(messageId: Long, subscriptionId: Int?): Boolean
        fun sendScheduledOutcome(messageId: Long, subscriptionId: Int?): ScheduledMessageSender.SendOutcome =
            if (sendScheduled(messageId, subscriptionId)) {
                ScheduledMessageSender.SendOutcome.SENT
            } else {
                ScheduledMessageSender.SendOutcome.FAILED
            }
        /** Stores temporary conversation [threadId] for the first scheduled [message] (see [ConversationRepository.createScheduledConversation]). */
        fun createScheduledConversation(message: Message, threadId: Long, cached: Conversation?)
        /** Shows a just-scheduled [snippet] on [threadId], dated now (see [ConversationRepository.bumpAfterScheduling]). */
        fun bumpAfterScheduling(threadId: Long, snippet: String)
        /** [threadId] shows [new] when it still shows [old] (see [ConversationRepository.replaceSnippet]). */
        fun replaceSnippet(threadId: Long, old: String, new: String)
        /** Stores [message] in Room and updates the inbox: preview, outgoing bump, unarchive and the change event. */
        fun persist(message: Message)
        fun persist(message: Message, publishReconcile: Boolean) = persist(message)
        /** Copies [attachments] into the file or folder at [destination]. False when the folder cannot be opened. */
        fun writeAttachments(attachments: List<Attachment>, destination: Uri): Boolean
    }

    /** The conversation screen, as sending needs it. */
    interface Host {
        val threadId: Long
        val conversation: Conversation?
        /** The loaded messages. Read on the background thread. */
        fun loaded(): List<Message>
        /** The conversation moved to [threadId], as a first scheduled message makes a temporary thread. Background thread. */
        fun moveToThread(threadId: Long)
        /** [message] was stored: show it at the bottom of the timeline. Background thread. */
        fun showStored(message: Message)
        /** Reload the thread from the provider. Background thread. */
        fun reload()
        /** A message went: clear the composer. Main thread. */
        fun sent()
        /** A message was scheduled: clear the composer and its send time. Background thread. */
        fun scheduled()
        /** A Retry could not send: [message] gets its Retry back. Any thread. */
        fun retryFailed(message: Message)
        /** The time picked is not in the future; [retryMillis] reopens the time picker at it, when not null. */
        fun timeInPast(retryMillis: Long?)
        /** Android 12+ without the exact alarm permission: ask for it. */
        fun askForExactAlarms()
        /** Background thread. */
        fun attachmentsSaved()
        /** Any thread. */
        fun failed(error: Exception)
        /** Any thread. [message] is null when the error has none. */
        fun failed(message: String?)
    }

    sealed interface SaveRequest {
        /** One attachment: the person picks a file of [mimetype], suggested as [title]. */
        data class File(val mimetype: String, val title: String) : SaveRequest
        /** Several attachments: the person picks a folder. */
        data object Folder : SaveRequest
    }

    /** False from a send until the thread reloads; a stored message asks for that reload. */
    @Volatile
    private var refreshedSinceSent = false

    private var pendingAttachmentsToSave: List<Attachment>? = null

    /** A send has not been followed by a reload yet. */
    val needsRefresh: Boolean get() = !refreshedSinceSent

    /** The thread reloaded from the provider. */
    fun reloaded() {
        refreshedSinceSent = true
    }

    /** Whether [text] goes as MMS: with attachments, to a group with group MMS on, or when long. */
    fun isMms(text: String, hasAttachments: Boolean): Boolean {
        val isGroupMms = people.participants.size > 1 && platform.sendGroupAsMms
        return hasAttachments || isGroupMms || platform.isLongMms(text)
    }

    /** Sends the composer's [text] and [attachments] now, or at [scheduledMillis]. No [subscriptionId] means the system default. */
    fun send(
        text: String,
        attachments: List<AttachmentSelection>,
        subscriptionId: Int?,
        scheduledMillis: Long?,
        repeat: ScheduleRepeat = ScheduleRepeat.NEVER,
    ) {
        val body = text.removeDiacriticsIfNeeded(platform.useSimpleCharacters)
        val subscription = subscriptionId ?: platform.defaultSmsSubscriptionId()
        if (scheduledMillis != null) {
            sendScheduled(body, attachments, subscription, scheduledMillis, repeat)
        } else {
            sendNow(body, attachments.toAttachments(), subscription)
        }
    }

    private fun sendNow(text: String, attachments: List<Attachment>, subscriptionId: Int) {
        val addresses = people.addresses.toList()
        refreshedSinceSent = false
        background {
            try {
                platform.transmit(text, addresses, subscriptionId, attachments, resend = null, forceMms = false)
                storeSent(attachments.size)
                onMain { host.sent() }
            } catch (e: Exception) {
                host.failed(e)
            } catch (e: LinkageError) {
                host.failed(e.localizedMessage)
            } catch (e: OutOfMemoryError) {
                host.failed(e.localizedMessage)
            }
        }
    }

    private fun sendScheduled(
        text: String,
        selections: List<AttachmentSelection>,
        subscriptionId: Int,
        millis: Long,
        repeat: ScheduleRepeat,
    ) {
        if (millis < clock() + 1000L) {
            host.timeInPast(retryMillis = millis)
            return
        }
        if (!platform.canScheduleExactAlarms()) {
            host.askForExactAlarms()
            return
        }

        refreshedSinceSent = false
        background {
            try {
                val messageId = newId()
                val isFirst = host.loaded().isEmpty()
                val message = scheduledMessage(text, selections, subscriptionId, messageId, millis, isFirst)
                // Arm the alarm before mutating Room or prefs so a denied alarm leaves no orphan state.
                platform.setAlarm(message)
                if (isFirst) {
                    // A temporary thread until a real message is sent.
                    host.moveToThread(message.threadId)
                    platform.createScheduledConversation(message, message.threadId, host.conversation)
                }
                platform.bumpAfterScheduling(message.threadId, message.body)
                platform.setRepeat(messageId, repeat)
                store(message)
                host.scheduled()
            } catch (e: Exception) {
                host.failed(e.localizedMessage)
            }
        }
    }

    /** Saves a scheduled [message] with new [text], time [millis], which must be in the future, and [repeat]. */
    fun updateScheduled(message: Message, text: String, millis: Long, repeat: ScheduleRepeat = ScheduleRepeat.NEVER) {
        if (millis <= clock()) {
            host.timeInPast(retryMillis = null)
            return
        }
        if (!platform.canScheduleExactAlarms()) {
            host.askForExactAlarms()
            return
        }
        background {
            try {
                val updated = message.copy(
                    body = text,
                    date = (millis / 1000).toInt(),
                    attachment = message.attachment?.copy(text = text),
                    // A schedule whose send failed is queued again.
                    type = MESSAGE_TYPE_QUEUED,
                )
                // The alarm is keyed by the message id, so this replaces the old one; arm before mutating state.
                platform.setAlarm(updated)
                platform.setRepeat(message.id, repeat)
                store(updated)
                platform.replaceSnippet(host.threadId, old = message.body, new = text)
            } catch (e: Exception) {
                host.failed(e.localizedMessage)
            }
        }
    }

    /**
     * Send now, or Retry after its send failed: the scheduled [message] goes at once with its own text and
     * attachments, on [subscriptionId] or its own SIM; the composer is left alone. Its schedule goes only
     * once it is on the device, and what went is stored as a message sent now is. Otherwise it stays,
     * marked failed, and gets its Retry back.
     */
    fun sendScheduledNow(message: Message, subscriptionId: Int? = null) {
        refreshedSinceSent = false
        background {
            when (platform.sendScheduledOutcome(message.id, subscriptionId)) {
                ScheduledMessageSender.SendOutcome.SENT -> storeSent(message.attachment?.attachments.orEmpty().size)
                ScheduledMessageSender.SendOutcome.FAILED -> host.retryFailed(message)
                ScheduledMessageSender.SendOutcome.IN_FLIGHT -> Unit
            }
            host.reload()
        }
    }

    /** Sends a copy of each of [messages] here, in order, leaving the composer as it is. */
    fun forward(messages: List<Message>, subscriptionId: Int?) {
        val subscription = subscriptionId ?: platform.defaultSmsSubscriptionId()
        refreshedSinceSent = false
        background {
            try {
                messages.forEach { message ->
                    val body = message.body.removeDiacriticsIfNeeded(platform.useSimpleCharacters)
                    val attachments = message.attachment?.attachments.orEmpty()
                    platform.transmit(
                        body,
                        people.addresses,
                        subscription,
                        attachments,
                        resend = null,
                        forceMms = false,
                    )
                }
            } catch (e: Exception) {
                host.failed(e)
            }
            // What did go shows, even when a later one failed.
            storeSent(messages.sentParts())
        }
    }

    /** Retry: resends the failed [message] at once, leaving the composer as it is. */
    fun resend(message: Message, subscriptionId: Int?) {
        val subscription = subscriptionId ?: platform.defaultSmsSubscriptionId()
        val addresses = people.addresses.toList()
        refreshedSinceSent = false
        background {
            try {
                platform.transmit(
                    message.body, addresses, subscription, message.attachment?.attachments.orEmpty(), message,
                    // Today's settings must not turn a failed MMS into an SMS, which could not replace its row.
                    forceMms = message.isMMS,
                )
                host.reload()
            } catch (e: Exception) {
                host.retryFailed(message)
                host.failed(e)
            } catch (e: LinkageError) {
                host.retryFailed(message)
                host.failed(e.localizedMessage)
            } catch (e: OutOfMemoryError) {
                host.retryFailed(message)
                host.failed(e.localizedMessage)
            }
        }
    }

    /** Runs [action] when exact alarms may be set; otherwise asks for the permission. */
    fun whenExactAlarmsAllowed(action: () -> Unit) {
        if (platform.canScheduleExactAlarms()) action() else host.askForExactAlarms()
    }

    /** Keeps [attachments] for [saveTo] and says where the person picks to save them. Null for none. */
    fun saveAttachments(attachments: List<Attachment>): SaveRequest? {
        if (attachments.isEmpty()) return null
        pendingAttachmentsToSave = attachments
        return if (attachments.size == 1) {
            val attachment = attachments.first()
            val name = attachment.filename.ifBlank {
                attachment.uriString.substringBefore('?').substringBefore('#').substringAfterLast('/')
            }
            SaveRequest.File(attachment.mimetype, name)
        } else {
            SaveRequest.Folder
        }
    }

    /**
     * Writes the attachments kept by [saveAttachments] to [destination], a file or a folder. They are kept in
     * memory only, so after the screen was recreated there is nothing to write and this reports a failure.
     */
    fun saveTo(destination: Uri) {
        val attachments = pendingAttachmentsToSave.orEmpty()
        pendingAttachmentsToSave = null
        if (attachments.isEmpty()) {
            host.failed(message = null)
            return
        }
        background {
            try {
                if (platform.writeAttachments(attachments, destination)) host.attachmentsSaved()
            } catch (e: Exception) {
                host.failed(e)
            }
        }
    }

    /**
     * Stores the message just sent with [attachments] attachments, one provider row per MMS part, from
     * the thread's newest provider messages that are not loaded yet. Background thread.
     */
    private fun storeSent(attachments: Int) {
        val newMessages = platform.latestMessages(host.threadId, limit = maxOf(1, attachments))
            .filterNotInByKey(host.loaded()) { it.getStableId() }
        newMessages.forEachIndexed { index, message ->
            store(message, publishReconcile = index == newMessages.lastIndex)
        }
    }

    private fun store(message: Message, publishReconcile: Boolean = true) {
        host.showStored(message)
        platform.persist(message, publishReconcile)
    }

    private fun scheduledMessage(
        text: String,
        selections: List<AttachmentSelection>,
        subscriptionId: Int,
        messageId: Long,
        millis: Long,
        isFirst: Boolean,
    ) = Message(
        id = messageId,
        body = text,
        type = MESSAGE_TYPE_QUEUED,
        status = STATUS_NONE,
        participants = people.participants,
        date = (millis / 1000).toInt(),
        read = false,
        threadId = if (isFirst) messageId else host.threadId,
        isMMS = isMms(text, selections.isNotEmpty()),
        attachment = MessageAttachment(messageId, text, selections.toAttachments(messageId)),
        senderPhoneNumber = "",
        senderName = "",
        senderPhotoUri = "",
        subscriptionId = subscriptionId,
        isScheduled = true,
    )

    companion object {
        fun from(context: Context, people: ParticipantResolver, host: Host): MessageSendCoordinator {
            val main = Handler(Looper.getMainLooper())
            return MessageSendCoordinator(
                AndroidPlatform(context),
                people,
                host,
                onMain = { action ->
                    if (Looper.myLooper() == Looper.getMainLooper()) action() else main.post(action)
                },
            )
        }
    }

    /** Uses applicationContext for transport so background sends cannot retain a destroyed Activity. */
    private class AndroidPlatform(context: Context) : Platform {
        private val app = context.applicationContext
        private val telephony = TelephonyReader(app)
        private val conversations = ConversationRepository.from(app)

        override val useSimpleCharacters get() = app.config.useSimpleCharacters
        override val sendGroupAsMms get() = app.config.sendGroupMessageMMS
        override fun isLongMms(text: String) = app.isLongMmsMessage(text)
        override fun defaultSmsSubscriptionId() = SmsManager.getDefaultSmsSubscriptionId()

        override fun transmit(text: String, addresses: List<String>, subscriptionId: Int, attachments: List<Attachment>, resend: Message?, forceMms: Boolean) =
            app.sendMessageCompat(text, addresses, subscriptionId, attachments, resend, forceMms)

        override fun latestMessages(threadId: Long, limit: Int): List<Message> = telephony.getMessages(threadId, limit = limit)

        override fun canScheduleExactAlarms() =
            !isSPlus() || (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

        override fun setAlarm(message: Message) = app.scheduleMessage(message)

        override fun setRepeat(messageId: Long, repeat: ScheduleRepeat) = app.config.setRepeat(messageId, repeat)

        override fun sendScheduled(messageId: Long, subscriptionId: Int?): Boolean =
            sendScheduledOutcome(messageId, subscriptionId) == ScheduledMessageSender.SendOutcome.SENT

        override fun sendScheduledOutcome(messageId: Long, subscriptionId: Int?): ScheduledMessageSender.SendOutcome {
            app.cancelScheduleSendPendingIntent(messageId)
            return ScheduledMessageSender.from(app).sendWithOutcome(messageId, subscriptionId)
        }

        override fun createScheduledConversation(message: Message, threadId: Long, cached: Conversation?) =
            conversations.createScheduledConversation(message, threadId, cached)

        override fun bumpAfterScheduling(threadId: Long, snippet: String) =
            conversations.bumpAfterScheduling(threadId, snippet)

        override fun replaceSnippet(threadId: Long, old: String, new: String) =
            conversations.replaceSnippet(threadId, old, new)

        override fun persist(message: Message) = persist(message, publishReconcile = true)

        override fun persist(message: Message, publishReconcile: Boolean) {
            app.messagesDB.insertOrUpdate(message)
            ConversationPreview.refresh(app, message.threadId)
            val isOutgoing = !message.isReceivedMessage() && !message.isScheduled
            if (isOutgoing) {
                InboxRepository.bumpAfterOutgoing(app, message.threadId, message.body)
            }
            if (app.shouldUnarchive()) {
                conversations.setArchived(message.threadId, false)
            }
            if (publishReconcile && (isOutgoing || app.shouldUnarchive())) {
                MessagingEvents.publish(MessagingEvent.ConversationsChanged(threadId = message.threadId, reconcile = true))
            }
        }

        override fun writeAttachments(attachments: List<Attachment>, destination: Uri): Boolean {
            if (DocumentsContract.isTreeUri(destination)) {
                val outputDir = DocumentFile.fromTreeUri(app, destination) ?: return false
                var allCopied = true
                attachments.forEach { attachment ->
                    val documentFile = outputDir.createFile(
                        attachment.mimetype,
                        attachment.filename.takeIf { it.isNotBlank() } ?: attachment.uriString.getFilenameFromPath(),
                    )
                    if (documentFile == null) {
                        allCopied = false
                        return@forEach
                    }
                    if (!app.contentResolver.copy(src = attachment.getUri(), dst = documentFile.uri)) {
                        allCopied = false
                    }
                }
                return allCopied
            }
            return app.contentResolver.copy(attachments.first().getUri(), destination)
        }
    }
}

private fun List<AttachmentSelection>.toAttachments(messageId: Long = -1L) =
    mapTo(ArrayList()) { Attachment(null, messageId, it.uri.toString(), it.mimetype, 0, 0, it.filename) }

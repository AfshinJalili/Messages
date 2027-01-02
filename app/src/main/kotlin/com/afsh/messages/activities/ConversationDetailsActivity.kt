package com.afsh.messages.activities

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Bundle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afsh.commons.extensions.isSameNumber
import com.afsh.commons.extensions.launchActivityIntent
import com.afsh.commons.extensions.notificationManager
import com.afsh.commons.extensions.toast
import com.afsh.commons.helpers.KEY_PHONE
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.helpers.ContactNumbers
import com.afsh.messages.helpers.activeSims
import com.afsh.messages.helpers.senderStanding
import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.dialNumber
import com.afsh.messages.extensions.getContactFromAddress
import com.afsh.messages.extensions.getThreadParticipants
import com.afsh.messages.extensions.messagesDB
import com.afsh.messages.extensions.startContactDetailsIntent
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.OPEN_MANAGE_PEOPLE
import com.afsh.messages.helpers.OPEN_THREAD_SEARCH
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.messaging.isShortCodeWithLetters
import com.afsh.messages.models.Conversation
import com.afsh.messages.ui.components.chooseMute
import com.afsh.messages.ui.components.mutedText
import com.afsh.messages.ui.components.showRenameDialog
import com.afsh.messages.ui.details.ConversationDetailsScreen
import com.afsh.messages.ui.details.ConversationDetailsUiState
import com.afsh.messages.ui.details.DetailsEvent
import com.afsh.messages.ui.details.Member
import com.afsh.messages.ui.details.SimChoice
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.thread.NumberOption

/** 09 · Conversation / details. */
class ConversationDetailsActivity : ComposePageActivity() {
    private var state by mutableStateOf(ConversationDetailsUiState())
    private var conversation: Conversation? = null
    private val threadId by lazy { intent.getLongExtra(THREAD_ID, 0L) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
    }

    @Composable
    override fun Page() = ConversationDetailsScreen(state, ::onEvent, snackbarHostState = snackbarHost)

    @SuppressLint("MissingPermission")
    private fun load() = ensureBackgroundThread {
        val conversation = conversationsDB.getConversationWithThreadId(threadId)
        val participants = if (conversation?.isScheduled == true) {
            messagesDB.getThreadMessages(threadId).firstOrNull()?.participants.orEmpty()
        } else {
            getThreadParticipants(threadId, null)
        }
        val members = participants.mapNotNull { contact ->
            val number = contact.phoneNumbers.firstOrNull()?.normalizedNumber ?: return@mapNotNull null
            Member(contact.name, number, contact.photoUri)
        }
        val single = members.singleOrNull()?.takeIf { conversation?.isGroupConversation != true }
        val spam = senderStanding(members.map { it.number })
        val contacts = ContactNumbers.of(this)
        val numbers = single?.let { contacts.ofSameContact(it.number) }.orEmpty().map {
            NumberOption(
                it.number,
                contacts.label(it.number).orEmpty(),
                lastMessage = null,
                current = it.number.isSameNumber(single!!.number),
            )
        }
        val sims = activeSims().map { sim ->
            val slot = getString(R.string.message_sim_label, "%d".format(sim.slotIndex + 1))
            SimChoice(sim.subscriptionId, getString(R.string.detail_pair, slot, isolate(sim.displayName)))
        }
        runOnUiThread {
            this.conversation = conversation
            state = ConversationDetailsUiState(
                title = conversation?.title ?: single?.name.orEmpty(),
                photoUri = conversation?.photoUri ?: single?.photoUri.orEmpty(),
                members = members,
                isGroup = members.size > 1,
                canDial = single != null && !isShortCodeWithLetters(single.number),
                // The conversation menu's Add person rule: never for a letter short code.
                canAddPeople = members.isNotEmpty() && members.none { isShortCodeWithLetters(it.number) },
                muted = config.isConversationMuted(threadId),
                customNotifications = config.customNotifications.contains(threadId.toString()),
                sims = sims,
                sim = members.firstOrNull()?.let { config.getUseSIMIdAtNumber(it.number) } ?: 0,
                spam = spam.takeIf { members.isNotEmpty() },
                numbers = numbers,
                defaultNumber = config.defaultNumber(numbers.map { it.number }),
                loading = false,
            )
        }
    }

    private fun onEvent(event: DetailsEvent) {
        when (event) {
            DetailsEvent.Back -> finish()
            DetailsEvent.Call -> state.members.singleOrNull()?.let { dialNumber(it.number) }
            DetailsEvent.Search -> openThread(OPEN_THREAD_SEARCH)
            DetailsEvent.AddPeople -> openThread(OPEN_MANAGE_PEOPLE)
            DetailsEvent.SpamAndBlocking -> openSpamAndBlocking(
                SpamSenders(
                    numbers = state.members.map { it.number },
                    threadIds = listOf(threadId),
                    name = state.title,
                    canBlock = !state.isGroup,
                ),
                offerUndo = { message, undo -> offerUndo(message, onUndo = undo, onTimeout = {}) },
                onChanged = ::reloadSpam,
            )
            DetailsEvent.ToggleMute -> if (state.muted) setMuted(false) else chooseMute { setMuted(true, it) }
            is DetailsEvent.OpenContact -> openContact(event.member.number)
            DetailsEvent.Rename -> conversation?.let { current ->
                showRenameDialog(current) { title ->
                    state = state.copy(title = title)
                    ensureBackgroundThread { conversation = ConversationRepository.from(this).rename(current, newTitle = title) }
                }
            }
            is DetailsEvent.SetCustomNotifications -> setCustomNotifications(event.enabled)
            DetailsEvent.OpenNotificationSettings -> openNotificationSettings()
            is DetailsEvent.SetDefaultNumber -> {
                config.setDefaultNumber(state.numbers.map { it.number }, event.number)
                state = state.copy(defaultNumber = event.number)
            }
            is DetailsEvent.SetSim -> if (!state.isGroup) {
                state.members.forEach { config.saveUseSIMIdAtNumber(it.number, event.subscriptionId) }
                state = state.copy(sim = event.subscriptionId)
            }
        }
    }

    private fun setMuted(muted: Boolean, until: Long? = null) {
        config.setConversationMuted(threadId, muted, until)
        state = state.copy(muted = muted)
        if (muted) toast(mutedText(until))
    }

    /** The Spam and blocking row follows the sheet. */
    private fun reloadSpam() = ensureBackgroundThread {
        val spam = senderStanding(state.members.map { it.number })
        runOnUiThread { state = state.copy(spam = spam) }
    }

    private fun openContact(number: String) {
        getContactFromAddress(number) { contact ->
            if (contact != null) {
                startContactDetailsIntent(contact)
            } else {
                Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                    type = "vnd.android.cursor.item/contact"
                    putExtra(KEY_PHONE, number)
                    launchActivityIntent(this)
                }
            }
        }
    }

    /** Back to the conversation with [panel] (search or Manage people) open: the conversation owns both. */
    private fun openThread(panel: String) {
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(panel, true)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(this)
        }
    }

    private fun setCustomNotifications(enabled: Boolean) {
        if (enabled) {
            config.addCustomNotificationsByThreadId(threadId)
            createConversationChannel(threadId, state.title)
        } else {
            config.removeCustomNotificationsByThreadId(threadId)
            notificationManager.deleteNotificationChannel(threadId.toString())
        }
        state = state.copy(customNotifications = enabled)
    }

    private fun openNotificationSettings() {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, threadId.toString())
            launchActivityIntent(this)
        }
    }
}

/** Conversation [threadId]'s own channel, called [name], so its sound can be set apart. */
private fun Context.createConversationChannel(threadId: Long, name: String) {
    val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setLegacyStreamType(AudioManager.STREAM_NOTIFICATION)
        .build()
    NotificationChannel(threadId.toString(), name, NotificationManager.IMPORTANCE_HIGH).apply {
        setBypassDnd(false)
        enableLights(true)
        setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), audioAttributes)
        enableVibration(true)
        notificationManager.createNotificationChannel(this)
    }
}

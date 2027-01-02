package com.afsh.messages.helpers

import android.content.Context
import android.content.Intent
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.text.isDigitsOnly
import com.afsh.commons.extensions.getMyContactsCursor
import com.afsh.commons.helpers.MyContactsContentProvider
import com.afsh.commons.helpers.SimpleContactsHelper
import com.afsh.commons.helpers.isOnMainThread
import com.afsh.commons.models.SimpleContact
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.getThreadParticipants
import com.afsh.messages.extensions.toPerson
import com.afsh.messages.models.Conversation


class ShortcutHelper(private val context: Context) {
    val contactsHelper = SimpleContactsHelper(context)

    fun getShortcuts(): List<ShortcutInfoCompat> {
        return ShortcutManagerCompat.getDynamicShortcuts(context)
    }

    fun getShortcut(threadId: Long): ShortcutInfoCompat? {
        return getShortcuts().find { it.id == threadId.toString() }
    }

    fun buildShortcut(
        conv: Conversation,
        capabilities: List<String> = emptyList(),
    ): ShortcutInfoCompat {
        val contactsMap: HashMap<Int, SimpleContact>? = if (!isOnMainThread()) {
            val contacts = context.getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
                .use { privateCursor ->
                    MyContactsContentProvider.getSimpleContacts(context, privateCursor)
                }
            HashMap(contacts.associateBy { it.rawId })
        } else {
            null
        }

        val participants = context.getThreadParticipants(conv.threadId, contactsMap)
        val persons: Array<Person> = participants.map { it.toPerson(context) }.toTypedArray()
        val intent = Intent(context, ThreadActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(THREAD_ID, conv.threadId)
            putExtra(THREAD_TITLE, conv.title)
            // Shortcuts only exist for live threads; recycle bin conversations don't have shortcuts
            putExtra(IS_RECYCLE_BIN, false)
            putExtra(IS_LAUNCHED_FROM_SHORTCUT, true)
            putExtra(THREAD_NUMBER, conv.phoneNumber.ifEmpty { "unknown_phone_number" })
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val label = conv.title.ifBlank { conv.phoneNumber.ifBlank { conv.threadId.toString() } }
        val shortcut = ShortcutInfoCompat.Builder(context, conv.threadId.toString()).apply {
            setActivity(AppIcon.current(context).component(context))
            setShortLabel(label)
            setLongLabel(label)
            setIsConversation()
            setLongLived(true)
            setPersons(persons)
            setIntent(intent)
            setRank(1)
            if (!conv.isGroupConversation && !conv.usesCustomTitle && persons.isNotEmpty()) {
                setIcon(persons[0].icon)
            } else {
                val icon = if (conv.isGroupConversation) {
                    IconCompat.createWithAdaptiveBitmap(
                        contactsHelper.getColoredGroupIcon(label).toBitmap()
                    )
                } else {
                    IconCompat.createWithAdaptiveBitmap(
                        contactsHelper.getContactLetterIcon(label)
                    )
                }
                setIcon(icon)
            }
            capabilities.forEach { c ->
                addCapabilityBinding(c)
            }
            if (!shouldPresentShortcut(conv)) {
                setRank(99)
            }
        }.build()

        return shortcut
    }

    fun buildShortcut(
        threadId: Long,
        capabilities: List<String> = emptyList(),
    ): ShortcutInfoCompat {
        val conv = if (!isOnMainThread()) {
            context.conversationsDB.getConversationWithThreadId(threadId)
        } else {
            null
        }

        if (conv == null) {
            val conv = Conversation(
                threadId = threadId,
                snippet = "",
                date = 0,
                read = false,
                title = threadId.toString(),
                photoUri = "",
                isGroupConversation = false,
                phoneNumber = "",
                isScheduled = false,
                usesCustomTitle = false,
                isArchived = false,
            )
            return buildShortcut(conv, capabilities)
        }

        return buildShortcut(conv, capabilities)
    }

    fun createOrUpdateShortcut(conv: Conversation): ShortcutInfoCompat {
        val shortcut = buildShortcut(conv)
        if (!ChatLock.from(context).isLocked(conv.threadId)) createOrUpdateShortcut(shortcut)
        return shortcut
    }

    fun createOrUpdateShortcut(threadId: Long): ShortcutInfoCompat {
        val shortcut = buildShortcut(threadId)
        if (!ChatLock.from(context).isLocked(threadId)) createOrUpdateShortcut(shortcut)
        return shortcut
    }

    private fun createOrUpdateShortcut(shortcut: ShortcutInfoCompat) {
        val id = shortcut.id.toLongOrNull() ?: return
        if (ChatLock.from(context).isLocked(id)) return
        if (getShortcut(id) != null) {
            ShortcutManagerCompat.updateShortcuts(context, listOf(shortcut))
            return
        }
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    /**
     * Report the usage of a thread. create shortcut if it doesn't exist
     */
    fun reportSendMessageUsage(threadId: Long) {
        if (ChatLock.from(context).isLocked(threadId)) return
        val shortcut = buildShortcut(threadId, listOf("actions.intent.SEND_MESSAGE"))
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    fun reportReceiveMessageUsage(threadId: Long) {
        if (ChatLock.from(context).isLocked(threadId)) return
        val shortcut = buildShortcut(threadId, listOf("actions.intent.RECEIVE_MESSAGE"))
        ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
    }

    fun removeShortcutForThread(threadId: Long) {
        // The share sheet keeps long-lived shortcuts after they leave the launcher.
        ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(threadId.toString()))
    }

    fun shouldPresentShortcut(conv: Conversation): Boolean {
        if (conv.isGroupConversation) {
            return true
        }
        val bareNumber = conv.phoneNumber.removePrefix("+")
        if (conv.isArchived || bareNumber.isEmpty() || !bareNumber.isDigitsOnly()) {
            return false
        }
        return true
    }
}

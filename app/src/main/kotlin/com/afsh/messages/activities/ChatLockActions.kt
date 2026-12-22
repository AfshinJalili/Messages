package com.afsh.messages.activities

import android.widget.Toast
import com.afsh.commons.extensions.toast
import com.afsh.messages.R
import com.afsh.messages.helpers.CHAT_CODE_MIN_LENGTH
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.ui.components.TextInputDialog
import com.afsh.messages.ui.components.showAfshDialog

/** Chooses the locked chats' code; [onSet] runs once it is stored. */
internal fun askNewCode(
    activity: SimpleActivity,
    chatLock: ChatLock,
    onSet: () -> Unit,
) = activity.showAfshDialog { dismiss ->
    TextInputDialog(
        title = activity.getString(R.string.chat_code_new),
        current = "",
        explanation = activity.getString(R.string.chat_code_new_text),
        confirmLabel = activity.getString(com.afsh.commons.R.string.save),
        dismissLabel = activity.getString(com.afsh.commons.R.string.cancel),
        error = { code ->
            activity.getString(R.string.chat_code_short, CHAT_CODE_MIN_LENGTH)
                .takeIf { code.trim().length < CHAT_CODE_MIN_LENGTH }
        },
        onSave = { code ->
            dismiss()
            chatLock.setCode(code.trim())
            onSet()
        },
        onDismiss = dismiss,
    )
}

/** Hides the conversation behind the chat lock's code, which the first one locked asks to choose. */
internal fun ThreadVisit.lockChat() {
    val chatLock = ChatLock.from(activity)
    if (chatLock.hasCode) moveBehindLock(chatLock) else askNewCode(activity, chatLock) { moveBehindLock(chatLock) }
}

private fun ThreadVisit.moveBehindLock(chatLock: ChatLock) {
    chatLock.lock(threadId)
    activity.toast(R.string.chat_locked, Toast.LENGTH_LONG)
    MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = false))
    activity.finish()
}

internal fun ThreadVisit.unlockChat() {
    ChatLock.from(activity).unlock(threadId)
    showFacts()
    activity.toast(R.string.chat_unlocked)
    MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = false))
}

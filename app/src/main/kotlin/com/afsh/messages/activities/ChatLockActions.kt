package com.afsh.messages.activities

import com.afsh.messages.R
import com.afsh.messages.helpers.CHAT_CODE_MIN_LENGTH
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.ui.components.TextInputDialog
import com.afsh.messages.ui.components.showAfshDialog

/** Chooses the locked chats' code; [onSet] runs once it is stored. */
internal fun askNewCode(activity: SimpleActivity, chatLock: ChatLock, onSet: () -> Unit) = activity.showAfshDialog { dismiss ->
    TextInputDialog(
        title = activity.getString(R.string.chat_code_new),
        current = "",
        explanation = activity.getString(R.string.chat_code_new_text),
        confirmLabel = activity.getString(com.afsh.commons.R.string.save),
        dismissLabel = activity.getString(com.afsh.commons.R.string.cancel),
        error = { code -> activity.getString(R.string.chat_code_short, CHAT_CODE_MIN_LENGTH).takeIf { code.trim().length < CHAT_CODE_MIN_LENGTH } },
        onSave = { code ->
            dismiss()
            chatLock.setCode(code.trim())
            onSet()
        },
        onDismiss = dismiss,
    )
}

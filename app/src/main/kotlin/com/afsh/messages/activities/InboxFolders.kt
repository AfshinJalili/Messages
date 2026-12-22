package com.afsh.messages.activities

import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.InboxFolder
import com.afsh.messages.helpers.folders
import com.afsh.messages.helpers.renamed
import com.afsh.messages.helpers.toggled
import com.afsh.messages.helpers.withNew
import com.afsh.messages.ui.components.Choice
import com.afsh.messages.ui.components.RenameDialog
import com.afsh.messages.ui.components.choose
import com.afsh.messages.ui.components.showAfshDialog

private const val NEW_FOLDER = -1L

/** The inbox's folder dialogs: make one, put conversations in, rename and delete. [onChanged] shows the result. */
internal class InboxFolders(private val activity: SimpleActivity, private val onChanged: () -> Unit) {
    private val config get() = activity.config

    /** Asks for a name and makes a folder with [threads] in it. */
    fun create(threads: Set<Long> = emptySet()) = askName(current = "", R.string.new_folder) { name ->
        config.folders = config.folders.withNew(name, threads)
    }

    /** Which folder [threads] go in; one they are all in already is left instead. */
    fun choose(threads: Set<Long>) {
        val folders = config.folders
        if (folders.isEmpty()) return create(threads)
        activity.choose(
            title = activity.getString(R.string.add_to_folder),
            choices = folders.map { Choice(it.id, it.name) } +
                Choice(NEW_FOLDER, activity.getString(R.string.new_folder)),
        ) { id ->
            if (id == NEW_FOLDER) {
                create(threads)
            } else {
                config.folders = folders.toggled(id, threads)
                onChanged()
            }
        }
    }

    fun edit(folder: InboxFolder) = activity.choose(
        title = folder.name,
        choices = listOf(
            Choice(true, activity.getString(R.string.rename_folder)),
            Choice(false, activity.getString(R.string.delete_folder), activity.getString(R.string.folder_name_text)),
        ),
    ) { rename ->
        if (rename) {
            askName(folder.name, R.string.folder_name) { config.folders = config.folders.renamed(folder.id, it) }
        } else {
            config.folders = config.folders.filterNot { it.id == folder.id }
            onChanged()
        }
    }

    private fun askName(current: String, title: Int, save: (String) -> Unit) = activity.showAfshDialog { dismiss ->
        RenameDialog(
            title = activity.getString(title),
            current = current,
            placeholder = activity.getString(R.string.folder_name),
            explanation = activity.getString(R.string.folder_name_text),
            confirmLabel = activity.getString(R.string.save_name),
            dismissLabel = activity.getString(com.afsh.commons.R.string.cancel),
            onRename = {
                dismiss()
                save(it)
                onChanged()
            },
            onDismiss = dismiss,
        )
    }
}

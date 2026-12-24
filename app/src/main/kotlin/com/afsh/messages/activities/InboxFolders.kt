package com.afsh.messages.activities

import com.afsh.messages.R
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.InboxFolder
import com.afsh.messages.helpers.folders
import com.afsh.messages.helpers.inOrder
import com.afsh.messages.helpers.renamed
import com.afsh.messages.helpers.toggled
import com.afsh.messages.helpers.withNew
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.RenameDialog
import com.afsh.messages.ui.components.SheetOption
import com.afsh.messages.ui.components.pick
import com.afsh.messages.ui.components.showAfshDialog

private const val NEW_FOLDER = -1L

/** The inbox's folders: make one, put conversations in, rename, move and delete. [onChanged] shows the result. */
internal class InboxFolders(
    private val activity: SimpleActivity,
    private val offerUndo: (message: String, undo: () -> Unit) -> Unit,
    private val onChanged: () -> Unit,
) {
    private val config get() = activity.config

    /** Asks for a name and makes a folder with [threads] in it. */
    fun create(threads: Set<Long> = emptySet()) = askName("", R.string.new_folder, R.string.create_folder) { name ->
        config.folders = config.folders.withNew(name, threads)
    }

    /** Which folder [threads] go in. A check marks one they are all in already, which takes them out. */
    fun choose(threads: Set<Long>) {
        val folders = config.folders
        if (folders.isEmpty()) return create(threads)
        activity.pick(
            title = activity.getString(R.string.add_to_folder),
            options = folders.map {
                SheetOption(it.id, it.name, AfshIcon.Folder, checked = it.threads.containsAll(threads))
            } + SheetOption(NEW_FOLDER, activity.getString(R.string.new_folder), AfshIcon.FolderAdd),
        ) { id ->
            if (id == NEW_FOLDER) {
                create(threads)
            } else {
                config.folders = folders.toggled(id, threads)
                onChanged()
            }
        }
    }

    fun rename(folder: InboxFolder) = askName(folder.name, R.string.rename_folder, R.string.save_name) {
        config.folders = config.folders.renamed(folder.id, it)
    }

    /** Only the folder goes; [offerUndo] brings it back where it was. */
    fun delete(folder: InboxFolder) {
        val place = config.folders.indexOfFirst { it.id == folder.id }
        if (place < 0) return
        config.folders = config.folders.filterNot { it.id == folder.id }
        onChanged()
        offerUndo(activity.getString(R.string.folder_deleted)) {
            config.folders = config.folders.toMutableList().apply { add(place.coerceAtMost(size), folder) }
            onChanged()
        }
    }

    fun reorder(ids: List<Long>) {
        config.folders = config.folders.inOrder(ids)
        onChanged()
    }

    private fun askName(
        current: String,
        title: Int,
        confirm: Int,
        save: (String) -> Unit,
    ) = activity.showAfshDialog { dismiss ->
        RenameDialog(
            title = activity.getString(title),
            current = current,
            placeholder = activity.getString(R.string.folder_name),
            explanation = activity.getString(R.string.folder_name_text),
            confirmLabel = activity.getString(confirm),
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

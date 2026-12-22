package com.afsh.messages.helpers

import kotlinx.serialization.Serializable

/** A folder the person made in the inbox, and the conversations in it. */
@Serializable
data class InboxFolder(val id: Long, val name: String, val threads: Set<Long> = emptySet())

private const val INBOX_FOLDERS = "inbox_folders"

/** In the order they were made, which is the order of their chips. */
var Config.folders: List<InboxFolder>
    get() = storedList(INBOX_FOLDERS, InboxFolder.serializer())
    set(value) = storeList(INBOX_FOLDERS, InboxFolder.serializer(), value)

/** Adds a folder called [name] with [threads] in it, after the others. */
fun List<InboxFolder>.withNew(name: String, threads: Set<Long>): List<InboxFolder> =
    this + InboxFolder((maxOfOrNull { it.id } ?: 0) + 1, name.trim(), threads)

/** Puts [threads] in folder [id], or takes them out when they are all in it already. */
fun List<InboxFolder>.toggled(id: Long, threads: Set<Long>): List<InboxFolder> = map { folder ->
    when {
        folder.id != id -> folder
        folder.threads.containsAll(threads) -> folder.copy(threads = folder.threads - threads)
        else -> folder.copy(threads = folder.threads + threads)
    }
}

fun List<InboxFolder>.renamed(id: Long, name: String): List<InboxFolder> =
    map { if (it.id == id) it.copy(name = name.trim()) else it }

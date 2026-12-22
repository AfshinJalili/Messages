package com.afsh.messages.helpers

import kotlinx.serialization.Serializable

/** A folder the person made in the inbox, and the conversations in it. */
@Serializable
data class InboxFolder(val id: Long, val name: String, val threads: Set<Long> = emptySet())

private const val INBOX_FOLDERS = "inbox_folders"

/** In the order of their chips: as they were made, until the person drags one. */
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

/** The folders in the order of [ids]; one [ids] does not name keeps to the end. */
fun List<InboxFolder>.inOrder(ids: List<Long>): List<InboxFolder> =
    sortedBy { folder -> ids.indexOf(folder.id).takeIf { it >= 0 } ?: ids.size }

/** Moves folder [id] by [steps] places, stopping at either end. */
fun List<InboxFolder>.moved(id: Long, steps: Int): List<InboxFolder> {
    val from = indexOfFirst { it.id == id }
    if (from < 0) return this
    return toMutableList().apply { add((from + steps).coerceIn(0, lastIndex), removeAt(from)) }
}

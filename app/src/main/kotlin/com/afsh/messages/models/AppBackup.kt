package com.afsh.messages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * What the app keeps that Telephony does not, as the last entry of a backup. Conversations and messages are named by
 * number and time, since their ids change when a backup is restored.
 */
@Serializable
data class AppBackup(
    val chats: List<ChatBackup> = emptyList(),
    val starred: List<StarredBackup> = emptyList(),
    val settings: Map<String, JsonElement> = emptyMap(),
    override val backupType: BackupType = BackupType.APP,
) : MessagesBackup()

@Serializable
data class ChatBackup(
    val numbers: List<String>,
    val pinned: Boolean = false,
    val muted: Boolean = false,
    val archived: Boolean = false,
    val folders: List<String> = emptyList(),
)

@Serializable
data class StarredBackup(val address: String, val date: Long)

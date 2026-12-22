package com.afsh.messages.models

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class AppBackupTest {
    private val sms = SmsBackup(
        subscriptionId = 1, address = "+989121110001", body = "سلام", date = 10, dateSent = 10, locked = 0,
        protocol = null, read = 1, status = -1, type = 1, serviceCenter = null,
    )

    @Test
    fun `a backup keeps the app's own state beside the messages`() {
        val app = AppBackup(
            chats = listOf(ChatBackup(listOf("+989121110001"), pinned = true, folders = listOf("کار"))),
            starred = listOf(StarredBackup("+989121110001", 10)),
            settings = mapOf("on" to JsonPrimitive(true), "names" to JsonArray(listOf(JsonPrimitive("a")))),
        )
        val json = Json { encodeDefaults = true }
        val text = json.encodeToString<List<MessagesBackup>>(listOf(sms, app))
        assertEquals(listOf(sms, app), Json.decodeFromString<List<MessagesBackup>>(text))
    }
}

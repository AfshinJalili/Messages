package com.afsh.messages.helpers

import com.afsh.messages.interfaces.MessagesDao
import com.afsh.messages.models.Message
import com.afsh.messages.models.RecycleBinMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class RecycleBinRepositoryTest {

    /**
     * Room's recycle-bin tables in memory, keyed like Room by id and transport (SMS and MMS ids
     * overlap); any DAO call the repository should not make throws.
     */
    private class FakeMessagesDao : MessagesDao by unsupported() {
        val messages = LinkedHashMap<Pair<Long, Boolean>, Message>()
        val bin = LinkedHashMap<Pair<Long, Boolean>, Long>()

        override fun getThreadIdForMessage(id: Long, isMms: Boolean): Long? = messages[id to isMms]?.threadId
        override fun insertRecycleBinEntry(recycleBinMessage: RecycleBinMessage) {
            bin[recycleBinMessage.id to recycleBinMessage.isMMS] = recycleBinMessage.deletedTS
        }
        override fun insertRecycleBinEntries(entries: List<RecycleBinMessage>) =
            entries.forEach(::insertRecycleBinEntry)
        override fun insertMessages(messages: List<Message>) =
            messages.forEach { this.messages[it.id to it.isMMS] = it }
        override fun deleteFromRecycleBin(id: Long, isMms: Boolean) {
            bin.remove(id to isMms)
        }
        override fun deleteThreadMessagesFromRecycleBin(threadId: Long) {
            bin.keys.removeAll { messages[it]?.threadId == threadId }
        }
        override fun getThreadMessagesFromRecycleBin(threadId: Long): List<Message> =
            bin.keys.mapNotNull(messages::get).filter { it.threadId == threadId }
        override fun getAllRecycleBinMessages(): List<Message> = bin.keys.mapNotNull(messages::get)
        override fun getOldRecycleBinMessages(timestamp: Long): List<Message> =
            bin.filterValues { it < timestamp }.keys.mapNotNull(messages::get)
    }

    private val dao = FakeMessagesDao()
    private val refreshed = ArrayList<Long>()
    private val deleted = ArrayList<Pair<Long, Boolean>>()
    private val errors = ArrayList<Exception>()
    private val provider = ArrayList<Message>()
    private val cancelled = ArrayList<Long>()
    private var now = 1_000_000L
    private val repository = RecycleBinRepository(
        dao = dao,
        deleteMessage = { id, isMms -> deleted += id to isMms },
        refreshPreview = { refreshed += it },
        loadConversation = { threadId -> provider.filter { it.threadId == threadId } },
        dropScheduled = { cancelled += it },
        clock = { now },
        onError = { errors += it },
    )

    private fun message(id: Long, threadId: Long, isMms: Boolean = false) = Message(
        id = id, body = "", type = 1, status = 0, participants = ArrayList(), date = 0, read = true,
        threadId = threadId, isMMS = isMms, attachment = null, senderPhoneNumber = "", senderName = "",
        senderPhotoUri = "", subscriptionId = 0,
    ).also { dao.messages[id to isMms] = it }

    @Test
    fun `a deleted conversation goes to the bin whole, uncached messages too, and comes back whole`() {
        val cached = message(id = 5, threadId = 9)
        provider += listOf(
            cached,
            cached.copy(id = 6),
            cached.copy(id = 5, isMMS = true),
            cached.copy(id = 7, isScheduled = true),
            cached.copy(id = 8, threadId = 10),
        )

        assertTrue(repository.moveConversationToRecycleBin(9))

        assertEquals(setOf(5L to false, 6L to false, 5L to true), dao.bin.keys)
        assertEquals(dao.bin.keys, dao.messages.keys)
        assertEquals(listOf(7L), cancelled)
        assertEquals(listOf(9L), refreshed)
        assertEquals("nothing is erased", emptyList<Any>(), deleted)

        repository.restoreConversation(9)
        assertEquals(emptySet<Any>(), dao.bin.keys)
    }

    @Test
    fun `a conversation of only scheduled messages leaves nothing for the bin`() {
        provider += message(id = 7, threadId = 9).copy(isScheduled = true)

        assertFalse(repository.moveConversationToRecycleBin(9))

        assertEquals(listOf(7L), cancelled)
        assertEquals(emptySet<Any>(), dao.bin.keys)
    }

    @Test
    fun `moving a message stamps the deletion time and refreshes its conversation`() {
        message(id = 5, threadId = 9)

        repository.moveToRecycleBin(5, isMms = false)

        assertEquals(mapOf((5L to false) to now), dao.bin)
        assertEquals(listOf(9L), refreshed)
    }

    @Test
    fun `restoring a message takes it out of the bin and refreshes its conversation`() {
        message(id = 5, threadId = 9)
        repository.moveToRecycleBin(5, isMms = false)
        refreshed.clear()

        repository.restore(5, isMms = false)

        assertEquals(emptyMap<Pair<Long, Boolean>, Long>(), dao.bin)
        assertEquals(listOf(9L), refreshed)
    }

    @Test
    fun `a message missing from both Room and provider does not leave an orphan bin entry`() {
        repository.moveToRecycleBin(77, isMms = false)

        assertEquals(emptyMap<Pair<Long, Boolean>, Long>(), dao.bin)
        assertEquals(emptyList<Long>(), refreshed)
    }

    @Test
    fun `an uncached message fetched from the provider is stored before binning`() {
        val fetched = Message(
            id = 88, body = "old", type = 1, status = 0, participants = ArrayList(), date = 0, read = true,
            threadId = 12, isMMS = false, attachment = null, senderPhoneNumber = "", senderName = "",
            senderPhotoUri = "", subscriptionId = 0,
        )
        val fetching = RecycleBinRepository(
            dao = dao,
            deleteMessage = { id, isMms -> deleted += id to isMms },
            refreshPreview = { refreshed += it },
            loadConversation = { emptyList() },
            dropScheduled = {},
            clock = { now },
            onError = { errors += it },
            loadMessage = { id, isMms -> fetched.takeIf { id == 88L && !isMms } },
        )

        fetching.moveToRecycleBin(88, isMms = false)

        assertEquals(fetched, dao.messages[88L to false])
        assertEquals(mapOf((88L to false) to now), dao.bin)
        assertEquals(listOf(12L), refreshed)
    }

    @Test
    fun `restoring a conversation restores only that conversation`() {
        message(id = 1, threadId = 9)
        message(id = 2, threadId = 9)
        message(id = 3, threadId = 4)
        listOf(1L, 2L, 3L).forEach { repository.moveToRecycleBin(it, isMms = false) }
        refreshed.clear()

        repository.restoreConversation(9)

        assertEquals(setOf(3L to false), dao.bin.keys)
        assertEquals(listOf(9L), refreshed)
    }

    @Test
    fun `emptying a conversation erases only its binned messages`() {
        message(id = 1, threadId = 9)
        message(id = 2, threadId = 9, isMms = true)
        message(id = 3, threadId = 9)
        message(id = 4, threadId = 4)
        repository.moveToRecycleBin(1, isMms = false)
        repository.moveToRecycleBin(2, isMms = true)
        repository.moveToRecycleBin(4, isMms = false)

        repository.emptyConversation(9)

        assertEquals(listOf(1L to false, 2L to true), deleted)
    }

    @Test
    fun `emptying the bin erases every binned message`() {
        message(id = 1, threadId = 9)
        message(id = 2, threadId = 4, isMms = true)
        message(id = 3, threadId = 4)
        repository.moveToRecycleBin(1, isMms = false)
        repository.moveToRecycleBin(2, isMms = true)

        repository.emptyAll()

        assertEquals(listOf(1L to false, 2L to true), deleted)
    }

    @Test
    fun `purging erases messages binned more than thirty days ago and keeps newer ones`() {
        val thirtyDays = 30L * 24 * 60 * 60 * 1000
        message(id = 1, threadId = 9)
        message(id = 2, threadId = 9)
        message(id = 3, threadId = 9)
        now = 0L
        repository.moveToRecycleBin(1, isMms = false)
        now = 1L
        repository.moveToRecycleBin(2, isMms = false)
        repository.moveToRecycleBin(3, isMms = false)
        now = thirtyDays + 1L

        repository.purgeExpired()

        assertEquals(listOf(1L to false), deleted)
    }

    @Test
    fun `an SMS and an MMS sharing an id are binned and restored on their own`() {
        message(id = 42, threadId = 9)
        message(id = 42, threadId = 4, isMms = true)

        repository.moveToRecycleBin(42, isMms = false)
        repository.moveToRecycleBin(42, isMms = true)
        repository.restore(42, isMms = true)

        assertEquals(setOf(42L to false), dao.bin.keys)
        assertEquals(listOf(9L, 4L, 4L), refreshed)
        repository.emptyAll()
        assertEquals(listOf(42L to false), deleted)
    }

    @Test
    fun `a failing database is reported, not thrown`() {
        val failing = RecycleBinRepository(
            dao = unsupported(),
            deleteMessage = { _, _ -> },
            refreshPreview = {},
            loadConversation = { emptyList() },
            dropScheduled = {},
            onError = { errors += it },
        )

        failing.moveToRecycleBin(1, isMms = false)
        failing.restore(1, isMms = false)

        assertEquals(2, errors.size)
    }

    private companion object {
        inline fun <reified T> unsupported(): T = Proxy.newProxyInstance(
            T::class.java.classLoader, arrayOf(T::class.java)
        ) { _, method, _ -> throw UnsupportedOperationException(method.name) } as T
    }
}

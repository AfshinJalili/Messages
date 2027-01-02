package com.afsh.messages.helpers

import android.content.Context
import android.util.Base64
import com.afsh.messages.extensions.config
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.serialization.builtins.serializer

private const val LOCKED_CHATS = "locked_chats"
private const val SALT_BYTES = 16
private const val HASH_BITS = 256
private const val ROUNDS = 20_000
const val CHAT_CODE_MIN_LENGTH = 4

/**
 * Conversations hidden behind a code of their own: gone from the inbox, search, the archive and starred messages.
 * They post no notification; a new message is only heard, and one dot on the navigation says that some locked chat
 * has something unread ([lockedChatsUnread]). Writing the code in the inbox's search opens them.
 */
class ChatLock(private val config: Config) {

    val threads: Set<Long> get() = config.storedList(LOCKED_CHATS, Long.serializer()).toSet()

    fun isLocked(threadId: Long) = threadId in threads

    /** False until a code is chosen, which locking the first conversation asks for. */
    val hasCode: Boolean get() = config.chatLockHash.isNotEmpty()

    fun lock(chats: Set<Long>) = synchronized(mutationLock) {
        config.storeList(LOCKED_CHATS, Long.serializer(), (threads + chats).toList())
    }

    fun unlock(chats: Set<Long>) = synchronized(mutationLock) {
        config.storeList(LOCKED_CHATS, Long.serializer(), (threads - chats).toList())
    }

    fun setCode(code: String) = synchronized(mutationLock) {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        config.chatLockHash = "${encode(salt)}:${encode(hash(code, salt))}"
    }

    /** Whether [code] is the one chosen. Slow on purpose, so call it off the main thread. */
    fun matches(code: String): Boolean {
        val normalized = code.trim().latinDigits()
        val parts = if (normalized.length >= CHAT_CODE_MIN_LENGTH && hasCode) {
            config.chatLockHash.split(':')
        } else {
            emptyList()
        }
        val salt = parts.getOrNull(0)?.takeIf { parts.size == 2 }?.let(::decodeBase64)
        val stored = parts.getOrNull(1)?.takeIf { salt != null }?.let(::decodeBase64)
        return salt != null && stored != null && MessageDigest.isEqual(stored, hash(normalized, salt))
    }

    private fun decodeBase64(value: String): ByteArray? = try {
        Base64.decode(value, Base64.NO_WRAP)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun hash(code: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(code.trim().latinDigits().toCharArray(), salt, ROUNDS, HASH_BITS)).encoded

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        private val mutationLock = Any()

        /** The code was given and the app has not left the screen since. */
        @Volatile
        var open = false

        fun from(context: Context) = ChatLock(context.config)
    }
}

package com.afsh.messages.helpers

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.afsh.commons.helpers.isUpsideDownCakePlus
import com.afsh.messages.models.AppBackup
import com.afsh.messages.models.BackupType
import com.afsh.messages.models.ImportResult
import com.afsh.messages.models.MessagesBackup
import com.afsh.messages.models.MmsBackup
import com.afsh.messages.models.SmsBackup
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.InputStream
import java.io.Reader

/** Pre-counted totals from streaming a JSON backup without retaining every message in RAM. */
data class BackupCounts(val sms: Int, val mms: Int, val conversations: Int)

/** A backup file, opened but not yet restored (31 · Import / review backup). */
sealed interface BackupFile {
    /** The app's own JSON export. */
    data class Messages(
        val messages: List<MessagesBackup>,
        internal val sourceUri: Uri? = null,
        private val counts: BackupCounts? = null,
    ) : BackupFile {
        val smsCount get() = counts?.sms ?: messages.count { it.backupType == BackupType.SMS }
        val mmsCount get() = counts?.mms ?: messages.count { it.backupType == BackupType.MMS }

        /** Distinct senders and groups, the closest a backup gets to a conversation count. */
        val conversationCount
            get() = counts?.conversations ?: messages.mapNotNullTo(HashSet()) { message ->
                message.conversationKey
            }.size
    }

    /** An SMS Backup & Restore XML file: SMS only, read while restoring. */
    data object SmsXml : BackupFile
}

private val MessagesBackup.conversationKey: String?
    get() = when (this) {
        is SmsBackup -> address
        is MmsBackup -> addresses.map { it.address }.sorted().joinToString(",")
        is AppBackup -> null
    }

/** Why a file could not be opened as a backup. */
class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Opens and restores message backups. Call from a background thread. */
class MessagesImporter(private val context: Context) {
    private val writer = MessagesWriter(context)

    /** @throws InvalidBackupException when the file is neither the app's JSON nor SMS XML, or is empty. */
    fun open(uri: Uri): BackupFile {
        val type = context.contentResolver.getType(uri).orEmpty()
        val xmlType = type.equals("application/xml", ignoreCase = true) ||
            type.equals("text/xml", ignoreCase = true)
        val xml = xmlType || (
            (type.isBlank() || type.equals("application/octet-stream", ignoreCase = true) ||
                uri.path?.endsWith(".xml", ignoreCase = true) == true ||
                uri.path?.endsWith(".txt", ignoreCase = true) == true) &&
                SmsXmlReader.startsWithXml(context, uri)
            )
        return if (xml) BackupFile.SmsXml else scanJson(uri)
    }

    /** Restores the chosen kinds; existing messages stay as they are. */
    fun restore(backup: BackupFile.Messages, sms: Boolean, mms: Boolean): ImportResult {
        val tally = Tally()
        val appBackups = ArrayList<AppBackup>()
        fun handle(raw: MessagesBackup) {
            val message = normalizeForPlatform(raw)
            if (message is AppBackup) {
                appBackups += message
                return
            }
            tally.attempt {
                when {
                    message is SmsBackup && sms -> writer.writeSmsMessage(message)
                    message is MmsBackup && mms -> writer.writeMmsMessage(message)
                    else -> return@attempt false
                }
                true
            }
        }
        val uri = backup.sourceUri
        if (uri != null) {
            forEachJsonBackup(uri, ::handle)
        } else {
            backup.messages.forEach(::handle)
        }
        writer.fixConversationDates()
        // After the messages: stars and pins are put back on what is there now.
        appBackups.forEach { tally.attemptQuietly { AppStateBackup(context).restore(it) } }
        MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
        return tally.result()
    }

    fun restoreSmsXml(uri: Uri): ImportResult {
        val tally = Tally()
        val input = context.contentResolver.openInputStream(uri) ?: invalidBackup("Cannot open $uri")
        input.use { SmsXmlReader.read(it, writer, tally) }
        writer.fixConversationDates()
        MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
        return tally.result()
    }

    private fun scanJson(uri: Uri): BackupFile.Messages {
        var total = 0
        var smsCount = 0
        var mmsCount = 0
        val conversations = HashSet<String>()
        forEachJsonBackup(uri) { message ->
            total++
            when (message.backupType) {
                BackupType.SMS -> smsCount++
                BackupType.MMS -> mmsCount++
                BackupType.APP -> Unit
            }
            message.conversationKey?.let(conversations::add)
        }
        if (total == 0) invalidBackup("The backup is empty")
        return BackupFile.Messages(
            messages = emptyList(),
            sourceUri = uri,
            counts = BackupCounts(sms = smsCount, mms = mmsCount, conversations = conversations.size),
        )
    }

    private fun forEachJsonBackup(uri: Uri, onMessage: (MessagesBackup) -> Unit) {
        val stream = context.contentResolver.openInputStream(uri) ?: invalidBackup("Cannot open $uri")
        try {
            stream.bufferedReader().use { reader ->
                forEachJsonArrayElement(reader) { element ->
                    onMessage(backupJson.decodeFromString(MessagesBackup.serializer(), element))
                }
            }
        } catch (e: InvalidBackupException) {
            throw e
        } catch (e: SerializationException) {
            invalidBackup("Not a message backup", e)
        } catch (e: IllegalArgumentException) {
            invalidBackup("Not a message backup", e)
        } catch (e: IOException) {
            invalidBackup("Cannot read message backup", e)
        }
    }

    /** Counts what was written and what failed, and turns that into an [ImportResult]. */
    internal class Tally {
        private var imported = 0
        private var failed = 0

        /** [write] returns false for a message it chose to skip. */
        fun attempt(write: () -> Boolean) {
            try {
                if (write()) imported++
            } catch (_: Exception) {
                failed++
            }
        }

        /** Counts only a failure: stars and settings are not messages restored. */
        fun attemptQuietly(write: () -> Unit) {
            try {
                write()
            } catch (_: Exception) {
                failed++
            }
        }

        fun result() = when {
            imported == 0 && failed == 0 -> ImportResult.IMPORT_NOTHING_NEW
            failed > 0 && imported > 0 -> ImportResult.IMPORT_PARTIAL
            failed > 0 -> ImportResult.IMPORT_FAIL
            else -> ImportResult.IMPORT_OK
        }
    }

    companion object {
        private val backupJson = Json { ignoreUnknownKeys = true }
    }
}

private fun invalidBackup(message: String, cause: Throwable? = null): Nothing =
    throw InvalidBackupException(message, cause)

private fun normalizeForPlatform(message: MessagesBackup): MessagesBackup = if (isUpsideDownCakePlus()) {
    // Android 14 drops messages whose subscriptionId this device does not have (#191).
    when (message) {
        is SmsBackup -> message.copy(subscriptionId = -1)
        is MmsBackup -> message.copy(subscriptionId = -1)
        is AppBackup -> message
    }
} else {
    message
}

private object SmsXmlReader {
    private const val BYTE_ORDER_MARK = "\uFEFF"

    fun read(input: InputStream, writer: MessagesWriter, tally: MessagesImporter.Tally) {
        input.bufferedReader().use { reader ->
            val parser = Xml.newPullParser().apply { setInput(reader) }
            try {
                parser.nextTag()
                parser.require(XmlPullParser.START_TAG, null, "smses")
            } catch (e: org.xmlpull.v1.XmlPullParserException) {
                invalidBackup("Not an SMS backup", e)
            } catch (e: IOException) {
                invalidBackup("Not an SMS backup", e)
            }
            var depth = 1
            while (depth != 0) {
                when (parser.next()) {
                    XmlPullParser.END_TAG -> depth--
                    XmlPullParser.START_TAG -> depth++
                    XmlPullParser.END_DOCUMENT -> invalidBackup("Truncated SMS backup")
                }
                if (parser.eventType != XmlPullParser.START_TAG) continue
                if (parser.name == "sms") {
                    tally.attempt {
                        writer.writeSmsMessage(readSmsTag(parser))
                        true
                    }
                } else {
                    skipXmlTag(parser)
                }
            }
        }
    }

    private fun readSmsTag(parser: XmlPullParser): SmsBackup {
        parser.require(XmlPullParser.START_TAG, null, "sms")
        val address = parser.getAttributeValue(null, "address")?.takeIf { it.isNotBlank() }
            ?: invalidBackup("Missing SMS address")
        val date = parser.getAttributeValue(null, "date")?.toLongOrNull()
            ?: invalidBackup("Invalid SMS date")
        val type = parser.getAttributeValue(null, "type")?.toIntOrNull()
            ?: invalidBackup("Invalid SMS type")
        return SmsBackup(
            subscriptionId = 0,
            address = address,
            body = parser.getAttributeValue(null, "body"),
            date = date,
            dateSent = parser.getAttributeValue(null, "date_sent")?.toLongOrNull() ?: date,
            locked = parser.getAttributeValue(null, "locked")?.toIntOrNull() ?: 0,
            protocol = parser.getAttributeValue(null, "protocol"),
            read = parser.getAttributeValue(null, "read")?.toIntOrNull() ?: 1,
            status = parser.getAttributeValue(null, "status")?.toIntOrNull() ?: -1,
            type = type,
            serviceCenter = parser.getAttributeValue(null, "service_center"),
        )
    }

    private fun skipXmlTag(parser: XmlPullParser) {
        check(parser.eventType == XmlPullParser.START_TAG) { "Expected START_TAG before skip, got ${parser.eventType}" }
        var depth = 1
        while (depth != 0) {
            when (parser.next()) {
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_DOCUMENT -> invalidBackup("Truncated SMS backup")
            }
        }
    }

    fun startsWithXml(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            val first = reader.readLine()?.removePrefix(BYTE_ORDER_MARK)?.trimStart().orEmpty()
            first.startsWith("<?xml", ignoreCase = true) || first.startsWith("<smses", ignoreCase = true)
        }
    }.getOrNull() == true
}

/**
 * Streams top-level elements out of a JSON array without buffering the entire file in memory.
 * Throws [InvalidBackupException] when the root is not a JSON array or ends before closing `]`.
 */
internal fun forEachJsonArrayElement(reader: Reader, onElement: (String) -> Unit) {
    if (nextNonWhitespace(reader, allowBom = true) != '['.code) invalidBackup("Not a JSON backup array")
    var first = nextNonWhitespace(reader)
    if (first == ']'.code) {
        if (nextNonWhitespace(reader) != -1) invalidBackup("Unexpected trailing content")
        return
    }
    var done = false
    while (!done) {
        onElement(readJsonObject(reader, first))
        when (nextNonWhitespace(reader)) {
            ','.code -> first = nextNonWhitespace(reader)
            ']'.code -> {
                if (nextNonWhitespace(reader) != -1) invalidBackup("Unexpected trailing content")
                done = true
            }
            else -> invalidBackup("Malformed JSON backup array")
        }
    }
}

private fun nextNonWhitespace(reader: Reader, allowBom: Boolean = false): Int {
    var ch = reader.read()
    while (ch != -1) {
        val c = ch.toChar()
        if (!(allowBom && c == '\uFEFF') && !c.isWhitespace()) return ch
        ch = reader.read()
    }
    return -1
}

private fun readJsonObject(reader: Reader, first: Int): String {
    if (first != '{'.code) invalidBackup("Expected JSON object in backup array")
    val element = StringBuilder()
    var current = first
    var depth = 0
    var inString = false
    var escaped = false
    var closed = false
    while (current != -1 && !closed) {
        val c = current.toChar()
        element.append(c)
        if (inString) {
            when {
                escaped -> escaped = false
                c == '\\' -> escaped = true
                c == '"' -> inString = false
            }
        } else {
            depth += jsonObjectDepthDelta(c)
            if (c == '"') inString = true else if (c == '}' && depth == 0) closed = true
        }
        if (!closed) current = reader.read()
    }
    if (!closed) invalidBackup("Truncated JSON backup element")
    return element.toString()
}

private fun jsonObjectDepthDelta(c: Char): Int = when (c) {
    '{' -> 1
    '}' -> -1
    else -> 0
}

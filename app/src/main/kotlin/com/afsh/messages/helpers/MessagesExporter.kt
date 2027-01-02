package com.afsh.messages.helpers

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.afsh.messages.models.MessagesBackup
import kotlinx.serialization.json.Json
import java.io.IOException

enum class ExportOutcome { EXPORTED, NOTHING_TO_EXPORT, FAILED }

/**
 * Writes the chosen kinds of messages, and what the app keeps about them (see [AppStateBackup]), to a JSON backup
 * (30 · Export / options). Streams one message at a time so large MMS histories do not OOM. Call off the main thread.
 */
class MessagesExporter(private val context: Context) {

    fun export(uri: Uri, sms: Boolean, mms: Boolean): ExportOutcome {
        var outcome = ExportOutcome.FAILED
        try {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Cannot open output stream for $uri")
            var written = 0
            stream.bufferedWriter().use { writer ->
                MessagesReader(context).forEachMessageToExport(getSms = sms, getMms = mms) { message ->
                    if (written == 0) writer.write("[") else writer.write(",")
                    writer.write(backupJson.encodeToString(MessagesBackup.serializer(), message))
                    written++
                }
                if (written > 0) {
                    writer.write(",")
                    val stateBackup = AppStateBackup(context).capture()
                    writer.write(backupJson.encodeToString(MessagesBackup.serializer(), stateBackup))
                    writer.write("]")
                }
            }
            outcome = if (written == 0) ExportOutcome.NOTHING_TO_EXPORT else ExportOutcome.EXPORTED
        } catch (expected: Throwable) { // OutOfMemoryError included: a huge history must not crash the app.
            Log.w("MessagesExporter", "The backup could not be written", expected)
            outcome = ExportOutcome.FAILED
        }
        if (outcome != ExportOutcome.EXPORTED) {
            // An empty or partial file is worse than none.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        }
        return outcome
    }

    private companion object {
        val backupJson = Json { encodeDefaults = true }
    }
}

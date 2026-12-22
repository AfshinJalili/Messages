package com.afsh.messages.helpers

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream

enum class ExportOutcome { EXPORTED, NOTHING_TO_EXPORT, FAILED }

/**
 * Writes the chosen kinds of messages, and what the app keeps about them (see [AppStateBackup]), to a JSON backup
 * (30 · Export / options). Call off the main thread.
 */
class MessagesExporter(private val context: Context) {

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    fun export(uri: Uri, sms: Boolean, mms: Boolean): ExportOutcome {
        var outcome = ExportOutcome.FAILED
        try {
            MessagesReader(context).getMessagesToExport(getSms = sms, getMms = mms) { messages ->
                if (messages.isEmpty()) {
                    outcome = ExportOutcome.NOTHING_TO_EXPORT
                    return@getMessagesToExport
                }
                context.contentResolver.openOutputStream(uri)!!.buffered().use {
                    Json { encodeDefaults = true }.encodeToStream(messages + AppStateBackup(context).capture(), it)
                }
                outcome = ExportOutcome.EXPORTED
            }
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
}

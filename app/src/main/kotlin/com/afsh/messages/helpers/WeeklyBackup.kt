package com.afsh.messages.helpers

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.afsh.messages.extensions.config
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Writes a backup into the chosen folder once a week, when the app is opened, and keeps the newest few. */
class WeeklyBackup(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    private val config = context.config

    /** Blocking. */
    fun runIfDue() {
        if (config.weeklyBackupFolder.isNotEmpty() && clock() - config.lastWeeklyBackup >= WEEK_MS) run()
    }

    /** Blocking. Whether a backup was written. */
    @Suppress("TooGenericExceptionCaught") // Boundary: DocumentFile/SAF providers throw varied RuntimeExceptions.
    fun run(): Boolean = try {
        val folder = DocumentFile.fromTreeUri(context, config.weeklyBackupFolder.toUri())
        // The day in the name, so the files sort by date in any file manager.
        val name = "$PREFIX${SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date(clock()))}.json"
        val file = folder?.createFile("application/json", name)
        val outcome = file?.let { MessagesExporter(context).export(it.uri, sms = true, mms = true) }
        if (outcome != ExportOutcome.EXPORTED) {
            Log.w("WeeklyBackup", "The weekly backup could not be written")
            false
        } else {
            config.lastWeeklyBackup = clock()
            folder.listFiles()
                .filter { it.name.orEmpty().startsWith(PREFIX) }
                .sortedByDescending { it.name }
                .drop(KEPT_FILES)
                .forEach { it.delete() }
            true
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("WeeklyBackup", "The weekly backup failed", e)
        false
    }

    private companion object {
        val WEEK_MS = TimeUnit.DAYS.toMillis(DAYS_PER_WEEK.toLong())
        const val PREFIX = "messages-"
        const val KEPT_FILES = 3
    }
}

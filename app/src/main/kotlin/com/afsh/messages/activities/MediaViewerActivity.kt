package com.afsh.messages.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.core.net.toUri
import com.afsh.commons.extensions.getMyFileUri
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.extensions.toast
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import com.afsh.messages.extensions.launchViewIntent
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.media.MediaEvent
import com.afsh.messages.ui.media.MediaItem
import com.afsh.messages.ui.media.MediaViewerScreen
import com.afsh.messages.ui.afshTextScale
import java.io.File
import java.util.UUID

/** 45 · Media / full screen. Always dark (R1-04), whatever the app theme. */
class MediaViewerActivity : ComposePageActivity() {
    private val items by lazy {
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
        if (sessionId != null) {
            synchronized(sessions) { sessions[sessionId].orEmpty() }
        } else {
            emptyList()
        }
    }
    private val initial by lazy { intent.getIntExtra(EXTRA_INITIAL, 0) }
    private var savingIndex = NO_SAVING_INDEX

    private val saveTo = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = result.data?.data
        val index = savingIndex
        savingIndex = NO_SAVING_INDEX
        val item = items.getOrNull(index)
        if (result.resultCode == Activity.RESULT_OK && target != null && item != null) copy(item, target)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savingIndex = savedInstanceState?.getInt(SAVED_SAVING_INDEX, NO_SAVING_INDEX) ?: NO_SAVING_INDEX
        if (items.isEmpty()) finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(SAVED_SAVING_INDEX, savingIndex)
    }

    @Composable
    override fun Page() = AfshTheme(dark = true, textScale = afshTextScale()) {
        MediaViewerScreen(items, initial, ::onEvent)
    }

    private fun onEvent(event: MediaEvent) {
        when (event) {
            MediaEvent.Close -> finish()
            is MediaEvent.Save -> {
                savingIndex = items.indexOf(event.item)
                saveTo.launch(
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(event.item.mimetype)
                        .putExtra(Intent.EXTRA_TITLE, event.item.fileName()),
                )
            }
            is MediaEvent.Share -> share(event.item)
            is MediaEvent.Details -> startActivity(MessageDetailsActivity.intent(this, event.item.facts))
            is MediaEvent.OpenElsewhere -> launchViewIntent(event.item.uri.toUri(), event.item.mimetype, event.item.filename)
        }
    }

    private fun copy(item: MediaItem, target: Uri) = ensureBackgroundThread {
        try {
            contentResolver.openInputStream(item.uri.toUri()).use { input ->
                contentResolver.openOutputStream(target).use { output -> checkNotNull(input).copyTo(checkNotNull(output)) }
            }
            runOnUiThread { toast(R.string.media_saved) }
        } catch (e: Exception) {
            runOnUiThread { showErrorToast(e) }
        }
    }

    /** MMS parts are only readable with SMS access, so another app gets a copy through our FileProvider. */
    private fun share(item: MediaItem) = ensureBackgroundThread {
        try {
            val sharedRoot = File(cacheDir, SHARED_DIR).apply { mkdirs() }
            pruneStaleSharedFiles(sharedRoot)
            val uniqueDir = File(sharedRoot, UUID.randomUUID().toString()).apply { mkdirs() }
            val file = File(uniqueDir, item.fileName())
            contentResolver.openInputStream(item.uri.toUri()).use { input -> file.outputStream().use { checkNotNull(input).copyTo(it) } }
            val send = Intent(Intent.ACTION_SEND)
                .setType(item.mimetype)
                .putExtra(Intent.EXTRA_STREAM, getMyFileUri(file))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            runOnUiThread {
                if (!isDestroyed && !isFinishing) startActivity(Intent.createChooser(send, null))
            }
        } catch (e: Exception) {
            runOnUiThread { showErrorToast(e) }
        }
    }

    private fun pruneStaleSharedFiles(sharedRoot: File) {
        val cutoff = System.currentTimeMillis() - SHARED_FILE_MAX_AGE_MS
        sharedRoot.listFiles()?.forEach { entry ->
            if (entry.lastModified() < cutoff) entry.deleteRecursively()
        }
    }

    private fun MediaItem.fileName(): String = sanitizeShareFileName(filename.ifEmpty { uri.substringAfterLast('/') })

    companion object {
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_INITIAL = "initial"
        private const val SAVED_SAVING_INDEX = "saving_index"
        private const val NO_SAVING_INDEX = -1
        private const val MAX_SESSIONS = 4
        private const val SESSION_LOAD_FACTOR = 0.75f
        private const val SHARED_FILE_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val MAX_SHARE_NAME_LENGTH = 80
        // Under cache/attachments/, which provider_paths.xml shares.
        private const val SHARED_DIR = "attachments/shared"
        private val UNSAFE_NAME_CHARS = Regex("[^A-Za-z0-9._\\-\\u0600-\\u06FF ]")

        // Avoids TransactionTooLargeException on media-heavy threads; capped so old lists are released.
        private val sessions =
            object : LinkedHashMap<String, List<MediaItem>>(MAX_SESSIONS, SESSION_LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<MediaItem>>?): Boolean =
                size > MAX_SESSIONS
        }

        internal fun sanitizeShareFileName(raw: String): String {
            val base = raw.substringAfterLast('/').substringAfterLast('\\')
            if (base == "." || base == "..") return "media"
            val cleaned = UNSAFE_NAME_CHARS
                .replace(base.replace("..", "_"), "_")
                .trim(' ', '.')
                .take(MAX_SHARE_NAME_LENGTH)
            return cleaned.ifEmpty { "media" }
        }

        fun intent(context: Context, items: List<MediaItem>, initial: Int): Intent {
            val sessionId = UUID.randomUUID().toString()
            synchronized(sessions) { sessions[sessionId] = items.toList() }
            return Intent(context, MediaViewerActivity::class.java)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_INITIAL, initial)
        }
    }
}

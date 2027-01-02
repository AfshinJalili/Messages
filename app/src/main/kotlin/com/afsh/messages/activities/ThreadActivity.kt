package com.afsh.messages.activities

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.net.toUri
import com.afsh.commons.extensions.toast
import com.afsh.commons.helpers.PERMISSION_READ_PHONE_STATE
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.AppPalette
import com.afsh.messages.helpers.afshPalette
import com.afsh.messages.helpers.ChatLock
import com.afsh.messages.helpers.IS_RECYCLE_BIN
import com.afsh.messages.helpers.OPEN_MANAGE_PEOPLE
import com.afsh.messages.helpers.OPEN_THREAD_SEARCH
import com.afsh.messages.helpers.SEARCHED_MESSAGE_ID
import com.afsh.messages.helpers.SEARCHED_MESSAGE_IS_MMS
import com.afsh.messages.helpers.THREAD_ATTACHMENT_URIS
import com.afsh.messages.helpers.THREAD_ID
import com.afsh.messages.helpers.THREAD_NUMBER
import com.afsh.messages.helpers.THREAD_TEXT
import com.afsh.messages.helpers.THREAD_TITLE
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.models.Message
import com.afsh.messages.ui.AfshSystemBars
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.afshDark
import com.afsh.messages.ui.afshTextScale
import com.afsh.messages.ui.components.ConversationSwitch
import com.afsh.messages.ui.thread.NextUnreadThread
import com.afsh.messages.ui.thread.ThreadRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The conversation screen's Android shell: lifecycle, window insets, intents, permissions, activity results and
 * Back. Everything else belongs to one part of the [visit] (see [ThreadVisit]).
 */
class ThreadActivity : SimpleActivity(), UndoDeletion.UndoHost {
    /** The conversation the lifecycle, intents and results drive. Replaced in place by [switchVisit]. */
    private var currentVisit: ThreadVisit? = null
    private val visit: ThreadVisit
        get() = currentVisit ?: ThreadVisit(this).also { currentVisit = it }
    private val holder get() = visit.holder

    /** The conversation on screen. It trails [visit] while a pulled-up next conversation loads its first page. */
    private var shownVisit by mutableStateOf<ThreadVisit?>(null)

    /** Whether the last in-place switch came from pulling up into the next unread conversation. */
    private var switchRises = false

    /** A locked conversation whose code has not been given: nothing of it shows. */
    private var covered by mutableStateOf(false)
    private var askingForCode = false
    private var unlockedHere = false
    private val askForCode = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        askingForCode = false
        if (result.resultCode == RESULT_OK) {
            unlockedHere = true
            covered = false
        } else {
            finish()
        }
    }

    private var darkTheme by mutableStateOf(false)
    private var palette by mutableStateOf(AppPalette.BLUE)
    private var textScale by mutableFloatStateOf(1f)

    @VisibleForTesting
    internal val snackbarHost = SnackbarHostState()
    @VisibleForTesting
    internal val shownThreadId get() = visit.threadId
    @VisibleForTesting
    internal val nextUnreadThreadId get() = holder.ui.nextUnread?.threadId
    @VisibleForTesting
    internal val timelineItems get() = holder.ui.items
    @VisibleForTesting
    internal val timelineSettledAtBottom get() = holder.listAtBottom && !holder.listScrolling

    internal val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            holder.back()
        }
    }

    /** The whole screen is one Compose tree; this view also posts the read-state checks. */
    internal val root by lazy { ComposeView(this) }

    internal val sendLater = registerForActivityResult(SendLaterActivity.Contract()) { chosen ->
        if (chosen != null) visit.composer.onSendTimeChosen(chosen)
    }
    /** The message a reminder time is being picked for. */
    internal var reminderFor: Pair<Message, String>? = null
    internal val pickReminderTime = registerForActivityResult(SendLaterActivity.Contract()) { chosen ->
        val (message, title) = reminderFor ?: return@registerForActivityResult
        if (chosen != null) setReminder(message, title, chosen.millis)
    }
    internal val forward = registerForActivityResult(ForwardActivity.Contract()) { count ->
        if (count != null) sayForwarded(count)
    }
    internal val editScheduled = registerForActivityResult(ScheduledMessageActivity.Contract()) { result ->
        result?.let { (messageId, decision) -> visit.composer.onScheduledDecision(messageId, decision) }
    }
    internal val dictate = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        visit.composer.dictated(result.data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val incomingThreadId = intent.getLongExtra(THREAD_ID, 0L)
        val incomingRecycleBin = intent.getBooleanExtra(IS_RECYCLE_BIN, false)
        if (incomingThreadId == visit.threadId && incomingRecycleBin == visit.isRecycleBin) {
            setIntent(intent)
            applyIntentActions(intent)
            return
        }
        // Swap the visit in place instead of finish() + startActivity(): on API 36+, launching a
        // singleTop activity while it is finishing is skipped as a pre-destroyed transaction.
        switchVisit(intent, rises = false)
    }

    /**
     * Opens [next] in place of this conversation, rising from the bottom. Synchronous, so the pulled-up
     * conversation hands over in the same frame instead of springing back while an intent round-trips.
     */
    internal fun openNextUnread(next: NextUnreadThread) {
        val intent = Intent(this, ThreadActivity::class.java)
            .putExtra(THREAD_ID, next.threadId)
            .putExtra(THREAD_TITLE, next.title)
        if (next.phoneNumber.isNotEmpty()) intent.putExtra(THREAD_NUMBER, next.phoneNumber)
        switchVisit(intent, rises = true)
    }

    internal fun isCurrentVisit(candidate: ThreadVisit): Boolean = currentVisit === candidate

    /**
     * Opens the same contact's conversation on [number] in place of this one, with [text] and [attachments] to send.
     */
    internal fun openNumber(
        threadId: Long,
        title: String,
        number: String,
        text: String,
        attachments: List<String>,
        clearPrevious: Boolean = false,
    ) {
        val intent = Intent(this, ThreadActivity::class.java)
            .putExtra(THREAD_ID, threadId)
            .putExtra(THREAD_TITLE, title)
            .putExtra(THREAD_NUMBER, number)
        if (text.isNotEmpty()) intent.putExtra(THREAD_TEXT, text)
        if (attachments.isNotEmpty()) {
            intent.putParcelableArrayListExtra(THREAD_ATTACHMENT_URIS, attachments.mapTo(ArrayList()) { it.toUri() })
        }
        switchVisit(intent, rises = false, clearPrevious = clearPrevious)
    }

    private fun switchVisit(newIntent: Intent, rises: Boolean, clearPrevious: Boolean = false) {
        val previous = visit
        val wasVisible = previous.isVisible
        if (clearPrevious) previous.holder.clearMessage()
        if (wasVisible) previous.pause()
        previous.destroy()
        setIntent(newIntent)

        val next = ThreadVisit(this)
        currentVisit = next
        covered = needsCode()
        backCallback.isEnabled = next.holder.handlesBack
        newIntent.getStringExtra(THREAD_TITLE)?.let { next.holder.showTitle(it) }
        next.startObserving()
        next.showFacts()
        if (wasVisible) showVisit()
        handlePermission(PERMISSION_READ_PHONE_STATE) { granted ->
            if (granted) open(savedInstanceState = null) else finish()
        }
        if (rises) showWhenLoaded(next) else show(next, rises = false)
    }

    /**
     * Keeps the pulled-up conversation on screen until [next] has its first page, so the next one rises in
     * with its messages instead of an empty timeline. Gives up waiting after [FIRST_PAGE_WAIT_MS].
     */
    private fun showWhenLoaded(next: ThreadVisit) {
        lifecycleScope.launch {
            withTimeoutOrNull(FIRST_PAGE_WAIT_MS) {
                snapshotFlow { next.holder.ui.items.isNotEmpty() || next.holder.ui.empty }.first { it }
            }
            // Another switch may have replaced [next] meanwhile; that one shows itself.
            if (currentVisit === next) show(next, rises = true)
        }
    }

    private fun show(visit: ThreadVisit, rises: Boolean) {
        switchRises = rises
        shownVisit = visit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        visit.data.newOnOpen = savedInstanceState?.getLongArray(SAVED_NEW_ON_OPEN)?.toSet()
        askingForCode = savedInstanceState?.getBoolean(SAVED_ASKING_FOR_CODE) ?: false
        // The camera may outlive this process; its result comes back to the recreated screen.
        savedInstanceState?.getString(SAVED_CAPTURED_IMAGE)?.let { visit.composer.capturedImageUri = it.toUri() }
        shownVisit = visit
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, backCallback)
        refreshAfshTheme()
        root.setContent {
            AfshTheme(dark = darkTheme, textScale = textScale, palette = palette) {
                AfshSystemBars(window)
                shownVisit?.let { onScreen ->
                    ConversationSwitch(onScreen, rises = switchRises) { shown ->
                        ThreadRoute(shown.holder, snackbarHost, sendOnEnter = config.sendOnEnter)
                    }
                }
                if (covered) Surface(Modifier.fillMaxSize()) {}
            }
        }
        // Keeps the side padding for display cutouts; the composer pads itself for the keyboard and navigation bar.
        setupEdgeToEdge()

        covered = needsCode()
        if (intent.extras == null) {
            toast(com.afsh.commons.R.string.unknown_error_occurred)
            finish()
            return
        }
        intent.getStringExtra(THREAD_TITLE)?.let { holder.showTitle(it) }

        visit.startObserving()
        handlePermission(PERMISSION_READ_PHONE_STATE) { granted ->
            if (granted) open(savedInstanceState) else finish()
        }
        visit.showFacts()
    }

    private fun needsCode() = !ChatLock.open && ChatLock.from(this).isLocked(visit.threadId)

    /** The visit comes on screen; a locked conversation only after its code, which a page in front asks for. */
    private fun showVisit() {
        if (!covered) {
            visit.publish()
            visit.resume()
        } else if (!askingForCode && !isFinishing) {
            askingForCode = true
            askForCode.launch(LockedChatsActivity.unlockIntent(this))
        }
    }

    /** Text and attachments from before a recreation win over the intent extras. */
    private fun open(savedInstanceState: Bundle?) {
        val restoredAttachments = savedInstanceState?.getStringArrayList(SAVED_COMPOSER_ATTACHMENTS).orEmpty().map(String::toUri)
        visit.composer.restore(savedInstanceState?.getString(SAVED_COMPOSER_TEXT), restoredAttachments)
        visit.loader.load {
            applyIntentActions(intent)
        }
    }

    private fun applyIntentActions(intent: Intent) {
        val searchedMessageId = intent.getLongExtra(SEARCHED_MESSAGE_ID, -1L)
        val searchedIsMms = intent.getBooleanExtra(SEARCHED_MESSAGE_IS_MMS, false)
        intent.removeExtra(SEARCHED_MESSAGE_ID)
        if (searchedMessageId != -1L) visit.loader.jumpTo(searchedMessageId, searchedIsMms)
        visit.askToForward()
        if (intent.getBooleanExtra(OPEN_THREAD_SEARCH, false)) {
            intent.removeExtra(OPEN_THREAD_SEARCH)
            holder.openSearch()
        }
        if (intent.getBooleanExtra(OPEN_MANAGE_PEOPLE, false)) {
            intent.removeExtra(OPEN_MANAGE_PEOPLE)
            if (visit.people.participants.isNotEmpty() && !holder.people.open) visit.managePeople.toggle()
        }
    }

    override fun onStart() {
        super.onStart()
        covered = needsCode()
        visit.loader.started()
    }

    override fun onResume() {
        super.onResume()
        refreshAfshTheme()
        // mute and starring can change on other screens
        visit.showFacts()
        showVisit()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && visit.isVisible) visit.loader.postReadCheck()
    }

    override fun onPause() {
        super.onPause()
        // Behind the code page the visit never came on screen: it has nothing read and no draft to save.
        if (visit.isVisible) visit.pause()
    }

    override fun onStop() {
        super.onStop()
        if (!covered) visit.composer.saveDraft()
    }

    override fun onDestroy() {
        super.onDestroy()
        visit.destroy()
        // The list of locked chats underneath stays open; any other way in locks them again.
        if (isFinishing && unlockedHere && !intent.getBooleanExtra(FROM_LOCKED_CHATS, false)) ChatLock.open = false
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SAVED_COMPOSER_TEXT, holder.text)
        // Compressed copies live in the cache; the originals are re-added and compressed again.
        outState.putStringArrayList(SAVED_COMPOSER_ATTACHMENTS, ArrayList(holder.attachments.map { it.id }))
        visit.data.newOnOpen?.let { outState.putLongArray(SAVED_NEW_ON_OPEN, it.toLongArray()) }
        visit.composer.capturedImageUri?.let { outState.putString(SAVED_CAPTURED_IMAGE, it.toString()) }
        outState.putBoolean(SAVED_ASKING_FOR_CODE, askingForCode)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        super.onActivityResult(requestCode, resultCode, resultData)
        visit.composer.onResult(requestCode, resultCode, resultData)
    }

    override fun refreshAfterDeletion() = visit.deletion.refreshAfterDeletion()

    override fun showUndo(message: Int, durationMs: Int, onUndo: () -> Unit) = visit.deletion.showUndo(message, durationMs, onUndo)

    private fun refreshAfshTheme() {
        darkTheme = afshDark()
        palette = afshPalette()
        textScale = afshTextScale()
    }

    companion object {
        /** Opened from the list of locked chats, which asked for the code. */
        const val FROM_LOCKED_CHATS = "from_locked_chats"

        /** Enough for a cached first page on a slow phone; past it the next conversation rises anyway. */
        private const val FIRST_PAGE_WAIT_MS = 300L
        private const val SAVED_COMPOSER_TEXT = "composer_text"
        private const val SAVED_NEW_ON_OPEN = "new_on_open"
        private const val SAVED_COMPOSER_ATTACHMENTS = "composer_attachments"
        private const val SAVED_CAPTURED_IMAGE = "captured_image"
        private const val SAVED_ASKING_FOR_CODE = "asking_for_code"
    }
}

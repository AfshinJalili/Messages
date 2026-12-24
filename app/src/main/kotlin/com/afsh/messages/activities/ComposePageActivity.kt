package com.afsh.messages.activities

import android.os.Bundle
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.afsh.commons.helpers.isQPlus
import com.afsh.messages.helpers.AppPalette
import com.afsh.messages.helpers.afshPalette
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.helpers.NavBadges
import com.afsh.messages.helpers.UndoDeletion
import com.afsh.messages.ui.AfshSystemBars
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.TopDestination
import com.afsh.messages.ui.afshDark
import com.afsh.messages.ui.afshTextScale

/**
 * Hosts one Compose page in the AFSH theme. Pages share the pine app bar, so the status bar
 * keeps light icons; the theme and text size follow the app settings on every resume.
 *
 * Every Undo on the page, including deletion Undo from [UndoDeletion], shares [snackbarHost]. A new
 * offer settles the one it replaces, so an action is never left pending without its Undo.
 */
abstract class ComposePageActivity : SimpleActivity(), UndoDeletion.UndoHost {
    protected val snackbarHost = SnackbarHostState()
    private var darkTheme by mutableStateOf(false)
    private var palette by mutableStateOf(AppPalette.BLUE)
    private var textScale by mutableFloatStateOf(1f)
    private var undoJob: Job? = null
    private var undoSettle: (() -> Unit)? = null
    private var undoIsDeletion = false

    @Composable
    protected abstract fun Page()

    /** Reloads the page after a deletion commits or is undone. */
    protected open fun reload() {}

    /** Reloads the page whenever a matching [MessagingEvent] arrives while started. */
    protected fun reloadOnMessagingEvents(filter: (MessagingEvent) -> Boolean) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                MessagingEvents.events.collect { event ->
                    if (filter(event)) reload()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshTheme()
        setContentView(
            ComposeView(this).apply {
                setContent {
                    AfshTheme(dark = darkTheme, textScale = textScale, palette = palette) {
                        AfshSystemBars(window)
                        Page()
                    }
                }
            },
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // The bottom bar paints its own surface; a system scrim on top would double it.
        if (isQPlus()) window.isNavigationBarContrastEnforced = false
    }

    override fun onResume() {
        super.onResume()
        refreshTheme()
        NavBadges.refresh(this)
        if (isQPlus()) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !darkTheme
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the page commits a pending page action rather than dropping it, and its Undo goes
        // too. A pending deletion stays with UndoDeletion, which offers it again on the next screen.
        val settle = undoSettle.takeUnless { undoIsDeletion }
        undoJob?.cancel()
        undoSettle = null
        settle?.invoke()
    }

    override fun refreshAfterDeletion() = reload()

    /** Applies the app's light/dark and text size settings to the page; call after changing them. */
    protected fun refreshTheme() {
        darkTheme = afshDark()
        palette = afshPalette()
        textScale = afshTextScale()
    }

    /** Library pages sit under the Library destination of the primary navigation. */
    protected fun libraryNavigation() = PageNavigation(TopDestination.LIBRARY, ::navigateTo)

    /** Settings sub-pages keep the navigation with Settings active (R5-34). */
    protected fun settingsNavigation() = PageNavigation(TopDestination.SETTINGS, ::navigateTo)

    /** Clears pushed screens and brings Main forward on [destination] with the shared tab host. */
    protected open fun navigateTo(destination: TopDestination) {
        startActivity(MainActivity.topLevelIntent(this, destination))
    }

    /**
     * Hides [threadIds] at once and deletes them with [delete] once the Undo window closes. The
     * page must leave [UndoDeletion.threads] out of what it shows.
     */
    protected fun deleteConversationsWithUndo(threadIds: Collection<Long>, delete: (Long) -> Unit) {
        val ids = threadIds.toSet() - UndoDeletion.threads
        if (ids.isEmpty()) return
        UndoDeletion.threads.addAll(ids)
        reload()
        MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
        UndoDeletion.offer(
            this,
            undo = {
                UndoDeletion.threads.removeAll(ids)
                reload()
            },
            commit = { ids.forEach(delete) },
            completed = {
                UndoDeletion.threads.removeAll(ids)
                reload()
            },
        )
    }

    /** Offers Undo for a reversible action that runs [onTimeout] when the offer ends without Undo. */
    protected fun offerUndo(message: String, onUndo: () -> Unit, onTimeout: () -> Unit) {
        launchUndo(message, UNDO_DURATION_MS, onUndo, onTimeout, deletion = false)
    }

    override fun showUndo(message: Int, durationMs: Int, onUndo: () -> Unit): () -> Unit {
        val job = launchUndo(
            getString(message),
            durationMs.toLong(),
            onUndo,
            onTimeout = { UndoDeletion.commitNow(this) },
            deletion = true,
        )
        val settle = undoSettle
        // UndoDeletion dismisses its own snackbar when batches merge, time out or re-show; that is
        // not a replacement by another action, so the deletion must not commit early.
        return {
            job.cancel()
            if (undoSettle === settle) undoSettle = null
        }
    }

    private fun launchUndo(
        message: String,
        durationMs: Long,
        onUndo: () -> Unit,
        onTimeout: () -> Unit,
        deletion: Boolean,
    ): Job {
        undoJob?.cancel()
        undoSettle?.invoke()
        undoSettle = onTimeout
        undoIsDeletion = deletion
        return lifecycleScope.launch {
            snackbarHost.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(durationMs) {
                snackbarHost.showSnackbar(
                    message = message,
                    actionLabel = getString(com.afsh.commons.R.string.undo),
                    duration = SnackbarDuration.Indefinite,
                )
            }
            undoSettle = null
            if (result == SnackbarResult.ActionPerformed) onUndo() else onTimeout()
        }.also { undoJob = it }
    }

    private companion object {
        // The same window UndoDeletion gives a deletion.
        const val UNDO_DURATION_MS = 5000L
    }
}

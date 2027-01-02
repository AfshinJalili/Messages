package com.afsh.messages.helpers

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import com.google.android.material.snackbar.Snackbar
import com.afsh.commons.extensions.showErrorToast
import com.afsh.commons.helpers.ensureBackgroundThread
import com.afsh.messages.R
import java.util.concurrent.ConcurrentHashMap

/** Keep refreshes from restoring rows during the undo window and provider write. */
object UndoDeletion {
    var version = 0
        private set
    val threads: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    val messages: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    val spam: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    private val handler = Handler(Looper.getMainLooper())
    private val batches = mutableMapOf<Int, Batch>()

    private class Action(val undo: () -> Unit, val commit: () -> Unit, val completed: () -> Unit)
    private class Batch(val actions: MutableList<Action>, val timer: Runnable, val deadline: Long) {
        var dismiss: (() -> Unit)? = null
        var activity: java.lang.ref.WeakReference<Activity>? = null
    }

    fun offer(activity: Activity, undo: () -> Unit, commit: () -> Unit, completed: () -> Unit = {}) {
        val appContext = activity.applicationContext
        activity.runOnUiThread {
            version++
            val durationMs = (testUndoDurationMs ?: SWIPE_UNDO_DURATION_MS).toLong()
            val previous = batches.remove(activity.taskId)
            previous?.let { handler.removeCallbacks(it.timer); it.dismiss?.invoke() }
            val actions = previous?.actions ?: mutableListOf()
            actions.add(Action(undo, commit, completed))
            val taskId = activity.taskId
            val timer = Runnable {
                val batch = batches.remove(taskId)
                batch?.dismiss?.invoke()
                batch?.dismiss = null
                ensureBackgroundThread {
                    // Only an Exception undoes one action; an Error still crashes with its own report.
                    val outcomes = actions.map { action ->
                        val error = try {
                            action.commit()
                            null
                        } catch (e: Exception) {
                            e
                        }
                        action to error
                    }
                    handler.post {
                        version++
                        outcomes.forEach { (action, error) ->
                            if (error == null) {
                                action.completed()
                            } else {
                                action.undo()
                                appContext.showErrorToast(error)
                            }
                        }
                        val host = batch?.activity?.get()
                        batch?.activity = null
                        (host as? com.afsh.messages.activities.SimpleActivity)?.refreshAfterDeletion()
                        MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
                    }
                }
            }
            batches[taskId] = Batch(actions, timer, SystemClock.uptimeMillis() + durationMs)
            handler.postDelayed(timer, durationMs)
            attach(activity)
        }
    }

    /**
     * Commits the task's pending deletions now. Used when another action's Undo replaces this one, so a
     * delete never outlives its own Undo. Safe to call twice: the second call finds no batch.
     */
    fun commitNow(activity: Activity) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { commitNow(activity) }
            return
        }
        val batch = batches[activity.taskId] ?: return
        handler.removeCallbacks(batch.timer)
        batch.timer.run()
    }

    /** Preserve access to Undo when navigating or recreating an activity. */
    fun attach(activity: Activity) {
        val batch = batches[activity.taskId] ?: return
        val remaining = (batch.deadline - SystemClock.uptimeMillis()).toInt()
        if (remaining <= 0) return
        batch.activity = java.lang.ref.WeakReference(activity)
        batch.dismiss?.invoke()
        // Offers merge into one batch per task, so an Undo from an older snackbar must still undo
        // whatever is pending now instead of silently doing nothing.
        val undo: () -> Unit = {
            batches.remove(activity.taskId)?.let { current ->
                handler.removeCallbacks(current.timer)
                current.dismiss?.invoke()
                current.dismiss = null
                version++
                current.actions.asReversed().forEach { it.undo() }
                val host = current.activity?.get()
                current.activity = null
                (host as? com.afsh.messages.activities.SimpleActivity)?.refreshAfterDeletion()
                MessagingEvents.publish(MessagingEvent.ConversationsChanged(reconcile = true))
            }
        }
        batch.dismiss = (activity as? UndoHost)?.showUndo(R.string.items_deleted, remaining, undo)
            ?: Snackbar.make(activity.findViewById<View>(android.R.id.content), R.string.items_deleted, remaining)
                .setAction(com.afsh.commons.R.string.undo) { undo() }
                .also { it.show() }
                .let { snackbar -> { snackbar.dismiss() } }
    }

    /**
     * Screens with their own snackbar host (Compose) show the deletion Undo there, so one host owns
     * every undo and a newer one cannot hide an older one. Returns a dismiss callback.
     */
    interface UndoHost {
        fun showUndo(message: Int, durationMs: Int, onUndo: () -> Unit): () -> Unit
    }
}

package com.afsh.messages.activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afsh.messages.helpers.ScheduleRepeat
import com.afsh.messages.ui.schedule.ScheduleTarget
import com.afsh.messages.ui.schedule.SendLaterScreen
import com.afsh.messages.ui.schedule.defaultSendTime

/** 12 · Schedule / send later. Returns the chosen send time; the caller schedules. */
class SendLaterActivity : ComposePageActivity() {
    private val target by lazy {
        ScheduleTarget(intent.getStringExtra(EXTRA_TEXT).orEmpty(), intent.getStringExtra(EXTRA_RECIPIENT).orEmpty())
    }
    private val initial by lazy { intent.getLongExtra(EXTRA_TIME, 0L).takeIf { it > 0 } ?: defaultSendTime() }

    /** Null when the time is not for a message, so there is nothing to repeat. */
    private var repeat by mutableStateOf<ScheduleRepeat?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repeat = (savedInstanceState ?: intent.extras)?.repeat()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        repeat?.let { outState.putString(EXTRA_REPEAT, it.name) }
    }

    @Composable
    override fun Page() = SendLaterScreen(
        target,
        initial,
        onBack = ::finish,
        onSchedule = ::choose,
        repeat = repeat,
        onRepeat = { repeat = it },
    )

    private fun choose(millis: Long) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_TIME, millis).putExtra(EXTRA_REPEAT, repeat?.name))
        finish()
    }

    /**
     * Input: what is being scheduled, when it goes now if it already has a time, and how often it repeats (null to
     * not offer it). Output: the new time and rhythm, or null.
     */
    data class Request(val target: ScheduleTarget, val time: Long? = null, val repeat: ScheduleRepeat? = null)

    data class Chosen(val millis: Long, val repeat: ScheduleRepeat = ScheduleRepeat.NEVER)

    class Contract : ActivityResultContract<Request, Chosen?>() {
        override fun createIntent(context: Context, input: Request): Intent =
            Intent(context, SendLaterActivity::class.java)
                .putExtra(EXTRA_TEXT, input.target.text)
                .putExtra(EXTRA_RECIPIENT, input.target.recipient)
                .putExtra(EXTRA_TIME, input.time ?: 0L)
                .putExtra(EXTRA_REPEAT, input.repeat?.name)

        override fun parseResult(resultCode: Int, intent: Intent?): Chosen? =
            intent?.getLongExtra(EXTRA_TIME, 0L)?.takeIf { resultCode == Activity.RESULT_OK && it > 0 }
                ?.let { Chosen(it, intent.extras?.repeat() ?: ScheduleRepeat.NEVER) }
    }

    private companion object {
        const val EXTRA_TEXT = "text"
        const val EXTRA_RECIPIENT = "recipient"
        const val EXTRA_TIME = "time"
        const val EXTRA_REPEAT = "repeat"

        fun Bundle.repeat() =
            getString(EXTRA_REPEAT)?.let { name -> ScheduleRepeat.entries.firstOrNull { it.name == name } }
    }
}

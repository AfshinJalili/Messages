package com.afsh.messages

import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.helpers.MessagingEvent
import com.afsh.messages.helpers.MessagingEvents
import com.afsh.messages.receivers.MmsSentReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Collections

/** A send report without the message's uri still cleans up, and reports no outcome for a thread it cannot name. */
@RunWith(AndroidJUnit4::class)
class MmsSentReceiverChecks {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun aReportWithoutContentUriDeletesThePduAndPublishesNothing() {
        val pdu = File(context.cacheDir, "send.${SystemClock.uptimeMillis()}.dat").apply { writeText("pdu") }
        val report = Intent().putExtra("file_path", pdu.path)
        val seen = Collections.synchronizedList(ArrayList<MessagingEvent>())
        val collector = CoroutineScope(Dispatchers.Default).launch(start = CoroutineStart.UNDISPATCHED) {
            MessagingEvents.events.collect { seen += it }
        }
        try {
            val receiver = MmsSentReceiver()
            receiver.updateAndroidDatabase(context, report, RESULT_GENERIC_FAILURE)
            receiver.updateAppDatabase(context, report, RESULT_GENERIC_FAILURE)
            // Events arrive in order, so once this marker is seen nothing the receiver published is still in flight.
            val marker = MessagingEvent.ConversationsChanged(reconcile = false)
            MessagingEvents.publish(marker)
            val deadline = SystemClock.uptimeMillis() + 5_000
            while (marker !in seen && SystemClock.uptimeMillis() < deadline) Thread.yield()
            assertTrue("marker event never arrived", marker in seen)

            assertFalse("the sent PDU file was left in the cache", pdu.exists())
            val outcomes = seen.filter { it is MessagingEvent.SendFailed || it is MessagingEvent.MessageSent }
            assertEquals("no send outcome without a message uri", emptyList<MessagingEvent>(), outcomes)
        } finally {
            collector.cancel()
            pdu.delete()
        }
    }

    private companion object {
        const val RESULT_GENERIC_FAILURE = 1
    }
}

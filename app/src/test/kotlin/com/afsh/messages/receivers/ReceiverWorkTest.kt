package com.afsh.messages.receivers

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * A receiver that holds its broadcast with goAsync() must finish it even when its work throws, or the
 * system kills the process and the work (re-arming scheduled messages, say) stops halfway. Only
 * [goAsyncInBackground] calls goAsync(), and it finishes in a finally.
 */
class ReceiverWorkTest {

    @Test
    fun `only goAsyncInBackground holds a broadcast`() {
        val callers = File("src/main/kotlin/com/afsh/messages/receivers").listFiles().orEmpty()
            .filter { it.name != "ReceiverWork.kt" && it.readText().contains("goAsync()") }
            .map { it.name }
        assertEquals(emptyList<String>(), callers)
    }
}

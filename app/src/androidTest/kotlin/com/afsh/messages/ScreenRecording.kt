package com.afsh.messages

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Video of a flow, for what a still cannot show. tools/verify.sh pulls the files into
 * .scratch/qa/<branch>/recordings/. A recording is evidence, not a check: a device that cannot record fails nothing.
 */
object ScreenRecording {
    private const val DIRECTORY = "/data/local/tmp/recordings"
    private const val LIMIT_S = 90

    fun of(name: String, block: () -> Unit) {
        shell("mkdir -p $DIRECTORY")
        val recorder = start("screenrecord --time-limit $LIMIT_S --bit-rate 2000000 --size 540x1200 $DIRECTORY/$name.mp4")
        try {
            block()
        } finally {
            // Interrupted, it closes the file properly; its output ends once it has.
            shell("pkill -INT screenrecord")
            drain(recorder)
        }
    }

    private fun shell(command: String) = drain(start(command))

    private fun start(command: String): ParcelFileDescriptor =
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)

    private fun drain(output: ParcelFileDescriptor) {
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }
}

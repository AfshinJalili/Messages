package com.afsh.messages.demo

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.activities.ThreadActivity
import com.afsh.messages.demo.DemoDriver.context
import com.afsh.messages.demo.DemoDriver.device
import com.afsh.messages.demo.DemoDriver.fa
import com.afsh.messages.demo.DemoDriver.find
import com.afsh.messages.demo.DemoDriver.findOrNull
import com.afsh.messages.demo.DemoDriver.incoming
import com.afsh.messages.demo.DemoDriver.pause
import com.afsh.messages.demo.DemoDriver.record
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.THREAD_ID
import org.junit.Test
import org.junit.runner.RunWith

/** Taps a number in messages of different directions, and says which taps the number got. */
@RunWith(AndroidJUnit4::class)
class DemoProbe {
    @Test fun numbers() {
        val texts = listOf(
            "+989125551001" to "Call 0912 345 6789 now please",
            "+989125551002" to "به 0912 345 6789 زنگ بزن",
            "+989125551003" to "شماره‌ی تعمیرکار پکیج:\n0912 345 6789\nگفت فردا بعدازظهر وقت داره",
            "+989125551004" to "0912 345 6789",
        )
        texts.forEach { (sender, body) -> incoming(sender, body); pause(2500) }
        texts.forEachIndexed { index, (sender, body) ->
            record("probe$index") {
                context.startActivity(
                    Intent(context, ThreadActivity::class.java).putExtra(THREAD_ID, context.getThreadId(sender))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
                val bounds = find(body.take(5), 30_000).visibleBounds
                pause(2500)
                for (y in bounds.top + 25..bounds.bottom - 10 step 45) for (x in bounds.left + 20..bounds.right - 20 step 60) {
                    Log.i("DEMO", "probe$index tap $x,$y in $bounds")
                    device.click(x, y)
                    pause(900)
                    if (findOrNull(fa(com.afsh.messages.R.string.message_number), 300) != null) Log.i("DEMO", "probe$index number sheet")
                    if (findOrNull(fa(com.afsh.messages.R.string.message_details), 0) != null) Log.i("DEMO", "probe$index message sheet")
                    if (findOrNull(fa(com.afsh.messages.R.string.message_number), 0) != null || findOrNull(fa(com.afsh.messages.R.string.message_details), 0) != null) {
                        device.pressBack()
                        pause(700)
                    }
                }
            }
        }
    }
}

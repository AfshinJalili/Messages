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
    private fun sheet() = findOrNull(fa(com.afsh.messages.R.string.message_number), 1500) != null

    @Test fun numbers() {
        val texts = listOf(
            Triple("+989125551001", "Call 0912 345 6789 now please", "please"),
            Triple("+989125551002", "به 0912 345 6789 زنگ بزن", "زنگ بزن"),
            Triple("+989125551003", "شماره‌ی تعمیرکار پکیج:\n0912 345 6789\nگفت فردا بعدازظهر وقت داره", "تعمیرکار"),
            Triple("+989125551004", "شماره‌ی تعمیرکار پکیج:\n0912 345 6789\nگفت فردا بعدازظهر وقت داره", "تعمیرکار"),
        )
        texts.forEachIndexed { index, (sender, body) ->
            if (index == 3) repeat(9) { incoming(sender, "پیام پرکننده‌ی $it برای بلند شدن گفت‌وگو و امتحان پیمایش"); pause(700) }
            incoming(sender, body)
            pause(2000)
        }
        texts.forEachIndexed { index, (sender, _, word) ->
            record("probe$index") {
                context.startActivity(
                    Intent(context, ThreadActivity::class.java).putExtra(THREAD_ID, context.getThreadId(sender))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                )
                find(word, 30_000)
                pause(2500)
                if (index == 3) DemoDriver.swipe(600, 800)
                repeat(4) { attempt ->
                    val bounds = find(word).visibleBounds
                    val (x, y) = when (index) {
                        0 -> bounds.left + 150 to bounds.top + 27
                        1 -> bounds.centerX() to bounds.centerY()
                        else -> bounds.left + 125 to bounds.top + 90
                    }
                    Log.i("DEMO", "probe$index attempt $attempt dot=${attempt % 2 == 1} at $x,$y in $bounds")
                    if (attempt % 2 == 1) DemoDriver.tapAt(x, y) else device.click(x, y)
                    pause(1200)
                    val shown = sheet()
                    Log.i("DEMO", "probe$index attempt $attempt number sheet=$shown")
                    if (shown || findOrNull(fa(com.afsh.messages.R.string.message_details), 0) != null) device.pressBack()
                    pause(900)
                }
            }
        }
    }
}

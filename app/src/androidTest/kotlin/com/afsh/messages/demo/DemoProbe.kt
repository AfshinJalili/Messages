package com.afsh.messages.demo

import android.content.ContentValues
import android.content.Intent
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.afsh.messages.activities.MainActivity
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DemoProbe {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    @Test fun probe() {
        val rows = (0 until 6000).map { i ->
            ContentValues().apply {
                put(Telephony.Sms.ADDRESS, "+98912%07d".format(i % 300))
                put(Telephony.Sms.BODY, "پیام شماره $i — سلام، برای جمعه وقت داری؟")
                put(Telephony.Sms.DATE, System.currentTimeMillis() - i * 600_000L)
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.TYPE, if (i % 3 == 0) 2 else 1)
            }
        }
        val started = System.nanoTime()
        val inserted = context.contentResolver.bulkInsert(Telephony.Sms.CONTENT_URI, rows.toTypedArray())
        android.util.Log.i("DEMO", "inserted $inserted in ${(System.nanoTime() - started) / 1_000_000} ms")
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(25_000)
        device.executeShellCommand("mkdir -p /sdcard/demo")
        Thread { device.executeShellCommand("screenrecord --bit-rate 6000000 /sdcard/demo/probe.mp4") }.start()
        Thread.sleep(1500)
        repeat(4) { device.swipe(360, 1200, 360, 500, 12); Thread.sleep(700) }
        repeat(3) { device.swipe(360, 500, 360, 1200, 12); Thread.sleep(700) }
        device.click(360, 700)
        Thread.sleep(2500)
        repeat(3) { device.swipe(360, 500, 360, 1200, 12); Thread.sleep(600) }
        device.executeShellCommand("pkill -INT screenrecord")
        Thread.sleep(2500)
    }
}

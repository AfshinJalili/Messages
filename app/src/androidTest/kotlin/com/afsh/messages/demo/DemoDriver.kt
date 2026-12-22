package com.afsh.messages.demo

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import com.afsh.messages.activities.MainActivity
import com.afsh.messages.receivers.SmsReceiver
import java.io.File
import java.util.Locale

/** Drives the app as a hand would, with a dot where it touches, and records the screen of each scenario. */
object DemoDriver {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context: Context = instrumentation.targetContext
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    private val persian: Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(Locale("fa")) },
    )
    private const val DIR = "/sdcard/demo"
    private var dot: View? = null

    init {
        Configurator.getInstance().waitForIdleTimeout = 1500
    }

    fun fa(id: Int, vararg args: Any): String = persian.resources.getString(id, *args)

    fun home() {
        device.pressHome()
        pause(1200)
    }

    fun openInbox() {
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        // Android can drop a start from the background after the long seeding; the shell's start always counts.
        if (findOrNull(fa(com.afsh.messages.R.string.inbox_all), 20_000) == null) {
            device.executeShellCommand("am start --user 0 -n ${context.packageName}/com.afsh.messages.activities.MainActivity")
        }
        if (findOrNull(fa(com.afsh.messages.R.string.inbox_all), 90_000) == null) {
            Log.e("DEMO", "inbox did not open")
            device.takeScreenshot(File(context.cacheDir, "inbox.png"))
            File(context.cacheDir, "inbox.png").copyTo(File(context.getExternalFilesDir(null)!!, "FAIL-inbox.png"), overwrite = true)
            error("The inbox did not open")
        }
        pause(1500)
    }

    fun record(name: String, block: () -> Unit) {
        device.executeShellCommand("mkdir -p $DIR")
        val recorder = Thread { device.executeShellCommand("screenrecord --bit-rate 5000000 $DIR/$name.mp4") }.apply { start() }
        pause(1300)
        try {
            block()
            pause(1500)
            flushRecorder()
        } catch (e: Throwable) {
            Log.e("DEMO", "$name failed", e)
            device.takeScreenshot(File(context.cacheDir, "$name.png"))
            device.dumpWindowHierarchy(File(context.cacheDir, "$name.xml"))
            device.executeShellCommand("run-as ${context.packageName} cp cache/$name.xml cache/$name.dump")
            val dir = context.getExternalFilesDir(null)!!
            File(context.cacheDir, "$name.png").copyTo(File(dir, "FAIL-$name.png"), overwrite = true)
            File(context.cacheDir, "$name.xml").copyTo(File(dir, "FAIL-$name.xml"), overwrite = true)
            throw e
        } finally {
            device.executeShellCommand("pkill -INT screenrecord")
            recorder.join(8000)
        }
        Log.i("DEMO", "$name recorded")
    }

    fun pause(ms: Long) = SystemClock.sleep(ms)

    fun select(text: String): List<BySelector> = listOf(
        By.text(text), By.desc(text), By.textStartsWith(text), By.descStartsWith(text), By.textContains(text), By.descContains(text),
    )

    fun findOrNull(text: String, timeout: Long = 8000): UiObject2? {
        val until = SystemClock.uptimeMillis() + timeout
        while (true) {
            for (selector in select(text)) {
                val hit = runCatching { device.findObject(selector)?.takeIf { !it.visibleBounds.isEmpty } }.getOrNull()
                if (hit != null) return hit
            }
            if (SystemClock.uptimeMillis() > until) return null
            SystemClock.sleep(150)
        }
    }

    fun find(text: String, timeout: Long = 8000): UiObject2 = findOrNull(text, timeout) ?: error("Not on screen: $text")

    fun gone(text: String, timeout: Long = 8000) {
        val until = SystemClock.uptimeMillis() + timeout
        while (findOrNull(text, 0) != null) {
            check(SystemClock.uptimeMillis() < until) { "Still on screen: $text" }
            SystemClock.sleep(150)
        }
    }

    fun tap(text: String, timeout: Long = 8000) {
        find(text, timeout)
        // It may still be sliding in.
        pause(450)
        tapAt(find(text).visibleBounds)
    }

    /** Taps at once, without waiting for the screen to settle: for what counts down. */
    fun tapNow(text: String) {
        val before = Configurator.getInstance().waitForIdleTimeout
        Configurator.getInstance().waitForIdleTimeout = 0
        try {
            tapAt(find(text).visibleBounds)
        } finally {
            Configurator.getInstance().waitForIdleTimeout = before
        }
    }

    /** Writes what was copied into the field with focus. */
    fun paste() {
        device.pressKeyCode(android.view.KeyEvent.KEYCODE_PASTE)
        pause(900)
    }

    fun toTop() {
        repeat(3) { swipe(500, 1250, 10) }
    }

    fun tapRes(id: Int, vararg args: Any) = tap(fa(id, *args))

    fun tapAt(bounds: Rect) = tapAt(bounds.centerX(), bounds.centerY())

    fun tapAt(x: Int, y: Int) {
        showDot(x, y)
        pause(260)
        device.click(x, y)
        pause(180)
        hideDot()
        pause(500)
    }

    fun hold(text: String) = find(text).visibleBounds.let { holdAt(it.centerX(), it.centerY()) }

    fun holdAt(x: Int, y: Int) {
        showDot(x, y)
        pause(200)
        device.swipe(x, y, x, y, 160)
        hideDot()
        pause(700)
    }

    /** Fingers move up by default, so older rows of a list come in from below. */
    fun swipe(from: Int = 1150, to: Int = 500, steps: Int = 14, x: Int = 360) {
        showDot(x, from)
        val mover = Thread {
            repeat(steps) {
                moveDot(x, from + (to - from) * it / steps)
                SystemClock.sleep(5)
            }
        }.apply { start() }
        device.swipe(x, from, x, to, steps)
        mover.join()
        hideDot()
        pause(550)
    }

    /** A finger across a row at height [y]. */
    fun slide(from: Int, to: Int, y: Int, steps: Int = 26) {
        showDot(from, y)
        val mover = Thread {
            repeat(steps) {
                moveDot(from + (to - from) * it / steps, y)
                SystemClock.sleep(5)
            }
        }.apply { start() }
        device.swipe(from, y, to, y, steps)
        mover.join()
        hideDot()
        pause(400)
    }

    /** Pulls past the end of a conversation and lets go. */
    fun pullUp() {
        pause(300)
        swipe(1150, 250, 90)
    }

    /** Holds at [from], then moves to [to]: what a drag of something lifted looks like. */
    fun drag(from: Point, to: Point, steps: Int = 40) {
        showDot(from.x, from.y)
        val hold = android.view.ViewConfiguration.getLongPressTimeout().toLong()
        val mover = Thread {
            SystemClock.sleep(hold)
            repeat(steps) {
                moveDot(from.x + (to.x - from.x) * it / steps, from.y + (to.y - from.y) * it / steps)
                SystemClock.sleep(5)
            }
        }.apply { start() }
        device.drag(from.x, from.y, to.x, to.y, steps)
        mover.join()
        hideDot()
        pause(500)
    }

    /** Writes [text] a little at a time into the field with focus, as someone typing. */
    fun type(text: String) {
        val field = device.findObject(By.focused(true).clazz("android.widget.EditText")) ?: device.findObject(By.clazz("android.widget.EditText"))
        checkNotNull(field) { "No field to write in" }
        val before = field.text.orEmpty().takeIf { field.hint != it }.orEmpty()
        val step = (text.length / 22).coerceAtLeast(1)
        for (end in (step..text.length step step) + text.length) {
            runCatching { field.text = before + text.take(end) }
            pause(45)
        }
        pause(500)
    }

    /** The message field, which its hint names while it is empty. */
    fun tapComposer() {
        val field = device.findObjects(By.clazz("android.widget.EditText")).maxByOrNull { it.visibleBounds.bottom } ?: error("No composer")
        tapAt(field.visibleBounds)
        pause(700)
    }

    fun send() {
        tap(fa(com.afsh.messages.R.string.send_message))
        pause(900)
    }

    fun back() {
        device.pressBack()
        pause(900)
    }

    /** Scrolls a list until [text] is well inside it, then returns it. */
    fun scrollTo(text: String): UiObject2 {
        repeat(14) {
            findOrNull(text, 400)?.takeIf { it.visibleBounds.centerY() in 330..1230 }?.let { return it }
            swipe(1080, 560, 16)
        }
        error("Not in the list: $text")
    }

    fun tapRow(title: String) {
        scrollTo(title)
        pause(500)
        tapAt(scrollTo(title).visibleBounds)
    }

    fun holdRow(title: String) {
        scrollTo(title)
        pause(500)
        scrollTo(title).visibleBounds.let { holdAt(it.centerX(), it.centerY()) }
    }

    // region The dot under the finger

    private fun params(x: Int, y: Int): WindowManager.LayoutParams {
        val size = 76
        return WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x - size / 2
            this.y = y - size / 2
            alpha = 0.7f
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    private val windows get() = context.getSystemService(WindowManager::class.java)

    private fun showDot(x: Int, y: Int) = instrumentation.runOnMainSync {
        runCatching {
            val view = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0x99FF6D00.toInt())
                    setStroke(5, 0xFFFFFFFF.toInt())
                }
            }
            dot?.let { windows.removeViewImmediate(it) }
            windows.addView(view, params(x, y))
            dot = view
        }
    }

    /**
     * The encoder keeps its newest frames until more arrive, and drops them when it stops: a still screen would lose
     * its last change. This gives it more, with a speck nobody sees.
     */
    private fun flushRecorder() {
        val speck = View(context)
        val at = params(0, 0).apply { width = 2; height = 2; alpha = 0.02f }
        instrumentation.runOnMainSync {
            speck.setBackgroundColor(0xFF808080.toInt())
            runCatching { windows.addView(speck, at) }
        }
        repeat(60) { step ->
            instrumentation.runOnMainSync {
                at.x = step % 2
                runCatching { windows.updateViewLayout(speck, at) }
            }
            pause(40)
        }
        instrumentation.runOnMainSync { runCatching { windows.removeViewImmediate(speck) } }
        pause(600)
    }

    private fun moveDot(x: Int, y: Int) = instrumentation.runOnMainSync {
        dot?.let { view -> runCatching { windows.updateViewLayout(view, params(x, y)) } }
    }

    private fun hideDot() = instrumentation.runOnMainSync {
        dot?.let { view -> runCatching { windows.removeViewImmediate(view) } }
        dot = null
    }

    // endregion

    /** An SMS as the phone would hand it to the app: real PDUs through the app's own receiver. */
    fun incoming(sender: String, body: String, sim: Int = 1) {
        val intent = Intent(context, SmsReceiver::class.java)
            .putExtra("pdus", SmsPdu.deliver(sender, body).toTypedArray<Any>())
            .putExtra("format", "3gpp")
            .putExtra("subscription", sim)
        context.sendBroadcast(intent)
    }
}

/** Encodes SMS-DELIVER PDUs in UCS-2, split into parts when long. */
object SmsPdu {
    private var reference = 1

    fun deliver(sender: String, body: String): List<ByteArray> {
        if (body.length <= 70) return listOf(pdu(sender, body.toByteArray(Charsets.UTF_16BE), header = byteArrayOf()))
        val parts = body.chunked(67)
        val ref = reference++
        return parts.mapIndexed { index, part ->
            pdu(sender, part.toByteArray(Charsets.UTF_16BE), byteArrayOf(5, 0, 3, ref.toByte(), parts.size.toByte(), (index + 1).toByte()))
        }
    }

    private fun pdu(sender: String, text: ByteArray, header: ByteArray): ByteArray {
        val out = ArrayList<Byte>()
        out += 0
        out += if (header.isEmpty()) 0x04 else 0x44
        val number = sender.removePrefix("+")
        if (number.all { it.isDigit() }) {
            out += number.length.toByte()
            out += (if (sender.startsWith("+")) 0x91 else 0x81).toByte()
            number.padEnd(number.length + number.length % 2, 'F').chunked(2).forEach { out += ("" + it[1] + it[0]).toInt(16).toByte() }
        } else {
            val packed = pack7(sender)
            out += ((sender.length * 7 + 3) / 4).toByte()
            out += 0xD0.toByte()
            packed.forEach { out += it }
        }
        out += 0
        out += 8
        // 2026-12-22 19:30, Tehran.
        byteArrayOf(0x62, 0x21, 0x22, 0x91.toByte(), 0x03, 0x00, 0x41).forEach { out += it }
        out += (text.size + header.size).toByte()
        header.forEach { out += it }
        text.forEach { out += it }
        return out.toByteArray()
    }

    private fun pack7(text: String): ByteArray {
        val bytes = ByteArray((text.length * 7 + 7) / 8)
        text.forEachIndexed { index, c ->
            for (bit in 0 until 7) if (c.code shr bit and 1 == 1) {
                val at = index * 7 + bit
                bytes[at / 8] = (bytes[at / 8].toInt() or (1 shl at % 8)).toByte()
            }
        }
        return bytes
    }
}

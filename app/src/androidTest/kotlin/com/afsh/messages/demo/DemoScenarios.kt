package com.afsh.messages.demo

import android.content.Intent
import android.graphics.Point
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.afsh.commons.extensions.appLockManager
import com.afsh.commons.helpers.PROTECTION_PIN
import com.afsh.messages.R
import com.afsh.messages.demo.DemoDriver.back
import com.afsh.messages.demo.DemoDriver.context
import com.afsh.messages.demo.DemoDriver.device
import com.afsh.messages.demo.DemoDriver.fa
import com.afsh.messages.demo.DemoDriver.find
import com.afsh.messages.demo.DemoDriver.findOrNull
import com.afsh.messages.demo.DemoDriver.hold
import com.afsh.messages.demo.DemoDriver.home
import com.afsh.messages.demo.DemoDriver.incoming
import com.afsh.messages.demo.DemoDriver.openInbox
import com.afsh.messages.demo.DemoDriver.pause
import com.afsh.messages.demo.DemoDriver.record
import com.afsh.messages.demo.DemoDriver.send
import com.afsh.messages.demo.DemoDriver.swipe
import com.afsh.messages.demo.DemoDriver.tap
import com.afsh.messages.demo.DemoDriver.tapAt
import com.afsh.messages.demo.DemoDriver.tapComposer
import com.afsh.messages.demo.DemoDriver.tapRes
import com.afsh.messages.demo.DemoDriver.tapRow
import com.afsh.messages.demo.DemoDriver.holdRow
import com.afsh.messages.demo.DemoDriver.scrollTo
import com.afsh.messages.demo.DemoDriver.type
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.folders
import com.afsh.messages.helpers.withNew
import com.afsh.messages.helpers.Reminder
import com.afsh.messages.helpers.Reminders
import com.afsh.messages.receivers.ReminderReceiver
import org.junit.Before
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** The kinds of number as Android words them in Persian. */
private const val MOBILE = "تلفن همراه"
private const val WORK = "کاری"

private typealias Commons = com.afsh.commons.R.string


abstract class DemoPart {
    @Before
    fun inbox() {
        device.pressHome()
        openInbox()
    }

    protected fun openAli(label: String) {
        tapRow(DemoSeed.ALI + " · " + label)
        pause(1500)
    }

    protected fun openChat(title: String) {
        tapRow(title)
        pause(1500)
    }

    protected fun tab(id: Int) {
        tap(fa(id))
        pause(900)
    }

    protected fun bubble(text: String): Rect = find(text).visibleBounds

    companion object {
        @JvmStatic
        @BeforeClass
        fun seed() = DemoSeed.run()
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoNumbers : DemoPart() {
    @Test fun a1_inbox() = record("a1_two_numbers_inbox") {
        pause(1500)
        repeat(4) { swipe(1200, 420, 9) }
        repeat(5) { swipe(420, 1250, 9) }
        pause(800)
        tap(fa(R.string.inbox_search_hint))
        type("علی رض")
        device.pressBack()
        find("+982188001122", 25_000)
        pause(3000)
    }

    @Test fun a2_switch() = record("a2_switch_number") {
        openAli(MOBILE)
        repeat(4) { swipe(450, 1150, 8) }
        pause(700)
        findOrNull(fa(R.string.scroll_to_latest_message), 1500)?.let { tapAt(it.visibleBounds) } ?: repeat(5) { swipe(1150, 400, 6) }
        tapComposer()
        type("جلسه‌ی فردا ساعت ده، دفتر ولیعصر. یادت نره")
        pause(800)
        tapRes(R.string.change_number)
        pause(2200)
        tap(WORK)
        pause(2500)
        send()
        pause(1800)
    }

    @Test fun a3_wrong_number() = record("a3_send_to_other_number") {
        openAli(MOBILE)
        tapComposer()
        type("نسخه‌ی نهایی قرارداد رو فرستادم")
        send()
        device.pressBack()
        pause(900)
        tapAt(bubble("نسخه‌ی نهایی"))
        pause(1500)
        tapRes(R.string.send_to_other_number)
        pause(2500)
        send()
        pause(1500)
    }

    @Test fun a4_default() = record("a4_default_number") {
        openAli(MOBILE)
        tap(DemoSeed.ALI)
        pause(1500)
        swipe(1150, 700)
        tapRes(R.string.default_number)
        pause(1500)
        tap(WORK)
        pause(1500)
        back()
        back()
        tapRes(R.string.new_message)
        pause(1200)
        type("علی رضا")
        pause(1200)
        tap(DemoSeed.ALI)
        pause(2500)
    }
    @Test fun a5_family() = record("a5_shared_home_number") {
        tapRes(R.string.new_message)
        pause(1500)
        type("+982144")
        pause(2500)
        findOrNull(DemoSeed.DAD, 3000)
        pause(1500)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoSims : DemoPart() {
    @Test fun b1_follows() = record("b1_right_sim") {
        openChat(DemoSeed.MINA)
        pause(1200)
        tapComposer()
        type("باشه، تا نیم ساعت دیگه ")
        pause(1000)
        tapRes(R.string.composer_change_sim)
        pause(1300)
        tapRes(R.string.composer_change_sim)
        pause(1000)
        type("می‌رسم")
        send()
        pause(1200)
        device.pressBack()
        pause(500)
        back()
        pause(700)
        openAli(MOBILE)
        pause(2000)
    }
    @Test fun b3_notification() = record("b3_sim_in_notification") {
        home()
        incoming(DemoSeed.ALI_WORK, "سلام، پیش‌نویس گزارش آماده‌ست. کی می‌رسی دفتر؟", sim = 2)
        pause(3500)
        device.openNotification()
        pause(2500)
        val choice = fa(R.string.quick_reply_1)
        if (findOrNull(choice, 2500) == null) {
            findOrNull(DemoSeed.ALI, 1500)?.let { swipe(it.visibleBounds.centerY(), it.visibleBounds.centerY() + 300, 20) }
        }
        tap(choice)
        pause(2500)
        device.pressBack()
        openInbox()
        openAli(WORK)
        pause(2000)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoSafety : DemoPart() {
    @Test fun c1_codes() = record("c1_copy_code") {
        home()
        incoming("TaxiYab", "کد ورود به تاکسی‌یاب: 482913\nاین کد را به کسی ندهید.")
        pause(3500)
        device.openNotification()
        pause(2000)
        if (findOrNull("482913", 1500) == null) swipe(420, 760, 20)
        tap(fa(R.string.copy_otp_code, "482913"))
        pause(1800)
        incoming(DemoSeed.BANK, "رمز پویا: 91827364\nمبلغ: 2,500,000 ریال\nکارت: 6037****4321")
        pause(3500)
        device.pressBack()
        pause(700)
    }

    @Test fun c2_scam() = record("c2_scam_warning") {
        home()
        incoming("+989017770011", "ابلاغیه‌ی الکترونیک شماره ۱۴۰۵۹۲ علیه شما ثبت شد. مشاهده و پیگیری: http://sana-eblagh.xyz/p")
        pause(4000)
        openInbox()
        tap("+989017770011")
        pause(3500)
        // The link's last line sits just over the warning.
        val warning = bubble(fa(R.string.scam_title))
        tapAt(warning.right - 90, warning.top - 42)
        pause(3000)
        findOrNull(fa(Commons.cancel), 1500)?.let { tapAt(it.visibleBounds) }
        pause(900)
        tapRes(R.string.scam_block)
        pause(2500)
    }

    @Test fun c3_old_codes() = record("c3_clear_old_codes") {
        openChat("MailBox")
        pause(1200)
        back()
        tab(Commons.settings)
        tapRes(R.string.settings_privacy)
        pause(1200)
        tapRes(R.string.delete_old_codes)
        pause(2500)
        tapRes(R.string.turn_on)
        pause(3000)
        device.pressBack()
        pause(700)
        tab(R.string.inbox_nav_library)
        swipe(1100, 600)
        tap(fa(Commons.recycle_bin))
        pause(2500)
        // The senders of nothing but old codes have left the inbox.
        tab(R.string.inbox_nav_inbox)
        repeat(3) { swipe(1100, 600) }
        pause(1500)
    }

    @Test fun c4_recents() {
        record("c4_recents_hidden") {
            openChat(DemoSeed.MINA)
            home()
            device.pressRecentApps()
            pause(2500)
            device.pressHome()
            pause(800)
            context.config.appPasswordHash = "demo"
            context.config.appProtectionType = PROTECTION_PIN
            context.config.isAppPasswordProtectionOn = true
            context.appLockManager.unlock()
            openInbox()
            openChat(DemoSeed.MINA)
            pause(1200)
            home()
            device.pressRecentApps()
            pause(3000)
        }
        context.config.isAppPasswordProtectionOn = false
        context.config.appPasswordHash = ""
        context.appLockManager.unlock()
        device.pressHome()
    }

    @Test fun c5_chat_lock() = record("c5_locked_chat") {
        openChat(DemoSeed.SARA)
        tap(fa(Commons.more_options))
        pause(1200)
        tapRes(R.string.lock_chat)
        pause(1500)
        type("2580")
        tap(fa(Commons.save))
        pause(3000)
        tap(fa(R.string.inbox_search_hint))
        type("سارا")
        findOrNull(fa(R.string.search_empty_hint), 12_000)
        pause(1500)
        tapAt(device.findObject(By.clazz("android.widget.EditText")).visibleBounds)
        val field = device.findObject(By.clazz("android.widget.EditText"))
        field.text = ""
        pause(500)
        type("2580")
        find(fa(R.string.locked_chats), 6000)
        pause(1800)
        tap(DemoSeed.SARA)
        pause(2500)
    }

    @Test fun c6_bin() = record("c6_recycle_bin") {
        holdRow("Kelinik")
        tap(fa(Commons.delete))
        pause(1800)
        find(fa(Commons.cancel))
        val confirm = device.findObjects(By.text(fa(Commons.delete))).maxByOrNull { it.visibleBounds.centerY() }!!
        tapAt(confirm.visibleBounds)
        pause(7500)
        tab(R.string.inbox_nav_library)
        swipe(1100, 600)
        tap(fa(Commons.recycle_bin))
        pause(1500)
        tapRow("Kelinik")
        pause(2000)
        tap(fa(Commons.more_options))
        pause(900)
        tapRes(R.string.restore_all_messages)
        pause(1200)
        tapRes(R.string.restore)
        pause(1800)
        tab(R.string.inbox_nav_inbox)
        pause(900)
        scrollTo("Kelinik")
        pause(1500)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoCompose : DemoPart() {
    @Test fun d1_undo() = record("d1_undo_send") {
        tab(Commons.settings)
        tapRes(R.string.settings_writing)
        pause(900)
        tapRes(R.string.undo_send)
        pause(1200)
        tap("۵ ثانیه")
        pause(1200)
        device.pressBack()
        pause(700)
        tab(R.string.inbox_nav_inbox)
        openChat(DemoSeed.MINA)
        tapComposer()
        type("فردا نمیام، حوصله‌ش رو ندارم")
        send()
        DemoDriver.tapNow(fa(Commons.undo))
        pause(1200)
        device.findObject(By.clazz("android.widget.EditText")).text = ""
        type("فردا یه کم دیرتر می‌رسم")
        send()
        pause(6500)
        context.config.undoSendSeconds = 0
    }

    @Test fun d2_repeat() = record("d2_repeat_every_month") {
        openChat(DemoSeed.MOM)
        tapComposer()
        type("مامان جان، قبض‌های این ماه رو پرداخت کردم ❤️")
        tapRes(R.string.attachment)
        pause(1500)
        tapRes(R.string.composer_send_later)
        pause(1800)
        swipe(1150, 500)
        tapRes(R.string.repeat_monthly)
        pause(1500)
        swipe(1150, 500)
        tapRes(R.string.schedule_message)
        pause(3500)
    }

    @Test fun d3_quick() = record("d3_quick_replies") {
        openChat(DemoSeed.REZA)
        tapRes(R.string.attachment)
        pause(1200)
        tapRes(R.string.quick_replies)
        pause(1800)
        tapAt(device.findObject(By.clazz("android.widget.EditText")).visibleBounds)
        type("پشت فرمونم، می‌رسم زنگ می‌زنم")
        tap(fa(R.string.quick_reply_new))
        device.pressBack()
        pause(1200)
        tap("پشت فرمونم")
        pause(1200)
        send()
        pause(1500)
    }

    @Test fun d4_counter() = record("d4_sms_counter") {
        tab(Commons.settings)
        tapRes(R.string.settings_writing)
        pause(900)
        scrollTo(fa(R.string.show_character_counter))
        tapRes(R.string.show_character_counter)
        pause(1200)
        device.pressBack()
        pause(700)
        tab(R.string.inbox_nav_inbox)
        openChat(DemoSeed.MINA)
        tapComposer()
        type("سلام، برنامه‌ی آخر هفته این شد: جمعه ساعت شش صبح دم مترو تجریش، بعدش می‌ریم دربند و صبحانه رو همون‌جا می‌خوریم. ")
        pause(2500)
        // Not left behind as a draft for the later scenarios.
        device.findObject(By.clazz("android.widget.EditText")).text = ""
        pause(500)
        context.config.showCharacterCounter = false
    }
    @Test fun d5_group() = record("d5_group_notice") {
        tapRes(R.string.new_message)
        pause(1200)
        device.pressBack()
        pause(700)
        scrollTo(fa(R.string.start_a_group))
        tapRes(R.string.start_a_group)
        pause(1200)
        listOf("مینا" to DemoSeed.MINA, "سارا" to DemoSeed.SARA, "رضا مح" to DemoSeed.REZA).forEach { (query, name) ->
            type(query)
            pause(700)
            val hit = device.findObjects(By.textContains(name)).ifEmpty { device.findObjects(By.descContains(name)) }.maxByOrNull { it.visibleBounds.centerY() }
            tapAt(checkNotNull(hit) { "No $name" }.visibleBounds)
            pause(500)
        }
        pause(700)
        tap("ادامه")
        pause(3000)
        tapRes(R.string.change)
        pause(3000)
        tapRes(R.string.group_mode_mms)
        pause(2000)
        context.config.sendGroupMessageMMS = false
    }

    @Test fun d6_photos() = record("d6_several_photos") {
        openChat(DemoSeed.SARA)
        tapRes(R.string.attachment)
        pause(1200)
        tapRes(R.string.attach_photos)
        pause(3500)
        val photos = device.findObjects(By.descContains("Photo")).ifEmpty { device.findObjects(By.clickable(true).hasChild(By.clazz("android.widget.ImageView"))) }
            .map { it.visibleBounds }.filter { it.width() in 120..400 && it.height() in 120..400 }
        check(photos.size >= 3) { "Photo picker shows ${photos.size} photos" }
        photos.take(4).forEach { tapAt(it) }
        pause(900)
        (findOrNull("Add", 2000) ?: find("Done", 2000)).let { tapAt(it.visibleBounds) }
        pause(4000)
        tapComposer()
        type("اینم عکس‌های جمعه")
        pause(1800)
    }

    @Test fun d7_forward() = record("d7_forward_several") {
        openChat(DemoSeed.REZA)
        swipe(500, 900)
        hold("شماره‌ی تعمیرکار")
        tap("آدرس کلینیک")
        pause(1200)
        tapRes(R.string.forward_message)
        pause(2200)
        swipe(1100, 700, 20)
        swipe(700, 1100, 20)
        tapRow(DemoSeed.MINA)
        pause(3000)
        tapSend()
        pause(3000)
    }

    @Test fun d8_forward_many() = record("d8_forward_to_many") {
        openChat(DemoSeed.REZA)
        swipe(500, 900)
        tapAt(bubble("شماره‌ی تعمیرکار").let { Rect(it.left, it.top, it.right, it.top + 50) })
        pause(1000)
        tapRes(R.string.forward_message)
        pause(1800)
        holdRow(DemoSeed.MINA)
        tapRow(DemoSeed.SARA)
        pause(500)
        tapAt(device.findObject(By.clazz("android.widget.EditText")).visibleBounds)
        type("بابک")
        pause(900)
        tap("بابک امینی")
        pause(900)
        device.pressBack()
        pause(700)
        tap("ارسال به ۳")
        pause(2500)
        tapSend()
        pause(3000)
        back()
        pause(2000)
    }

    /** The confirmation's Send; the composer's button behind it has the same name. */
    private fun tapSend() {
        val buttons = device.findObjects(By.text(fa(R.string.send_message)))
        tapAt(checkNotNull(buttons.maxByOrNull { it.visibleBounds.centerY() }) { "No Send in the question" }.visibleBounds)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoChat : DemoPart() {
    @Test fun e1_partial() = record("e1_copy_part") {
        openChat(DemoSeed.REZA)
        swipe(600, 800)
        val text = bubble("آدرس کلینیک")
        DemoDriver.holdAt(text.centerX(), text.centerY())
        pause(1200)
        val now = bubble("آدرس کلینیک")
        DemoDriver.holdAt(now.centerX(), now.top + 40)
        pause(1500)
        DemoDriver.drag(Point(now.centerX() - 30, now.top + 95), Point(now.left + 60, now.top + 95))
        pause(2000)
        // The toolbar over the text, not the selection bar's Copy, which takes the whole message.
        tapAt(checkNotNull(device.findObject(By.text("کپی")) ?: device.findObject(By.text("Copy"))) { "No text toolbar" }.visibleBounds)
        pause(1200)
        device.pressBack()
        // Android's own "copied" card sits over the message field for a few seconds.
        pause(7500)
        tapComposer()
        DemoDriver.paste()
        pause(1500)
    }

    @Test fun e2_number() = record("e2_number_in_message") {
        openChat(DemoSeed.REZA)
        swipe(600, 800)
        val body = bubble("شماره‌ی تعمیرکار")
        // The number is the second line, at the bubble's left; links inside a text have no node of their own.
        DemoDriver.tapAt(body.left + 125, body.top + 90)
        pause(2500)
        tapRes(R.string.message_number)
        pause(2500)
    }

    @Test fun e2x_why() = record("e2x_why") {
        fun log(text: String) = android.util.Log.i("DEMO", text)
        fun attempt(name: String) {
            val body = bubble("شماره‌ی تعمیرکار")
            log("$name tap ${body.left + 125},${body.top + 90} in $body")
            DemoDriver.tapAt(body.left + 125, body.top + 90)
            pause(1500)
            val shown = findOrNull(fa(R.string.message_number), 1500) != null
            log("$name number sheet=$shown")
            if (shown) back()
        }
        openChat(DemoSeed.REZA)
        attempt("still")
        attempt("still again")
        swipe(600, 800)
        attempt("scrolled")
        attempt("scrolled again")
        back()
        openChat(DemoSeed.REZA)
        swipe(600, 800)
        attempt("scrolled first")
        pause(3000)
        attempt("scrolled second")
    }

    @Test fun e3_pin() = record("e3_pinned_message") {
        openAli(MOBILE)
        repeat(3) {
            repeat(3) { swipe(420, 1200, 7) }
            pinOneInView()
        }
        tapAt(find(fa(R.string.scroll_to_latest_message)).visibleBounds)
        pause(2500)
        // Up past each pin: the banner goes on to the one above it.
        repeat(9) { swipe(420, 1200, 9) }
        pause(1500)
        tapRes(R.string.pinned_messages)
        pause(2500)
        val rows = device.findObjects(By.clickable(true)).map { it.visibleBounds }.filter { it.width() > 500 && it.top > 900 }
        rows.maxByOrNull { it.top }?.let { tapAt(it.centerX(), it.centerY()) }
        pause(2500)
    }

    /** Pins whichever easily recognised message is in the middle of the screen. */
    private fun pinOneInView() {
        val wanted = listOf(
            "ساعت ده، دفتر", "رمز وای‌فای", "ساعت شش صبح", "تولد مامان", "بلیت‌ها رو", "هوا فردا", "قرارداد امضا", "یه شال یا عطر",
            "ماشین رو بردم", "جواب آزمایش", "عکس‌های سفر", "کتابی که", "امشب میای", "آخر هفته بریم",
        )
        for (attempt in 0..6) {
            val target = wanted.firstOrNull { findOrNull(it, 0)?.visibleBounds?.centerY() in 400..1050 }
            if (target != null) {
                tapAt(bubble(target))
                pause(900)
                swipe(1300, 900)
                tapRes(R.string.pin_message)
                pause(900)
                return
            }
            swipe(500, 900, 10)
        }
        error("None of the wanted messages came by")
    }
    @Test fun e4_reminder() = record("e4_reminder") {
        openChat(DemoSeed.REZA)
        swipe(600, 800)
        tapAt(bubble("آدرس کلینیک").let { Rect(it.left, it.top, it.right, it.top + 60) })
        pause(1000)
        swipe(1300, 900)
        tapRes(R.string.remind_me)
        pause(2200)
        tapRes(R.string.remind_hour)
        pause(3000)
        home()
        // An hour later: the alarm's own broadcast, sent now.
        val stored = context.config.storedList("message_reminders", Reminder.serializer())
        context.sendBroadcast(Intent(context, ReminderReceiver::class.java).putExtra(Reminders.REMINDER_ID, stored.last().id))
        pause(3000)
        device.openNotification()
        pause(2200)
        tap("آدرس کلینیک")
        pause(3000)
    }

    @Test fun e5_snooze() = record("e5_snooze_chat") {
        holdRow(DemoSeed.SARA)
        pause(900)
        tapRes(R.string.mute_conversation)
        pause(2200)
        tapRes(R.string.mute_eight_hours)
        pause(3000)
        pause(800)
    }

    @Test fun e6_folders() {
        context.config.folders = emptyList<com.afsh.messages.helpers.InboxFolder>()
            .withNew("کار", setOf(context.getThreadId(setOf(DemoSeed.ALI_WORK)))).withNew("خرید", emptySet())
        openInbox()
        record("e6_folders") {
            holdRow(DemoSeed.MINA)
            tapRow(DemoSeed.SARA)
            tapRow(DemoSeed.MOM)
            pause(700)
            tap(fa(Commons.more_options))
            pause(900)
            tapRes(R.string.add_to_folder)
            pause(1800)
            tapRes(R.string.new_folder)
            pause(900)
            type("خانواده")
            tapRes(R.string.save_name)
            pause(1500)
            DemoDriver.toTop()
            repeat(2) { swipeChips() }
            pause(700)
            val family = find("خانواده").visibleBounds
            val work = find("کار").visibleBounds
            DemoDriver.drag(Point(family.centerX(), family.centerY()), Point(work.centerX() + 30, work.centerY()), steps = 90)
            pause(1500)
            tap("خانواده")
            pause(2000)
            hold("خرید")
            pause(1500)
            tapRes(R.string.delete_folder)
            pause(3000)
        }
        context.config.folders = emptyList()
    }
    /** Persian chips start at the right, so later ones come in from the left. */
    private fun swipeChips(back: Boolean = false) {
        val y = find(fa(R.string.inbox_unread)).visibleBounds.centerY()
        if (back) device.swipe(600, y, 120, y, 14) else device.swipe(120, y, 600, y, 14)
        pause(700)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoMoney : DemoPart() {
    @Test fun f1_bank() = record("f1_bank_accounts") {
        openChat(DemoSeed.BANK)
        pause(1200)
        repeat(3) { swipe(500, 1150, 10) }
        back()
        incoming(DemoSeed.BANK, "برداشت:12,750,000\nحساب:0104578321\nمانده:171,750,000")
        pause(3000)
        tab(R.string.inbox_nav_library)
        tapRes(R.string.bank_accounts)
        pause(3500)
        swipe(1150, 500)
        swipe(1150, 500)
        pause(1200)
        swipe(500, 1200)
        swipe(500, 1200)
        pause(800)
        tap("۱٬۲۷۵٬۰۰۰")
        pause(3000)
    }

    /** What the backup read before and reads now: rows of the plain address against the threads table. */
    private fun logThreadIds() {
        fun ids(uri: String) = buildList {
            context.contentResolver.query(android.net.Uri.parse(uri), arrayOf("_id"), null, null, "date ASC")?.use {
                while (it.moveToNext()) add(it.getLong(0))
            }
        }
        val threads = ids("content://mms-sms/conversations?simple=true")
        val before = ids("content://mms-sms/conversations")
        fun count(threadIds: Collection<Long>) = threadIds.sumOf { id ->
            context.contentResolver.query(android.provider.Telephony.Sms.CONTENT_URI, arrayOf("_id"), "thread_id = $id", null, null)?.use { it.count } ?: 0
        }
        android.util.Log.i("DEMO", "threads ${threads.size}: ${threads.take(8)}; before ${before.size}: ${before.take(8)}")
        android.util.Log.i("DEMO", "messages a backup reads now ${count(threads)}, before ${count(before)}")
    }

    @Test fun f2_backup() = record("f2_weekly_backup") {
        tab(Commons.settings)
        swipe(1150, 500)
        tapRes(R.string.settings_backup)
        pause(1200)
        tapRes(R.string.weekly_backup)
        pause(3500)
        findOrNull("Documents", 2500)?.let { tapAt(it.visibleBounds) }
        pause(1800)
        val use = findOrNull("USE THIS FOLDER", 3000) ?: find("Use this folder", 3000)
        tapAt(use.visibleBounds)
        pause(1500)
        (findOrNull("ALLOW", 2500) ?: findOrNull("Allow", 1000))?.let { tapAt(it.visibleBounds) }
        findOrNull(fa(Commons.exporting_successful), 60_000)
        pause(5000)
        logThreadIds()
    }
}

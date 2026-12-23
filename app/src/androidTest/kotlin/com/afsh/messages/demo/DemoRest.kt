package com.afsh.messages.demo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.afsh.commons.extensions.appLockManager
import com.afsh.messages.R
import com.afsh.messages.demo.DemoDriver.back
import com.afsh.messages.demo.DemoDriver.context
import com.afsh.messages.demo.DemoDriver.device
import com.afsh.messages.demo.DemoDriver.fa
import com.afsh.messages.demo.DemoDriver.find
import com.afsh.messages.demo.DemoDriver.findOrNull
import com.afsh.messages.demo.DemoDriver.hold
import com.afsh.messages.demo.DemoDriver.holdRow
import com.afsh.messages.demo.DemoDriver.home
import com.afsh.messages.demo.DemoDriver.incoming
import com.afsh.messages.demo.DemoDriver.openInbox
import com.afsh.messages.demo.DemoDriver.pause
import com.afsh.messages.demo.DemoDriver.record
import com.afsh.messages.demo.DemoDriver.scrollTo
import com.afsh.messages.demo.DemoDriver.send
import com.afsh.messages.demo.DemoDriver.swipe
import com.afsh.messages.demo.DemoDriver.tap
import com.afsh.messages.demo.DemoDriver.tapAt
import com.afsh.messages.demo.DemoDriver.tapComposer
import com.afsh.messages.demo.DemoDriver.tapRes
import com.afsh.messages.demo.DemoDriver.tapRow
import com.afsh.messages.demo.DemoDriver.type
import com.afsh.messages.extensions.config
import com.afsh.messages.helpers.CalendarSystem
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

private const val AD = "جشنواره فروش ویژه پاییزه! تا ۷۰٪ تخفیف، فقط تا امشب 🎉\nخرید: http://hiper-takhfif.shop/s1\nلغو۱۱"
private const val AD_TWO = "وام فوری بدون ضامن! همین حالا ثبت‌نام کنید 💰 vam-fori.site"

private fun openSetting(id: Int) {
    scrollTo(fa(id))
    tapRes(id)
    pause(1200)
}

private fun field() = checkNotNull(device.findObject(By.clazz("android.widget.EditText"))) { "No field" }

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoSpam : DemoPart() {
    @Test fun g1_filter() = record("g1_spam_filter") {
        home()
        incoming("+9830007546", AD)
        pause(3500)
        incoming(DemoSeed.MINA_NUMBER, "رسیدی خونه؟")
        pause(4000)
        openInbox()
        pause(1500)
        tab(R.string.inbox_nav_library)
        tapRes(R.string.spam_folder)
        pause(4000)
    }

    @Test fun g2_not_spam() = record("g2_not_spam") {
        incoming("+9830007546", AD)
        incoming("+9850004411", AD_TWO)
        pause(2500)
        tab(R.string.inbox_nav_library)
        tapRes(R.string.spam_folder)
        pause(1500)
        tap("وام فوری")
        pause(2500)
        hold("وام فوری")
        pause(1500)
        tapRes(R.string.not_spam_short)
        pause(2500)
        device.pressBack()
        pause(1200)
        tab(R.string.inbox_nav_inbox)
        find("+9850004411", 15_000)
        pause(3000)
    }

    @Test fun g3_phrases() = record("g3_blocked_phrases") {
        tab(Commons.settings)
        openSetting(R.string.spam_rules)
        openSetting(R.string.blocked_phrases)
        tapAt(field().visibleBounds)
        type("کلاس کنکور")
        tapRes(R.string.add_phrase)
        pause(900)
        device.pressBack()
        pause(900)
        tapRes(R.string.more_phrase_suggestions)
        pause(2000)
        swipe(1250, 700)
        pause(1800)
    }

    @Test fun g4_sender() = record("g4_sender_rule") {
        openChat("TaxiYab")
        tap(fa(Commons.more_options))
        pause(900)
        tapRes(R.string.filter_rules)
        pause(2500)
        tapRes(R.string.sender_filter_always)
        pause(2500)
        tapRes(R.string.sender_filter_automatic)
        pause(2000)
    }

    @Test fun g5_try() = record("g5_try_a_message") {
        tab(Commons.settings)
        openSetting(R.string.spam_rules)
        openSetting(R.string.spam_patterns)
        tapAt(field().visibleBounds)
        type("حراج آخر فصل! تا ۵۰٪ تخفیف 🎉 همین حالا: hiper-takhfif.shop")
        pause(2500)
        field().text = ""
        pause(500)
        type("رمز پویا: 91827364\nمبلغ: 2,500,000 ریال")
        pause(2500)
        device.pressBack()
        pause(700)
        repeat(2) { swipe(1100, 600) }
        pause(1200)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoFind : DemoPart() {
    @Test fun h1_spelling() = record("h1_search_any_spelling") {
        tap(fa(R.string.inbox_search_hint))
        // Arabic kaf and yeh, as many keyboards write them; the messages have the Persian ones.
        type("كتابي")
        findOrNull("در این گفت", 15_000)
        pause(3000)
        field().text = ""
        pause(500)
        type("OK SEE")
        findOrNull("در این گفت", 15_000)
        pause(3000)
    }

    @Test fun h2_in_chat() = record("h2_search_in_chat") {
        openAli(MOBILE)
        tap(fa(Commons.more_options))
        pause(900)
        tapRes(R.string.search_in_conversation)
        pause(900)
        type("جلسه")
        pause(1800)
        repeat(4) {
            tapRes(R.string.thread_search_next)
            pause(900)
        }
        pause(1000)
    }

    @Test fun i1_filters() {
        incoming(DemoSeed.SARA_NUMBER, "عکس‌های تولد رو دیدی؟")
        incoming("+989017770022", "سلام، شما آقای کریمی هستید؟")
        // Their alerts cover the chips for a while.
        pause(14_000)
        device.executeShellCommand("cmd statusbar collapse")
        filters()
    }

    private fun filters() = record("i1_inbox_filters") {
        pause(800)
        listOf(R.string.inbox_unread, R.string.inbox_personal, R.string.inbox_business, R.string.inbox_unknown).forEach {
            if (it == R.string.inbox_unknown) {
                val y = find(fa(R.string.inbox_business)).visibleBounds.centerY()
                DemoDriver.slide(140, 600, y, 16)
            }
            tapRes(it)
            pause(1800)
        }
    }

    @Test fun i2_swipe() = record("i2_swipe_archive") {
        val row = scrollTo("Ketabkhane").visibleBounds
        repeat(1) {
            DemoDriver.slide(120, 640, row.centerY())
        }
        pause(2500)
        DemoDriver.tapNow(fa(Commons.undo))
        pause(1500)
        val again = scrollTo("Ketabkhane").visibleBounds
        DemoDriver.slide(120, 640, again.centerY())
        pause(6500)
        tab(R.string.inbox_nav_library)
        tapRes(R.string.archived_conversations)
        pause(2500)
    }

    @Test fun i3_pin_top() = record("i3_pin_to_top") {
        holdRow(DemoSeed.MOM)
        pause(900)
        findOrNull(fa(R.string.pin_conversation), 800) ?: tap(fa(Commons.more_options))
        pause(600)
        tapRes(R.string.pin_conversation)
        pause(1500)
        DemoDriver.toTop()
        pause(1500)
        repeat(3) { swipe(1200, 420, 9) }
        DemoDriver.toTop()
        DemoDriver.toTop()
        pause(1200)
    }

    @Test fun i4_next_unread() = record("i4_next_unread") {
        incoming(DemoSeed.SARA_NUMBER, "بلیت‌ها رو گرفتم، ردیف پنج")
        incoming(DemoSeed.REZA_NUMBER, "فردا ساعت چند راه می‌افتیم؟")
        pause(3500)
        openChat(DemoSeed.SARA)
        pause(1200)
        DemoDriver.pullUp()
        pause(3000)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoTalk : DemoPart() {
    @Test fun j1_star() = record("j1_starred") {
        openChat(DemoSeed.REZA)
        tapAt(bubble("آدرس کلینیک").let { android.graphics.Rect(it.left, it.top, it.right, it.top + 60) })
        pause(1200)
        tapRes(R.string.star_message)
        pause(1500)
        back()
        tab(R.string.inbox_nav_library)
        tapRes(R.string.starred_messages)
        pause(3000)
    }

    @Test fun j2_later() = record("j2_send_later") {
        openChat(DemoSeed.SARA)
        tapComposer()
        type("تولدت مبارک! 🎂 بهترین‌ها رو برات آرزو می‌کنم")
        tapRes(R.string.attachment)
        pause(1200)
        tapRes(R.string.composer_send_later)
        pause(2500)
        swipe(1150, 600)
        pause(1200)
        tapRes(R.string.schedule_message)
        pause(2500)
        tapAt(bubble("تولدت مبارک"))
        pause(3000)
    }

    @Test fun j3_attach() = record("j3_attachments") {
        openChat(DemoSeed.SARA)
        tapRes(R.string.attachment)
        pause(1800)
        swipe(1300, 500, 20)
        pause(1500)
        swipe(1300, 700, 20)
        pause(2500)
    }

    @Test fun j4_details() = record("j4_chat_details") {
        openChat(DemoSeed.MINA)
        tap(DemoSeed.MINA)
        pause(2500)
        tapRes(R.string.custom_notifications)
        pause(2000)
        swipe(1150, 700)
        pause(2000)
    }

    @Test fun j5_facts() = record("j5_message_details") {
        openChat(DemoSeed.MINA)
        tapComposer()
        type("فردا می‌بینمت")
        send()
        device.pressBack()
        pause(900)
        tapAt(bubble("فردا می‌بینمت"))
        pause(1200)
        swipe(1300, 900)
        tapRes(R.string.message_details)
        pause(3500)
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class DemoLook : DemoPart() {
    @Test fun k1_dark() {
        record("k1_dark_and_text_size") {
            tab(Commons.settings)
            openSetting(R.string.settings_appearance)
            tapRes(R.string.theme_dark)
            pause(2000)
            tapRes(R.string.text_size)
            pause(1200)
            tap(fa(Commons.large))
            pause(2000)
            device.pressBack()
            pause(800)
            tab(R.string.inbox_nav_inbox)
            pause(1200)
            openChat(DemoSeed.MINA)
            pause(2500)
        }
        openInbox()
        tab(Commons.settings)
        openSetting(R.string.settings_appearance)
        tapRes(R.string.theme_light)
        pause(1500)
        tapRes(R.string.text_size)
        pause(1000)
        tap(fa(Commons.medium))
        pause(1500)
    }

    @Test fun k2_calendar() {
        record("k2_two_calendars") {
            openChat(DemoSeed.MINA)
            repeat(2) { swipe(500, 1150, 10) }
            pause(1200)
            back()
            tab(Commons.settings)
            openSetting(R.string.settings_appearance)
            scrollTo(fa(R.string.calendar))
            tapRes(R.string.calendar)
            pause(1200)
            tapRes(R.string.calendar_gregorian)
            pause(1500)
            device.pressBack()
            pause(800)
            tab(R.string.inbox_nav_inbox)
            openChat(DemoSeed.MINA)
            repeat(2) { swipe(500, 1150, 10) }
            pause(2000)
        }
        context.config.calendarSystem = CalendarSystem.PERSIAN
    }

    @Test fun k4_lock_screen() = record("k4_lock_screen") {
        tab(Commons.settings)
        openSetting(Commons.notifications)
        pause(900)
        scrollTo(fa(R.string.lock_screen_visibility))
        tapRes(R.string.lock_screen_visibility)
        pause(1500)
        tapRes(R.string.sender_only)
        pause(2500)
        tapRes(R.string.lock_screen_visibility)
        pause(1200)
        tap(fa(Commons.nothing))
        pause(2500)
    }

    @Test fun l1_app_lock() {
        record("l1_app_lock") {
            tab(Commons.settings)
            openSetting(R.string.settings_privacy)
            tapRes(R.string.app_lock)
            pause(1800)
            pattern()
            pause(1200)
            pattern()
            pause(2000)
            findOrNull(fa(Commons.ok), 1500)?.let { tapAt(it.visibleBounds) }
            pause(900)
            home()
            context.appLockManager.lock()
            context.startActivity(
                android.content.Intent(context, com.afsh.messages.activities.MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
            pause(3000)
            pattern()
            pause(3500)
        }
        context.config.isAppPasswordProtectionOn = false
        context.config.appPasswordHash = ""
        context.appLockManager.unlock()
        device.pressHome()
    }

    /** An L over the dots, which are drawn and so have no node; they hang at a fixed distance under the title. */
    private fun pattern() {
        val title = findOrNull(fa(Commons.repeat_pattern), 600) ?: find(fa(Commons.insert_pattern))
        val top = title.visibleBounds.centerY() + 204
        val step = 106
        val dots = listOf(-1 to 0, -1 to 1, -1 to 2, 0 to 2, 1 to 2).map { (x, y) -> android.graphics.Point(360 + x * step, top + y * step) }
        device.swipe(dots.toTypedArray(), 26)
        pause(900)
    }

    @Test fun m1_export() = record("m1_export_messages") {
        tab(Commons.settings)
        openSetting(R.string.settings_backup)
        tapRes(R.string.export_messages)
        pause(2500)
        tapRes(R.string.create_backup)
        pause(3500)
        val save = findOrNull("SAVE", 4000) ?: findOrNull("Save", 1500) ?: find("ذخیره", 1500)
        tapAt(save.visibleBounds)
        findOrNull(fa(Commons.exporting_successful), 60_000)
        pause(2500)
    }
}

package com.afsh.messages.demo

import android.content.ContentProviderOperation
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.MediaStore
import android.provider.Telephony.Sms
import android.util.Log
import com.afsh.messages.extensions.config
import com.afsh.messages.extensions.conversationsDB
import com.afsh.messages.extensions.getThreadId
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.ConversationRepository
import com.afsh.messages.helpers.DEMO_SIM_2
import java.util.Random

/** A phone that has been used for over a year: people, services, banks, codes, and long conversations. All invented. */
object DemoSeed {
    const val ALI = "علی رضایی"
    const val ALI_MOBILE = "+989121110001"
    const val ALI_WORK = "+982188001122"
    const val MINA = "مینا فراهانی"
    const val MINA_NUMBER = "+989352220002"
    const val SARA = "سارا کریمی"
    const val SARA_NUMBER = "+989193330003"
    const val MOM = "مامان"
    const val DAD = "بابا"
    const val HOME_NUMBER = "+982144556677"
    const val MOM_NUMBER = "+989124440004"
    const val REZA = "رضا محمدی"
    const val REZA_NUMBER = "+989125550005"
    const val BANK = "BankAftab"
    const val BANK_TWO = "BankSepidar"

    private val context = DemoDriver.context
    private val random = Random(7)
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR
    private val now = System.currentTimeMillis()
    private var done = false

    private val names = listOf(
        "نگار صادقی", "حسین مرادی", "زهرا احمدی", "امیر کاظمی", "پریسا نوری", "مهدی جعفری", "الهام رستمی", "سعید قاسمی",
        "نرگس شریفی", "بهرام یزدانی", "شیما اکبری", "کامران فتحی", "مریم سلطانی", "فرهاد نیک‌نام", "لیلا حیدری", "آرش بهرامی",
        "هانیه موسوی", "پویا رحیمی", "سمیرا عباسی", "نوید طاهری", "یاسمن کرمی", "بابک امینی", "ندا فرجی", "سینا ملکی",
        "آقای تعمیرکار", "دکتر سهرابی", "کلاس زبان", "مدیر ساختمان", "خاله مهین", "عمو ناصر", "گلاره مقدم", "شهاب زمانی",
    )

    private val talk = listOf(
        "سلام، خوبی؟", "مرسی، تو خوبی؟ چه خبر؟", "امشب میای؟", "آره، حدود هشت می‌رسم", "نون هم بگیر سر راه", "باشه حتماً",
        "رسیدی خبر بده", "رسیدم، نگران نباش", "فردا جلسه ساعت چنده؟", "ساعت ده، دفتر ولیعصر", "فایل رو فرستادم، ببین اوکیه؟",
        "دیدم، عالی شده. فقط صفحه‌ی آخر رو یه بار دیگه چک کن", "چشم، تا ظهر درستش می‌کنم", "ترافیک وحشتناکه، نیم ساعت دیر می‌رسم",
        "اشکال نداره، منتظرتیم", "عکس‌های سفر رو دیدی؟", "آره خیلی قشنگ بود! مخصوصاً غروب دریا", "تولد مامان یادت نره، پنجشنبه‌ست",
        "وای خوب شد گفتی. کادو چی بگیریم؟", "یه شال یا عطر، به نظرم عطر بهتره", "پس من می‌گیرم، تو کیک رو سفارش بده", "قبوله",
        "کتابی که گفتی رو تموم کردم", "خب نظرت چی بود؟", "نصفه‌ی اولش کند بود ولی آخرش غافلگیرم کرد", "دقیقاً! منم همین حس رو داشتم",
        "هوا فردا بارونیه، چتر ببر", "ممنون که گفتی", "شام چی داریم؟", "قورمه‌سبزی، زود بیا", "الان راه می‌افتم",
        "بلیت‌ها رو گرفتم، ردیف پنج", "دمت گرم، چقدر شد؟ بزنم به کارتت", "بعداً حساب می‌کنیم", "نه بگو الان بزنم",
        "ماشین رو بردم تعمیرگاه، گفت دو روز کار داره", "ای بابا، می‌خوای فردا بیام دنبالت؟", "اگه زحمتی نیست عالیه", "ساعت هفت و نیم پایینم",
        "Ok see you there", "رمز وای‌فای رو یادت رفته بود، پشت مودم نوشته", "پیداش کردم مرسی", "جواب آزمایش اومد، همه چی خوبه",
        "خدا رو شکر! خیلی خوشحال شدم", "آخر هفته بریم کوه؟", "من پایه‌ام، به بقیه هم بگو", "گفتم، چهار نفر شدیم", "ساعت شش صبح دم مترو تجریش",
        "شب بخیر", "شب تو هم بخیر", "😂😂😂", "دستت درد نکنه", "قربانت", "یه لحظه زنگ بزن", "الان نمی‌تونم حرف بزنم، پیام بده",
        "قرارداد امضا شد، نسخه‌ی اسکن‌شده رو ایمیل کردم", "خیلی خوب، ممنون از پیگیریت", "فردا مرخصی‌ام", "باشه، به بچه‌ها می‌گم",
    )

    private class Text(val address: String, val body: String, val date: Long, val sent: Boolean, val sim: Int = 1, val read: Boolean = true)

    fun run() {
        if (done) return
        done = true
        val started = System.currentTimeMillis()
        context.config.calendarSystem = CalendarSystem.PERSIAN
        contacts()
        photos()
        val texts = ArrayList<Text>()
        texts += conversation(ALI_MOBILE, 3000, newest = now - 3 * HOUR, sim = 1)
        texts += conversation(ALI_WORK, 420, newest = now - 50 * MINUTE, sim = 2)
        texts += conversation(MINA_NUMBER, 900, newest = now - 20 * MINUTE, sim = 2)
        texts += conversation(SARA_NUMBER, 350, newest = now - 5 * HOUR, sim = 1)
        texts += conversation(MOM_NUMBER, 500, newest = now - 6 * HOUR, sim = 1)
        texts += conversation(REZA_NUMBER, 200, newest = now - 8 * HOUR, sim = 1)
        names.forEachIndexed { index, _ -> texts += conversation(number(index), 25 + random.nextInt(70), now - DAY - index * 9 * HOUR, 1 + index % 2) }
        texts += banks()
        texts += services()
        texts += Text(REZA_NUMBER, "شماره‌ی تعمیرکار پکیج:\n0912 345 6789\nگفت فردا بعدازظهر وقت داره", now - 7 * HOUR, sent = false)
        texts += Text(REZA_NUMBER, "آدرس کلینیک: تهران، خیابان شریعتی، بالاتر از پل صدر، کوچه‌ی نسترن، پلاک ۱۲، زنگ ۴. قبلش هماهنگ کن", now - 6 * HOUR - 30 * MINUTE, sent = false)
        insert(texts)
        Log.i("DEMO", "seeded ${texts.size} messages in ${System.currentTimeMillis() - started} ms")
        DemoDriver.openInbox()
        val deadline = System.currentTimeMillis() + 240_000
        while (System.currentTimeMillis() < deadline && !(context.config.messagesImported && context.conversationsDB.getAll().size >= names.size)) {
            DemoDriver.pause(1000)
        }
        DemoDriver.pause(6000)
        Log.i("DEMO", "imported ${context.conversationsDB.getAll().size} conversations after ${System.currentTimeMillis() - started} ms")
    }

    fun number(index: Int) = "+98912%07d".format(6_000_000 + index * 731)

    private fun conversation(address: String, count: Int, newest: Long, sim: Int): List<Text> {
        val result = ArrayList<Text>(count)
        var date = newest
        var line = random.nextInt(talk.size)
        var sent = false
        repeat(count) {
            result += Text(address, talk[line], date, sent, sim)
            // Read backwards: a few minutes between lines, now and then half a day or more.
            date -= if (random.nextInt(9) == 0) 6 * HOUR + random.nextInt(30) * HOUR else (1 + random.nextInt(14)) * MINUTE
            line = Math.floorMod(line - 1, talk.size)
            if (random.nextInt(5) > 0) sent = !sent
        }
        return result
    }

    private fun grouped(value: Long) = "%,d".format(java.util.Locale.US, value)

    private fun banks(): List<Text> {
        val result = ArrayList<Text>()
        listOf(Triple(BANK, "0104578321", 184_500_000L), Triple(BANK_TWO, "7730019944", 62_300_000L)).forEach { (bank, account, start) ->
            var balance = start
            var date = now - 2 * HOUR
            repeat(130) { index ->
                val deposit = index % 6 == 1
                val amount = if (deposit) (20 + random.nextInt(250)) * 1_000_000L else (15 + random.nextInt(900)) * 10_000L
                val body = if (bank == BANK) {
                    "${if (deposit) "واریز" else "برداشت"}:${grouped(amount)}\nحساب:$account\nمانده:${grouped(balance)}"
                } else {
                    "حساب $account\n${grouped(amount)}${if (deposit) "+" else "-"}\nمانده: ${grouped(balance)}"
                }
                result += Text(bank, body, date, sent = false)
                balance += if (deposit) -amount else amount
                date -= (if (index < 4) 1L + random.nextInt(3) else 5L + random.nextInt(40)) * HOUR
            }
        }
        return result
    }

    private fun services(): List<Text> {
        val result = ArrayList<Text>()
        val codes = listOf(
            "TaxiYab" to "کد ورود به تاکسی‌یاب: %d", "Bazarche" to "کد تایید شما %d است", "Daftarche" to "کد فعال‌سازی: %d",
            "MailBox" to "%d is your MailBox verification code", "Aparteman" to "رمز یکبار مصرف شما: %d",
        )
        repeat(46) { index ->
            val (sender, text) = codes[index % codes.size]
            result += Text(sender, text.format(100_000 + random.nextInt(900_000)), now - 30 * HOUR - index * 31 * HOUR, sent = false)
        }
        listOf(
            "Ketabkhane" to "کتاب شما تا سه روز دیگر باید برگردد.", "Kelinik" to "یادآوری نوبت: دوشنبه ساعت ۱۷:۳۰",
            "PostYar" to "مرسوله‌ی شما تحویل نگهبانی شد.", "Bargh" to "قبض این دوره صادر شد. مهلت پرداخت: ۱۵ دی",
        ).forEachIndexed { index, (sender, text) ->
            repeat(12) { result += Text(sender, text, now - (it + 1) * 6 * DAY - index * 5 * HOUR, sent = false) }
        }
        return result
    }

    private fun insert(texts: List<Text>) {
        val threads = HashMap<String, Long>()
        texts.sortedBy { it.date }.chunked(400).forEach { chunk ->
            val operations = chunk.mapTo(ArrayList()) { text ->
                ContentProviderOperation.newInsert(Sms.CONTENT_URI).withValues(
                    ContentValues().apply {
                        put(Sms.ADDRESS, text.address)
                        put(Sms.BODY, text.body)
                        put(Sms.DATE, text.date)
                        put(Sms.DATE_SENT, text.date)
                        put(Sms.READ, if (text.read) 1 else 0)
                        put(Sms.SEEN, 1)
                        put(Sms.TYPE, if (text.sent) Sms.MESSAGE_TYPE_SENT else Sms.MESSAGE_TYPE_INBOX)
                        put(Sms.THREAD_ID, threads.getOrPut(text.address) { context.getThreadId(setOf(text.address)) })
                        put(Sms.SUBSCRIPTION_ID, 1)
                        if (text.sim == 2) put(Sms.ERROR_CODE, DEMO_SIM_2)
                    },
                ).build()
            }
            context.contentResolver.applyBatch("sms", operations)
        }
        // Telephony dates a thread by when a row was added; a restored backup needs the same repair.
        ConversationRepository.from(context).refreshFromTelephony(threads.values)
    }

    private fun contacts() {
        fun add(name: String, vararg numbers: Pair<String, Int>) {
            val operations = arrayListOf(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build(),
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(StructuredName.DISPLAY_NAME, name).build(),
            )
            numbers.forEach { (number, type) ->
                operations += ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    .withValue(Phone.NUMBER, number).withValue(Phone.NORMALIZED_NUMBER, number).withValue(Phone.TYPE, type).build()
            }
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, operations)
        }
        add(ALI, ALI_MOBILE to Phone.TYPE_MOBILE, ALI_WORK to Phone.TYPE_WORK)
        add(MINA, MINA_NUMBER to Phone.TYPE_MOBILE)
        add(SARA, SARA_NUMBER to Phone.TYPE_MOBILE)
        add(MOM, HOME_NUMBER to Phone.TYPE_HOME, MOM_NUMBER to Phone.TYPE_MOBILE)
        add(DAD, HOME_NUMBER to Phone.TYPE_HOME)
        add(REZA, REZA_NUMBER to Phone.TYPE_MOBILE)
        names.forEachIndexed { index, name -> add(name, number(index) to Phone.TYPE_MOBILE) }
    }

    /** Plain painted pictures, so the photo picker has something to choose from. */
    private fun photos() {
        val colors = listOf(0xFF0B57D0, 0xFFE8710A, 0xFF188038, 0xFF9334E6, 0xFFD93025, 0xFF12B5CB, 0xFFF9AB00, 0xFF5F6368)
        colors.forEachIndexed { index, color ->
            val bitmap = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val canvas = Canvas(bitmap)
            paint.shader = LinearGradient(0f, 0f, 900f, 900f, color.toInt(), 0xFFFFFFFF.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, 900f, 900f, paint)
            paint.shader = null
            paint.color = 0xCCFFFFFF.toInt()
            canvas.drawCircle(250f + index * 50, 300f, 120f, paint)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "demo_$index.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            }
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)?.let { uri ->
                context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            }
        }
    }
}

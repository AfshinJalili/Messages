package com.afsh.messages.helpers

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * The pattern groups the local rule filter reads. Each group is a list of regular expressions,
 * matched case-insensitively; a group matches when any of its patterns does.
 */
enum class SpamPatternGroup(val key: String) {
    /** Words that say a message carries a one-time code. */
    CODE_WORDS("code_words"),

    /** The code itself. A message is a one-time code only with both a code word and a code. */
    CODE("code"),

    /** Bank, receipt and payment language that must stay in the inbox. */
    TRANSACTIONAL("transactional"),

    LINKS("links"),

    /** Promo words that need a companion (a link or another signal) to block. */
    MARKETING("marketing"),

    /** Discount words and shopping events that send a message to Spam on their own. */
    PROMO_STRONG("promo_strong"),

    /** Strong promo emojis: each distinct match is one marketing signal. */
    PROMO_EMOJI("promo_emoji"),

    /** Weak smileys and hearts: never a signal on their own. */
    PROMO_EMOJI_WEAK("promo_emoji_weak"),
}

/** Why a pattern can't be saved. */
sealed interface PatternProblem {
    /** It doesn't compile; [reason] is the regex engine's first line. */
    data class Invalid(val reason: String) : PatternProblem

    /** It also matches empty text, almost always a stray `|` or an all-optional pattern. */
    data object MatchesEmpty : PatternProblem
}

data class SpamPatterns(val groups: Map<SpamPatternGroup, List<String>>) {

    operator fun get(group: SpamPatternGroup): List<String> = groups[group].orEmpty()

    fun with(group: SpamPatternGroup, patterns: List<String>) = SpamPatterns(groups + (group to patterns))

    /** Only the groups that differ from [DEFAULT], so later default changes still reach the rest. */
    fun toJson(): String {
        val json = JSONObject()
        SpamPatternGroup.entries.filter { get(it) != DEFAULT[it] }.forEach { json.put(it.key, JSONArray(get(it))) }
        return json.toString()
    }

    companion object {
        private const val DIGIT = "[0-9۰-۹٠-٩]"
        private const val ZWNJ = "[\\u200c ]?"
        private const val VS16 = "\\uFE0F?"
        /** Common short-link and web TLDs; bare host with optional path/query, no scheme required. */
        private const val TLD = "ir|io|com|net|me|ly|app|org|co|info|xyz|link|click|site|online|tv|cc|to|eu|plus|ngo|food|shop|store|pro|ai|dev|vip|club|land|al|it"
        /**
         * A bare host such as Iu4.ir/e, shop.digikala.com or example.co.uk: labels, then a known TLD
         * (and maybe a two-letter country after it) written in lowercase, so a missing space in
         * "later.Me" isn't one. A sentence's closing period is not part of it.
         */
        private const val BARE_HOST =
            "(?<![a-z0-9_.@-])(?:[a-z0-9-]+\\.)+(?-i:(?:$TLD)(?:\\.[a-z]{2})?)(?:/[\\w./?=&%-]*)?(?![a-z0-9_-]|\\.[a-z0-9])"

        val DEFAULT = SpamPatterns(
            mapOf(
                SpamPatternGroup.CODE_WORDS to listOf(
                    "$WORD_START(کد|رمز)$ZWNJ\\s*(تای?ید|تأیید|ورود|فعال|امنیتی|احراز|بازیابی|شناسایی|عبور|یک\\s*$ZWNJ\\s*بار|پویا|دوم|اعتبار\\s*سنجی|محرمانه)",
                    "${WORD_START}کد\\s*شما",
                    "${WORD_START}یک\\s*بار\\s*مصرف",
                    "(?:نام\\s*کاربری.{0,40}(?:کلمه\\s*عبور|گذرواژه)|کلمه\\s*عبور\\s*[:\\s]\\s*\\S+|گذرواژه\\s*(?:ی\\s*)?جدید)",
                    "(?:درخواست\\s*تسهیلات|اعطای\\s*دسترسی).{0,50}کد\\s*:",
                    "\\bverification code\\b",
                    "\\bsecurity code\\b",
                    "\\bconfirmation code\\b",
                    "\\blogin code\\b",
                    "\\byour code\\b",
                    "\\bcode is\\b",
                    "\\bpasscode\\b",
                    "\\bone[- ]?time\\b",
                    "\\bOTP\\b",
                    "\\b2FA\\b",
                    // Web OTP: the last line is "@site #code".
                    "@[\\w.-]+\\s+#$DIGIT{4,8}",
                ),
                SpamPatternGroup.CODE to listOf(
                    // Not part of a longer number, a date (1403/12/29), a time or an amount (1,500,000).
                    "(?<!$DIGIT[/.,:]?)$DIGIT{4,8}(?![/.,:]?$DIGIT)",
                ),
                SpamPatternGroup.TRANSACTIONAL to listOf(
                    // Bank and financial transaction records
                    "برداشت\\s*(?:از|به|نقد|مبلغ|[:\\s]\\s*\\d)|بابت\\s*برداشت",
                    "واریز\\s*(?:به|از|حقوق|مبلغ|[:\\s]\\s*\\d|\\S+\\s*\\d+[\\d,]*\\s*(?:ریال|تومان))",
                    "(?:برای\\s*شما|به\\s*مقدار\\s*[\\d.,]+|به\\s*کیف\\s*پول.{0,30})\\s*واریز\\s*(?:شد|گردید|می\\s*شود)",
                    "موجودی\\s*(?:حساب|کارت|فعلی|جدید|کل)?\\s*[:\\s]*[\\d,]+|عدم\\s*کفایت\\s*موجودی",
                    "(?<!باقی\\s)${NB}مانده\\s*(?:حساب|کارت|اعتبار|کل|فعلی)?\\s*[:\\s]*(?:مبلغ\\s*)?[\\d,]+",
                    "(?:مبلغ|شماره|کد|شرح)\\s*تراکنش|تراکنش\\s*(?:خرید|موفق|ناموفق|بانکی|واریز|برداشت|انتقال|پرداخت|[:\\s#]*\\d)",
                    "${NB}رسید\\s*پرداخت",
                    "(?<!اولین\\s)پرداخت\\s*(?:موفق|بانکی.{0,60}با\\s*موفقیت|قبض\\s*[:\\s]\\s*[\\d,-]+)",
                    "بانک\\s+\\S+.{0,80}(?:مبلغ\\s*[:\\s]*[\\d,]+|حساب\\s*[:\\s]*\\d|کارت\\s*[:\\s*]*\\d|مانده\\s*[:\\s]*[\\d,]+|شماره\\s*پیگیری\\s*[:\\s]*\\d|شعبه\\s*\\d+)",
                    "بلیت\\s*امنیتی\\s*انتقال\\s*وجه|انتقال\\s*وجه\\s*پایا|از\\s*حساب\\s*شما\\s*پرید|تمامی\\s*شعب(?:ه\\s*های)?\\s*بانک",
                    "شماره\\s*پیگیری\\s*(?:بانکی)?\\s*[:\\s]*\\d|کد\\s*پیگیری\\s*(?:خرید|سفارش|پرداخت|مرسوله)?\\s*[:\\s]*\\d|پیگیری\\s*:\\s*\\d{6,}",
                    "شارژ\\s*انجام\\s*شد|با\\s*تشکر\\s*از\\s*پرداخت\\s*شما|به\\s*اعتبار\\s*حساب\\s*اصلی\\s*شما|گزارش\\s*اعتبار\\s*سنجی|اعتبار\\s*سنجی\\s*بانکی\\s*شما.{0,40}با\\s*موفقیت",
                    "ورود\\s*\\n\\s*\\d{8}\\s+\\d{2}:\\d{2}\\s*\\n\\s*غیرفعالسازی|گذرواژه\\s*(?:ی\\s*)?جدید\\s*:",
                    // Loan / insurance installments, bills and credit due notices
                    "(?:دریافت|پرداخت|عدم\\s*پرداخت)\\s*(?:قسط|اقساط)\\s*تسهیلات|تسهیلات\\s*شماره\\s*[\\d-]+.{0,40}تسویه\\s*شد|شماره\\s*قرارداد\\s*[\\d-]+.{0,40}سررسید|وام\\s*ازدواج\\s*به\\s*بانک|تکمیل\\s*فرآیند\\s*درخواست\\s*تسهیلات",
                    "سررسید\\s*(?:اقساط|تسهیلات|سرویس\\s*اعتباری|پرداخت\\s*قسط|قسط|صورت\\s*حساب)|موعد\\s*پرداخت\\s*(?:قسط|صورت\\s*حساب)",
                    "بدهی\\s*سرویس\\s*اعتباری|جریمه\\s*(?:ی\\s*)?دیرکرد|درخواست\\s*اختصاص\\s*اعتبار\\s*با\\s*موفقیت",
                    "شناسه\\s*قبض.{0,50}شناسه\\s*پرداخت",
                    "صورت\\s*حساب\\s*(?:دوره|میاندوره|اسنپ\\s*پی|[:\\s]*\\d{5,})|کارکرد\\s*میاندوره|کل\\s*کارکرد\\s*شما.{0,40}ریال|بدهی\\s*پیشین\\s*خط\\s*شما|بدهی\\s*معوقه.{0,40}مسدود\\s*شد",
                    "تاریخ\\s*قرائت\\s*:|شماره\\s*اشتراک\\s*:\\s*\\d+|سریال\\s*کنتور|شرکت\\s*(?:آب\\s*و\\s*فاضلاب|گاز\\s*استان)|تخفیف\\s*مبلغ\\s*آب\\s*بها|مدیریت\\s*مصرف.{0,40}منابع\\s*آبی|اصلاحی.{0,30}بدهی|الگوی\\s*مصرف\\s*برای\\s*هر\\s*شهروند",
                    // Wallet and staking payout notices
                    "به\\s*(?:حساب\\s*)?(?:کیف\\s*پول|حساب\\s*اعتباری).{0,50}(?:افزوده\\s*شد|اضافه\\s*گردید|واریز\\s*گردید|شارژ\\s*شد)",
                    "کیف\\s*پول.{0,30}شما\\s*بابت\\s*خرید.{0,60}شارژ\\s*شد|به\\s*اعتبار\\s*قبلی.{0,30}افزوده|کیف\\s*پول\\s*پیش\\s*فرضت.{0,30}تغییر\\s*کرد",
                    "طرح\\s*استیکینگ.{0,40}(?:به\\s*پایان\\s*رسید|شما\\s*فعال\\s*شد)|دارایی\\s*اولیه\\s*و\\s*سود\\s*شما",
                    "واریز\\s*و\\s*برداشت\\s*رمزارزی\\s*و\\s*تومانی.{0,40}پایدار",
                    // Highway tolls and insurance policies
                    "برای\\s*شما\\s*عوارض\\s*آزادراهی\\s*ثبت\\s*شده|عوارض\\s*آزادراهی\\s*جدیدی\\s*ثبت\\s*شده|پرداخت\\s*خودکار\\s*عوارض\\s*آزادراهی.{0,30}فعال\\s*شد",
                    "بیمه\\s*(?:شخص\\s*)?ثالث.{0,40}(?:منقضی\\s*می\\s*شود|باقیست)|بیمه\\s*گذار\\s*محترم|بیمه\\s*نامه\\s*شخص\\s*ثالث|رتبه\\s*اعتباری\\s*شما\\s*جهت\\s*صدور\\s*بیمه\\s*نامه",
                    // Telecom SIM and data package status alerts
                    "(?:حجم\\s*بسته|حجم\\s*باقیمانده|باقیمانده\\s*بسته|حجم\\s*(?:سرویس\\s*)?اینترنت).{0,60}(?:استفاده\\s*کرده|مصرف\\s*کرده|مصرف\\s*شد|باقی\\s*مانده|تمام\\s*شد|مگ|گیگ|کمتر\\s*از)",
                    "بسته\\s*شما\\s*رو\\s*به\\s*اتمام\\s*است|اعتبار\\s*بسته.{0,50}به\\s*اتمام\\s*می\\s*رسد|مهلت\\s*(?:استفاده\\s*از\\s*|زمانی\\s*)?بسته\\s*اینترنت.{0,120}(?:به\\s*پایان|منقضی)",
                    "تا\\s*پایان\\s*قرارداد\\s*اینترنت\\s*شما\\s*باقیمانده|تنها\\s*\\d{1,2}\\s*%\\s*از\\s*اعتبار\\s*بسته\\s*مکالمه.{0,60}باقی\\s*مانده|تنها\\s*\\d+\\s*روز\\s*از\\s*اشتراک.{0,30}شما\\s*باقی\\s*مانده",
                    "(?:بسته|طرح)\\s*(?:اینترنت|یکماهه|یکروزه|هفتگی|\\d+\\s*روزه|\\d+\\s*گیگ).{0,140}(?:فعال\\s*شد|فعال\\s*نشد|رو\\s*به\\s*اتمام|تمدید\\s*شد|معتبر\\s*است)",
                    "هدیه\\s*فعال\\s*سازی\\s*سیم\\s*کارت.{0,130}فعال\\s*شد|سیم\\s*کارت\\s*اعتباری\\s*شما\\s*با\\s*موفقیت\\s*دائمی\\s*شد",
                    "سرویس\\s*رایگان.{0,40}برای\\s*شما\\s*فعال\\s*(?:شد|گردید)|پیش\\s*پرداخت\\s*برای\\s*شما\\s*فعال\\s*شد|یک\\s*عدد\\s*سرویس\\s*TDLTE|عضویت\\s*شما\\s*لغو\\s*گردید|اپلیکیشن\\s*رمزساز",
                    "طبق\\s*تعرفه\\s*(?:مصرف\\s*)?آزاد\\s*محاسبه|تنظیمات\\s*اینترنت\\s*گوشی\\s*شما\\s*ارسال\\s*شد|درخواست\\s*شارژ/پرداخت.{0,50}ثبت\\s*و\\s*اجرا\\s*شد|زمان\\s*اجرای\\s*عملیات\\s*شما\\s*منقضی\\s*شد",
                    "پیامک\\s*شما\\s*به\\s*دلیل\\s*نداشتن\\s*اعتبار\\s*کافی\\s*ارسال\\s*نشد|نسخه\\s*فعلی\\s*اپلیکیشن.{0,40}از\\s*دسترس\\s*خارج\\s*شده",
                    // Orders, refunds, deliveries, rides, tickets, medical and registrations
                    "(?:وضعیت\\s*)?سفارش(?:تان|تون|\\s*شما|\\s*شماره\\s*[A-Z0-9]+|\\s*\\d+\\s*شما).{0,50}(?:ثبت\\s*شد|تایید\\s*شد|ارسال\\s*شد|تحویل|آماده|لغو\\s*شد|استرداد\\s*وجه|مسترد|تغییر\\s*یافت)",
                    "مبلغ\\s*سفارش.{0,50}عودت\\s*داده\\s*شد|پیگیری\\s*سفارش|خرید\\s*شما\\s*با\\s*موفقیت\\s*انجام\\s*شد|خرید\\s*بلیت\\s*پرواز\\s*شما\\s*با\\s*موفقیت|رسید\\s*خرید.{0,120}(?:ش\\s*پیگیری|کد\\s*پیگیری)|بابت\\s*تاخیر\\s*پیش\\s*آمده\\s*از\\s*شما\\s*پوزش",
                    "کد\\s*پذیرش\\s*[:\\s]*\\d+|بسته\\s*شما\\s*با\\s*کد\\s*\\d+.{0,30}ثبت\\s*شد|کد\\s*تحویل\\s*[:\\s]*\\d{3,8}|تحویل\\s*گیرنده\\s*گردید|بارنامه\\s*\\d+",
                    "(?:بلیط|بلیت)(?:\\s*های)?\\s*شما.{0,60}(?:صادر\\s*شد|پرواز|قطار|اتوبوس|مسیر)|دانلود\\s*تصویر\\s*(?:بلیت|بلیط)\\s*شما|کد\\s*(?:بلیط|بلیت|رزرو)\\s*[:\\s]*[A-Z0-9]{4,}",
                    "رزرو\\s*شما\\s*با\\s*موفقیت\\s*صادر\\s*شد|رزرو\\s*خودکار\\s*(?:بلیط|بلیت)|(?:بلیط|بلیت|قطار|پرواز|اتوبوس).{0,70}دارای(?:\\s*\\d+\\s*نفر)?\\s*ظرفیت\\s*شد",
                    "(?:قطار|پرواز|اتوبوس)\\s*مدنظر\\s*شما.{0,60}موجود\\s*شده\\s*است|شرایط\\s*سفر\\s*و\\s*استرداد\\s*پرواز",
                    "قطار\\d+س\\d+کوپه|سریال\\s*خرید.{0,60}شماره\\s*قطار",
                    "دقیقه\\s*دیگر\\s*می\\s*رسد|هزینه\\s*سفر\\s*شما\\s*کاهش\\s*پیدا\\s*کرد",
                    "نسخه\\s*مربوط\\s*به\\s*آخرین\\s*مشاوره\\s*شما|تصاویر\\s*پزشکی\\s*خود|وقت\\s*تعیین\\s*شده\\s*برای\\s*شما|اکانت\\s+\\S+\\s+آماده\\s*است|آگهی\\s*مفقودی\\s*روزنامه",
                    "یادآوری\\s*(?:[«\"']|سفارش\\s*ناهار)|ثبت\\s*نام(?:ت|\\s*شما)\\s*(?:با\\s*موفقیت|موفقیت\\s*آمیز)|سرویس\\s*رایگان\\s*شما\\s*فعال\\s*شد|برای\\s*تایید\\s*عضویت\\s*روی\\s*لینک\\s*زیر\\s*کلیک\\s*کنید|نشانی\\s*شما\\s*با\\s*موفقیت\\s*احراز\\s*شد",
                    "اشتراک.{0,40}برای\\s*شما\\s*فعال\\s*شد|شماره\\s*های\\s*دائمی\\s*ایرانسل\\s*شامل\\s*مزایای\\s*زیر",
                    "تحویل\\s*(?:شد|داده\\s*شد)|کد\\s*رهگیری|مرسوله\\s*(?:شما|به\\s*شماره)",
                    "خدمات\\s*سامانه\\s*پیامک.{0,30}فعال\\s*است|اکنون\\s*فعال\\s*و\\s*در\\s*دسترس\\s*است|مجددا\\s*در\\s*دسترس\\s*هستند|مشکل\\s*سرویس.{0,30}برطرف\\s*شده|با\\s*(?:اختلال|مشکل)\\s*همراه\\s*(?:خواهد\\s*بود|بود)|با\\s*توجه\\s*به\\s*اختلال\\s*در\\s*شبکه",
                    "سریال\\s*ثبت\\s*نام\\s*آزمون|شماره\\s*سریال\\s*[\\n\\r:\\s]*\\d{8,}|رسید\\s*انتخاب\\s*رشته|پذیرفته\\s*شده\\s*گرامی.{0,60}دانشگاه|استعلام\\s*تحصیلی",
                    "امروز\\s*ساعت\\s*\\d{1,2}:\\d{2}\\s*وبینار.{0,50}داری|آزمون\\s*ورودی.{0,60}فردا\\s*ساعت|مرحله\\s*اول\\s*از\\s*هکتون",
                    "نام\\s*کاربری\\s*و\\s*کلمه\\s*عبور\\s*شما",
                    // Account security and official anti-fraud / public-service advisories
                    "reset\\s+your\\s+\\w+\\s+password|someone\\s+else\\s+might\\s+have\\s+accessed",
                    "کلاهبرداری\\s*می\\s*باشد|مراقب\\s*کلاهبرداران|افراد\\s*کلاهبردار|کلاهبرداران\\s*سایبری|توصیه\\s*پلیس\\s*فتا|جعلی\\s*و\\s*به\\s*قصد\\s*سرقت|فریب\\s*عکس\\s*یادگاری|یک\\s*کلیک\\s*تا\\s*فاجعه|نصب\\s*برنامک\\s*های\\s*اندرویدی|به\\s*پیامک\\s*هایی\\s*با\\s*مضامینی\\s*همچون\\s*برنده\\s*شدن",
                    "سازمان\\s*بازرسی\\s*کل\\s*کشور|نظام\\s*بهداشتی\\s*کشور|سامانه\\s*گلستان|دانشجویان\\s*عزیز.{0,60}(?:نظرسنجی|آیین\\s*نامه)|ضمن\\s*تشکر\\s*از\\s*مراجعه\\s*حضوری|نظرسنجی\\s*بانک\\s*مرکزی|بانک\\s*مرکزی\\s*به\\s*منظور\\s*ارزیابی|با\\s*عدم\\s*استفاده\\s*از\\s*وسایل\\s*برقی\\s*پرمصرف|در\\s*انتخابات\\s*شرکت\\s*می\\s*کنیم|اخطار\\s*\\d+.{0,60}مطابق\\s*قانون|تنبلی\\s*چشم|ستاد\\s*معاینه\\s*فنی",
                    "تخفیف\\s*مجازات",
                ),
                SpamPatternGroup.LINKS to listOf(
                    "https?://",
                    "www\\.",
                    BARE_HOST,
                ),
                SpamPatternGroup.MARKETING to listOf(
                    "مجانی",
                    "رایگان",
                    "جوایز",
                    "جایزه\\s*ویژه",
                    "جایزه",
                    "قرعه(?:$ZWNJ\\s*کشی)?",
                    "هدیه\\s*رایگان",
                    "هدیه\\s*ویژه",
                    "هدیه",
                    "جشنواره",
                    "کنسرت",
                    "${NB}اجرای?$NE",
                    "تئاتر",
                    "تیاتر",
                    "همایش",
                    "${NB}بلیط$NE",
                    "${NB}بلیت$NE",
                    "خرید\\s*بلیط",
                    "خرید\\s*بلیت",
                    "خرید\\s*👇",
                    "کمپین",
                    "فروش\\s*ویژه",
                    "فرصت\\s*محدود",
                    "فرصت\\s*طلایی",
                    "فقط\\s*امروز",
                    "آخرین\\s*مهلت",
                    "برنده\\s*شو",
                    "برنده\\s*شد",
                    "شما\\s*برنده",
                    "شانس\\s*برنده",
                    "بسته\\s*ویژه",
                    "بسته\\s*رایگان",
                    "بسته\\s*پیشنهادی",
                    "خرید\\s*بسته",
                    "کلیک\\s*کنید",
                    "ثبت$ZWNJ\\s*نام\\s*کنید",
                    "همین\\s*حالا\\s*بخر",
                    "پیش$ZWNJ\\s*فروش",
                    "پیشنهاد\\s*شگفت",
                    "همین\\s*(?:حالا|الان)",
                    "از\\s*دست\\s*نده",
                    "جا\\s*نمون",
                    "فقط\\s*تا",
                    "تا\\s*دیر\\s*نشده",
                    "لذت\\s*ببر",
                    "با\\s*خیال\\s*راحت",
                    "دعوتید",
                    "بدون\\s*هزینه",
                    "سفارش\\s*(?:بده|دهید)",
                    "خرید\\s*کن",
                    "ثبت\\s*نام\\s*(?:در|از|رایگان|کن)",
                    "بشتابید",
                    "تکمیل\\s*ظرفیت",
                    "دریافت\\s*(?:آنی|اعتبار|تسهیلات|وام)",
                    "ارسال\\s*(?:عدد\\s*)?(?:\\d{1,4}|[A-Za-z])(?:\\s*به\\s*\\d+)?(?!\\d)",
                    "ارسال\\s*کد\\s*به",
                    "شرح\\s*\\d{1,2}\\b",
                    "شرح\\s*[:=]\\s*[A-Za-z0-9]\\b",
                    "سفارش\\s*آنلاین",
                    "بفروش\\s*می\\s*رسد",
                    "پخش\\s*زنده",
                    "تسهیلات",
                    "${NB}وام$NE",
                    "اعتبار\\s*خرید",
                    "بدون\\s*کارمزد",
                    "اقساط\\s*بدون",
                    "سرمایه\\s*گذاری",
                    "طلای\\s*(?:آب\\s*شده|دیجیتال)",
                    "ارزش\\s*سرمایه",
                    "رمزارز",
                    "${NB}تتر$NE",
                    "صرافی",
                    "استیکینگ",
                    "تریدر",
                    "سود\\s*(?:ثابت|ماهانه|روزانه|سالانه)",
                    "درآمد\\s*ماهانه",
                    "پس\\s*انداز",
                    "آخر\\s*ماه\\s*پرداخت\\s*کن",
                    "بعدا\\s*پرداخت\\s*کن",
                    "وبینار",
                    "بوت\\s*کمپ",
                    "کنکور",
                    "دوره\\s*(?:های\\s*)?آموزشی",
                    "کلاس\\s*رایگان",
                    "نظر\\s*سنجی",
                    "سنجش\\s*رضایت",
                    "پویش",
                    "کارزار",
                    "بپیوندید",
                    "پیشنهاد\\s*ما",
                    "آوای?\\s*انتظار",
                    "آواهای\\s*(?:انتظار|پرطرفدار)",
                    "شنیدن\\s*آواها",
                    "فرصت\\s*های\\s*شغلی",
                    "آگهی\\s*شغلی",
                    "استخدام",
                    "اعتباری\\s*به\\s*دائمی",
                    "سیم\\s*کارتت\\s*رو\\s*دائمی",
                    "رزرو\\s*(?:کن|پرواز|هتل|ویلا|تور|از)",
                    "فیلم\\s*(?:و\\s*سریال|اکشن|جدید)",
                    "تماشا\\s*(?:کن|در)",
                    "اکران\\s*آنلاین",
                    "ویژه\\s*برنامه",
                    "بدون\\s*مدرک\\s*زبان",
                    "مهاجرت\\s*(?:فوری|تضمینی)",
                    "دعوتنامه\\s*تضمینی",
                    "تا\\s*\\d{1,2}\\s*%",
                    "\\d{1,2}\\s*%\\s*(?:زیر\\s*قیمت|سود|کش\\s*بک)",
                    "(?:میلیون|هزار)\\s*(?:تومان|تومن)\\s*(?:اعتبار|وام|تسهیلات|جایزه|هدیه|درآمد|پاداش)",
                    "خرید\\s*(?:آنلاین|طلا|از)",
                    "فروش\\s*(?:فوری|اقساطی)",
                    "بهترین\\s*قیمت",
                    "لینک\\s*(?:تماشا|دانلود)",
                    "مشاهده\\s*(?:طرح|پیشنهاد|لیست\\s*قیمت)",
                    "نصب\\s*کن",
                    "عضو\\s*ناوگان",
                    "فالو\\s*کنید",
                    "اپرای",
                    "بازگشت\\s*طلایی",
                    "به\\s*صرفه",
                    "\\bsale\\b",
                    "\\bdiscount",
                    "\\bcoupon",
                    "promo\\s*code",
                    "special\\s*offer",
                    "limited\\s*time",
                    "you\\s*have\\s*won",
                    "claim\\s*your",
                    "\\bfree\\s+(?:entry|msg|call|text|txt|ringtone|mobile|gift|delivery|minutes|texts|video|tones?)\\b",
                    "\\b(?:win|won)\\s+(?:a|£|\\$|cash|up\\s+to)\\b",
                    "\\bcash\\s*prize\\b",
                    "\\bcall\\s+(?:now|free|0[789]\\d{2}|from\\s+landline)\\b",
                    "\\b(?:txt|text)\\s+[a-z0-9]+\\s+to\\s+\\d{4,6}\\b",
                    "\\b(?:reply|text|txt)\\s+stop\\b",
                    "\\bto\\s+unsubscribe\\b",
                    "\\bclaim\\s+(?:now|ur|by\\s+calling)\\b",
                    "\\bawarded\\b",
                    "\\bguaranteed\\b",
                    "\\bselected\\s+to\\s+(?:receive|win)\\b",
                    "\\bringtone\\b",
                    "\\b18\\+\\b",
                    "\\b£\\d{2,}",
                    "\\b(?:150p|100p|50p)/",
                    "\\bcs\\s*\\d{4,}",
                    "\\bpo\\s*box\\b",
                ),
                SpamPatternGroup.PROMO_STRONG to listOf(
                    "تخفیف",
                    "${NB}حراجی?$NE",
                    "بلک$ZWNJ\\s*فرایدی",
                    "black\\s*friday",
                    "cyber\\s*monday",
                    "flash\\s*sale",
                    "(?<!$DIGIT)$DIGIT{1,3}\\s*[%٪]\\s*off\\b",
                    "${NB}قسطی$NE",
                    "${NB}اقساطی$NE",
                    "از\\s*دم\\s*قسط",
                    "بدون\\s*(?:\\d+\\s*(?:ریال|تومان)\\s*)?پیش\\s*پرداخت",
                    "بدون\\s*(?:چک\\s*و\\s*)?ضامن",
                    "بدون\\s*پیش\\s*و\\s*چک",
                    "\\d{1,2}\\s*قسط\\b",
                    "اقساط\\s*بدون\\s*سود",
                    "سفارش\\s*بده",
                    "آوای?\\s*انتظار",
                    "آواهای\\s*(?:انتظار|پرطرفدار)",
                    "شنیدن\\s*آواها",
                    "\\d{1,2}\\s*%\\s*کل\\s*کالا",
                    "t\\.me/proxy\\?",
                ),
                SpamPatternGroup.PROMO_EMOJI to listOf(
                    // Celebrate / gift
                    "🎉", "🎊", "🎁", "🏆", "🥇", "🎂", "🥳",
                    // Urgency / money / shop / layout pointers
                    "🔥", "💥", "💰", "💸", "💵", "🛒", "🛍", "📣", "📢", "⏰$VS16", "⏱$VS16",
                    "👇", "👈", "🔴", "🔵", "🟢", "🟠", "🟡", "⚫", "🔰", "📌", "✨", "🌟", "⭐$VS16",
                    "💎", "🎯", "🤩", "🌐", "🎵", "🎧", "🎭", "🍿",
                    // Food promo
                    "🍕", "🍔", "🍟", "🥤", "🍝", "🍰",
                    // Bulk-layout marks normal people rarely use in texts
                    "✅", "✔$VS16", "☑$VS16", "📍",
                ),
                SpamPatternGroup.PROMO_EMOJI_WEAK to listOf(
                    "😊", "😃", "😁", "😍", "😌", "☺$VS16", "❤$VS16", "💕", "🌸", "🌹",
                ),
            ),
        )

        /** Groups missing from [json] keep their defaults; unreadable JSON means all defaults. */
        fun fromJson(json: String?): SpamPatterns {
            if (json.isNullOrBlank()) return DEFAULT
            return try {
                val obj = JSONObject(json)
                SpamPatterns(
                    SpamPatternGroup.entries.associateWith { group ->
                        val array = obj.optJSONArray(group.key) ?: return@associateWith DEFAULT[group]
                        (0 until array.length()).map { array.getString(it) }.filter { it.isNotBlank() }
                    },
                )
            } catch (_: JSONException) {
                DEFAULT
            }
        }

        /**
         * [pattern] as the filter matches it: folded like the body ([foldSpamText]), so a pattern
         * typed with ZWNJ, Persian digits or Arabic Yeh matches the text it was copied from. A
         * character the fold drops goes with its quantifier: «تـ*خفیف» is «تخفیف», not «خفیف» with
         * an optional «ت».
         */
        fun compile(pattern: String): Regex = Regex(foldSpamText(withoutIgnored(pattern)).folded, RegexOption.IGNORE_CASE)

        private val QUANTIFIER = Regex("(?:[*+?]|\\{\\d+(?:,\\d*)?\\})[?+]?")

        private fun withoutIgnored(pattern: String): String = buildString {
            var i = 0
            while (i < pattern.length) {
                if (pattern[i].isIgnoredForMatching()) {
                    i = QUANTIFIER.matchAt(pattern, i + 1)?.let { it.range.last + 1 } ?: (i + 1)
                } else {
                    append(pattern[i])
                    i++
                }
            }
        }

        /** Why [pattern] can't be saved, or null when it can. */
        fun problem(pattern: String): PatternProblem? {
            val regex = try {
                compile(pattern)
            } catch (e: IllegalArgumentException) {
                return PatternProblem.Invalid(e.message?.lineSequence()?.firstOrNull() ?: "invalid")
            }
            return PatternProblem.MatchesEmpty.takeIf { regex.containsMatchIn("") }
        }
    }
}

/**
 * Text as patterns and phrases see it, and where each of its characters came from: [starts] holds
 * a folded character's index in the original, and [ends] the last index it covers there, which
 * takes in the dropped marks and tatweel right after it.
 */
class SpamText(val folded: String, private val starts: IntArray, private val ends: IntArray) {
    /** The characters of the original text that a match in [folded] covers. */
    fun originalRange(range: IntRange): IntRange = starts[range.first]..ends[range.last]
}

/**
 * Folds [text] for matching: Arabic/Persian digits to ASCII, Yeh/Kaf variants to Persian, ZWNJ to a
 * space, and tatweel, Arabic diacritics and invisible format characters (ZWJ, direction marks and
 * isolates) dropped, so «تـخـفـیـف», «جَشنواره» and a number wrapped in isolates read as typed.
 */
fun foldSpamText(text: String): SpamText {
    val folded = StringBuilder(text.length)
    val starts = IntArray(text.length)
    val ends = IntArray(text.length)
    text.forEachIndexed { index, c ->
        if (c.isIgnoredForMatching()) {
            // A diacritic belongs to the letter before it, so a highlight doesn't split the two.
            if (folded.isNotEmpty()) ends[folded.length - 1] = index
            return@forEachIndexed
        }
        starts[folded.length] = index
        ends[folded.length] = index
        folded.append(
            when (c) {
                '\u064A', '\u0649' -> '\u06CC' // Arabic Yeh / Alef Maqsura → Persian Yeh
                '\u0643' -> '\u06A9' // Arabic Kaf → Persian Kaf
                '\u0623', '\u0625', '\u0671' -> '\u0627' // Alef variants → bare Alef
                '\u0629', '\u06C0' -> '\u0647' // Ta Marbuta / Heh with Yeh → Heh
                '\u0624' -> '\u0648' // Waw with Hamza → Waw
                '\u066A' -> '%' // Arabic percent → ASCII percent
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0') // Persian digits
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660') // Arabic-Indic digits
                '\u200c', '\u00A0' -> ' ' // ZWNJ / NBSP → space
                else -> c
            },
        )
    }
    return SpamText(folded.toString(), starts, ends)
}

private fun Char.isIgnoredForMatching() = when (this) {
    '\u200c' -> false // ZWNJ separates words: it folds to a space
    '\u0640', // tatweel
    in '\u064B'..'\u065F', '\u0670', // Arabic diacritics and superscript alef
    -> true
    // ZWJ, LRM/RLM/ALM, bidi embeddings and isolates, soft hyphen, BOM
    else -> category == CharCategory.FORMAT
}

/**
 * Turns stored patterns into ordinary text for the Detection rules page: no regex syntax, just
 * the word or emoji people would recognize in a message. A pattern that is still regex after the
 * simple rewrites (a character class, a repeat, alternatives) has no plain label and is left out.
 */
fun plainFilterLabels(patterns: List<String>): List<String> = patterns.map { pattern ->
    pattern
        .replace(WORD_START, "")
        .replace(NB, "")
        .replace(NE, "")
        .replace("\\uFE0F?", "")
        .replace("[\\u200c ]?", "\u200c")
        .replace("\\b", "")
        .replace("(?:", "")
        .replace(")?", "")
        .replace("\\s*", " ")
        .replace("\\s+", " ")
        .replace("\\\\", "")
        .replace("\\", "")
        .replace("?", "")
        .replace(Regex(" +"), " ")
        .replace("\u200c ", "\u200c")
        .trim()
}.filter { it.isNotEmpty() && it.none { c -> c in REGEX_SYNTAX } }.distinct()

/** Start of a Persian word. `\b` sees Persian letters on Android but not on JDK 19+, where tests run. */
private const val WORD_START = "(?<![\\p{L}\\p{N}_])"
private const val NB = "(?<!\\p{L})"
private const val NE = "(?!\\p{L})"
private const val REGEX_SYNTAX = "[](){}|?*+^$"

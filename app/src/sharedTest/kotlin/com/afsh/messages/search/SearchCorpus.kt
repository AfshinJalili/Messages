package com.afsh.messages.search

import java.util.Random

/**
 * The search benchmark's data: synthetic names, messages and numbers with the answer search must give.
 *
 * Every answer follows from how its case was built, never from the app's folding. A positive case writes one
 * phrase two ways that people treat as the same text (another case, keyboard, digit script or joiner). A
 * negative case swaps in a letter or digit that the stored text does not have. The seed is fixed, so a failure
 * names the same case on every run, on the JVM and on a device.
 */

/** Where a query is typed. */
enum class Surface { CHAT_NAME, MESSAGE, FILENAME, IN_CHAT, NEW_MESSAGE }

/** What a case is about. [issue] is the number of the search bug it guards; 0 is behaviour that must stay. */
enum class SearchTopic(val issue: Int) {
    PLAIN(0),
    ENGLISH_CASE(0),
    OTHER_SCRIPT_CASE(0),
    ARABIC_KEYBOARD(2),
    PHONE_NUMBER(4),
    DIGITS_AND_JOINERS(5),
    ACCENTS_AND_MARKS(5),
    SPACES_AROUND(6),
    WILDCARDS(7),
    DIGIT_IN_NAME(8),
    MIXED(5),
}

/** [stored] is what a phone holds, [query] what a person types, and [found] whether search must show it. */
data class TextCase(
    val topic: SearchTopic,
    val stored: String,
    val query: String,
    val found: Boolean,
    /** The part of [stored] a highlight must cover, when [found]. */
    val highlight: String? = null,
)

/** A name and [number] in the phone, and whether [query] must find them by the number. */
data class NumberCase(val topic: SearchTopic, val name: String, val number: String, val query: String, val found: Boolean)

object SearchCorpus {
    private const val SEED = 20_261_222L
    private const val ZWNJ = '\u200c'

    private val english = listOf(
        "Ali Rezaei", "Sara", "McDonald", "iPhone", "HELLO World", "invoice", "Meeting Room", "eBay", "NASA", "Order",
        "john smith", "WhatsApp", "delivery", "Istanbul", "Tehran", "PayPal", "Dr. Miller", "USA", "wifi", "O'Brien",
    )
    private val otherScripts = listOf("Émilie", "Иван Петров", "Ångström", "ÇELIK", "Ñandú", "ΑΘΗΝΑ", "Жанна", "ÖZGE")

    /** Written with the Persian keyboard; the generator retypes them on an Arabic one. */
    private val persianWithYehOrKaf = listOf(
        "علی", "کتاب", "کیان", "یکی", "مریم کریمی", "بانک ملی", "تاکسی", "پیک", "شرکت", "یاسمن", "کد تخفیف", "نیکی", "کاوه کیانی",
    )
    private val persianJoined = listOf("می${ZWNJ}خوام", "کتاب${ZWNJ}ها", "نیم${ZWNJ}فاصله", "خانه${ZWNJ}ام", "بلک${ZWNJ}فرایدی", "علی${ZWNJ}رضا")
    private val numbersInText = listOf("1234", "98765", "2026", "500", "40718", "1403")
    private val accents = listOf("José" to "Jose", "café" to "cafe", "Zoë" to "Zoe", "Müller" to "Muller", "Łukasz é" to "Łukasz e", "naïve" to "naive")
    private val arabicMarks = listOf("مُحَمَّد" to "محمد", "سـلام" to "سلام", "تـخـفـیـف" to "تخفیف", "أحمد" to "احمد", "مؤمن" to "مومن", "آرش" to "ارش")

    private val englishFrames = listOf("%s", "see %s soon", "Re: %s, ok?", "to %s", "%s!", "line one\n%s")
    private val persianFrames = listOf("%s", "سلام %s", "%s رسید", "برای %s لطفا", "«%s»", "خط اول\n%s")

    /** Letters no word or frame above has, so a query with one can match nothing. */
    private const val ABSENT_LATIN = "qQ"
    private const val ABSENT_PERSIAN = "ژظ"

    val textCases: List<TextCase> by lazy {
        val random = Random(SEED)
        val cases = LinkedHashSet<TextCase>()
        fun add(topic: SearchTopic, frame: String, stored: String, query: String) {
            cases += TextCase(topic, frame.replace("%s", stored), query, found = true, highlight = stored)
        }
        fun addMiss(topic: SearchTopic, frame: String, stored: String, query: String) {
            val absent = if (query.any { it in '\u0600'..'\u06FF' }) ABSENT_PERSIAN else ABSENT_LATIN
            val at = query.indices.filter { query[it].isLetter() }.let { it[random.nextInt(it.size)] }
            val wrong = query.replaceRange(at, at + 1, absent[random.nextInt(absent.length)].toString())
            cases += TextCase(topic, frame.replace("%s", stored), wrong, found = false)
        }

        for (word in english) for (frame in englishFrames + persianFrames.take(2)) {
            add(SearchTopic.PLAIN, frame, word, word)
            for (query in setOf(word.lowercase(), word.uppercase(), mixCase(word, random), mixCase(word, random))) {
                add(SearchTopic.ENGLISH_CASE, frame, word, query)
                add(SearchTopic.ENGLISH_CASE, frame, query, word)
                add(SearchTopic.ENGLISH_CASE, frame, query, mixCase(word, random))
                addMiss(SearchTopic.ENGLISH_CASE, frame, word, query)
            }
            for (padded in listOf("$word ", " $word", "  $word  ", "$word\t")) add(SearchTopic.SPACES_AROUND, frame, word, padded)
        }
        for (word in otherScripts) for (frame in englishFrames) {
            add(SearchTopic.PLAIN, frame, word, word)
            add(SearchTopic.OTHER_SCRIPT_CASE, frame, word, word.lowercase())
            add(SearchTopic.OTHER_SCRIPT_CASE, frame, word, word.uppercase())
            add(SearchTopic.OTHER_SCRIPT_CASE, frame, word.lowercase(), word.uppercase())
            addMiss(SearchTopic.OTHER_SCRIPT_CASE, frame, word, word.lowercase())
        }
        for (word in persianWithYehOrKaf) for (frame in persianFrames + englishFrames.take(2)) {
            add(SearchTopic.PLAIN, frame, word, word)
            for (typed in setOf(arabicKeyboard(word), word.replace('ی', 'ي'), word.replace('ک', 'ك'), word.replace('ی', 'ى'))) {
                if (typed == word) continue
                add(SearchTopic.ARABIC_KEYBOARD, frame, typed, word)
                add(SearchTopic.ARABIC_KEYBOARD, frame, word, typed)
                addMiss(SearchTopic.ARABIC_KEYBOARD, frame, typed, word)
            }
        }
        for (word in persianJoined) for (frame in persianFrames) {
            val ways = listOf(word, word.replace(ZWNJ, ' '), word.replace("$ZWNJ", ""))
            for (stored in ways) for (query in ways) {
                // A plain space is a real gap: joined text and spaced text are only the same through a ZWNJ.
                if ((' ' in stored && ZWNJ !in query && ' ' !in query) || (' ' in query && ZWNJ !in stored && ' ' !in stored)) continue
                val topic = if (stored == query) SearchTopic.PLAIN else SearchTopic.DIGITS_AND_JOINERS
                add(topic, frame, stored, query)
            }
            addMiss(SearchTopic.DIGITS_AND_JOINERS, frame, word, word.replace(ZWNJ, ' '))
        }
        for (number in numbersInText) for (frame in persianFrames + englishFrames) {
            val scripts = listOf(number, digits(number, '۰'), digits(number, '٠'))
            for (stored in scripts) for (query in scripts) {
                val topic = if (stored == query) SearchTopic.PLAIN else SearchTopic.DIGITS_AND_JOINERS
                add(topic, frame, stored, query)
                // 6 is in no number above but 2026, where doubling it makes the miss.
                val wrong = if (number == "2026") query + query.last() else query.dropLast(1) + digits("6", scriptZero(query))
                cases += TextCase(topic, frame.replace("%s", stored), wrong, found = false)
            }
        }
        for ((marked, plain) in accents + arabicMarks) for (frame in if (marked[0] in '\u0600'..'\u06FF') persianFrames else englishFrames) {
            add(SearchTopic.ACCENTS_AND_MARKS, frame, marked, plain)
            add(SearchTopic.ACCENTS_AND_MARKS, frame, plain, marked)
            addMiss(SearchTopic.ACCENTS_AND_MARKS, frame, marked, plain)
        }
        for (frame in englishFrames + persianFrames) {
            for (text in listOf("50% off", "file_name", "100%", "a\\b", "50%_x")) {
                add(SearchTopic.WILDCARDS, frame, text, text)
                add(SearchTopic.WILDCARDS, frame, text, text.uppercase())
            }
            for ((stored, query) in listOf("price 5000" to "5%0", "fileXname" to "file_name", "hello" to "%", "hello" to "_", "hello" to "h%o", "ab" to "a\\b", "سلام" to "س_ام")) {
                cases += TextCase(SearchTopic.WILDCARDS, frame.replace("%s", stored), query, found = false)
            }
        }
        repeat(MIXED_CASES) {
            val word = english[random.nextInt(english.size)]
            val persian = persianWithYehOrKaf[random.nextInt(persianWithYehOrKaf.size)]
            val joined = persianJoined[random.nextInt(persianJoined.size)]
            val number = numbersInText[random.nextInt(numbersInText.size)]
            val parts = listOf(word, persian, joined, number).shuffled(random).take(2 + random.nextInt(3))
            val frame = (englishFrames + persianFrames).let { it[random.nextInt(it.size)] }
            val stored = parts.joinToString(" ") { disguise(it, random) }
            val query = parts.joinToString(" ") { disguise(it, random) }
            // Joined to spaced goes through a ZWNJ on one side only when the other side kept it; disguise never drops it.
            add(SearchTopic.MIXED, frame, stored, if (random.nextInt(4) == 0) "$query " else query)
            if (query.any { it.isLetter() }) addMiss(SearchTopic.MIXED, frame, stored, query)
        }
        cases.toList()
    }

    val numberCases: List<NumberCase> by lazy {
        val cases = LinkedHashSet<NumberCase>()
        fun number(stored: String, query: String, found: Boolean) {
            cases += NumberCase(SearchTopic.PHONE_NUMBER, "Mina", stored, query, found)
        }
        val writings = listOf("+989121234567", "+98 912 123 4567", "0912 123 4567", "09121234567", "0912-123-4567", "(0912) 1234567", "00989121234567", "۰۹۱۲۱۲۳۴۵۶۷")
        val queries = listOf("0912", "0912123", "0912 123", "09121234567", "+98912", "+98 912 123", "0098912", "912123", "1234567", "۰۹۱۲", "۰۹۱۲ ۱۲۳", "٠٩١٢١٢٣", "912 123", "0912-123")
        for (stored in writings) {
            queries.forEach { number(stored, it, found = true) }
            listOf("0913", "0912124", "+97912", "+98913", "7654321", "۰۹۱۳", "0912 1234568", "0021").forEach { number(stored, it, found = false) }
        }
        number("+442079460000", "020794", found = true)
        number("02079460000", "+4420794", found = true)
        number("+14155550100", "415555", found = true)
        number("+14155550100", "(415) 555", found = true)
        number("+3589121234567", "+98912", found = false)
        number("50009121234567", "+98912", found = false)
        number("12345", "0912", found = false)
        // A digit inside a name's query is part of the name, not a number to look for.
        for ((name, query) in listOf("Bank 24" to "Bank 24", "Route 7" to "route 7", "شعبه ۲۴" to "شعبه 24")) {
            cases += NumberCase(SearchTopic.DIGIT_IN_NAME, name, "+15550100", query, found = true)
            cases += NumberCase(SearchTopic.DIGIT_IN_NAME, "Mina", "+982470007", query, found = false)
        }
        cases.toList()
    }

    /** The keys of one planted message: SMS and MMS ids overlap on purpose. */
    data class Key(val id: Long, val isMms: Boolean = false)

    /** One message of a [Mailbox] and where the phone holds it. */
    data class Mail(
        val key: Key,
        val threadId: Long,
        val date: Int,
        val body: String,
        val filename: String? = null,
        val image: Boolean = false,
        /** In the app's own cache; otherwise only the phone's message store has it. */
        val cached: Boolean = true,
        val recycled: Boolean = false,
        val spam: Boolean = false,
    )

    /** What a search of a whole [Mailbox] must return, newest first. [threadId] is set for a search inside one chat. */
    data class MailboxCase(val issue: Int, val about: String, val query: String, val threadId: Long?, val expected: List<Key>)

    data class Mailbox(val mail: List<Mail>, val cases: List<MailboxCase>)

    /**
     * [size] messages over [THREADS] chats, of which the cache holds each chat's newest [CACHED_PER_THREAD], with
     * marked messages planted among them.
     */
    fun mailbox(size: Int): Mailbox {
        val random = Random(SEED)
        val filler = (english + persianWithYehOrKaf + persianJoined + englishFrames.map { it.replace("%s", "you") }).map { it.trim() }
        val mail = ArrayList<Mail>(size + PLANTED)
        val perThread = size / THREADS
        for (i in 0 until size) {
            val body = List(4 + random.nextInt(12)) { filler[random.nextInt(filler.size)] }.joinToString(" ")
            mail += Mail(Key(i + 1L), threadId = 1L + i % THREADS, date = 1_000_000 + i, body = body, cached = i / THREADS >= perThread - CACHED_PER_THREAD)
        }
        var next = size + 1L
        fun plant(age: Double, body: String, thread: Long = 1L, key: Key? = null, filename: String? = null, image: Boolean = false, cached: Boolean = false, recycled: Boolean = false, spam: Boolean = false): Mail =
            Mail(key ?: Key(next++), thread, 1_000_000 + (size * age).toInt(), body, filename, image, cached, recycled, spam).also { mail += it }

        val old = plant(0.01, "Old Zanzibar receipt")
        val oldPersian = plant(0.02, "رسيد قديمي زنگبار", thread = 2)
        val recent = plant(0.999, "new ZANZIBAR receipt", thread = 3, cached = true)
        val oldInChat = plant(0.5, "zanzibar again", thread = 1)
        plant(0.6, "zanzibar in the bin", cached = true, recycled = true)
        plant(0.7, "zanzibar spam", cached = true, spam = true)
        val mms = plant(0.3, "Zanzibar picture", thread = 4, key = Key(old.key.id, isMms = true), filename = "beach.jpg", image = true)
        val oldFile = plant(0.2, "", thread = 4, key = Key(next++, isMms = true), filename = "Quokka-گزارش.pdf")
        val newFile = plant(0.95, "", thread = 5, key = Key(next++, isMms = true), filename = "QUOKKA.jpg", image = true, cached = true)
        val cases = listOf(
            MailboxCase(1, "old and new messages, all chats", "zanzibar", null, listOf(recent, oldInChat, mms, old).map { it.key }),
            MailboxCase(1, "an old message on another keyboard", "رسید قدیمی", null, listOf(oldPersian.key)),
            MailboxCase(1, "old messages inside one chat", "Zanzibar ", 1L, listOf(plantedSpam(mail), oldInChat, old).map { it.key }),
            MailboxCase(1, "old attachment names", "quokka", null, listOf(newFile, oldFile).map { it.key }),
            MailboxCase(7, "a wildcard is plain text", "zan%bar", null, emptyList()),
            MailboxCase(7, "a wildcard inside one chat", "%", 1L, emptyList()),
            MailboxCase(0, "no match", "xylophone", null, emptyList()),
        )
        return Mailbox(mail.sortedWith(compareByDescending<Mail> { it.date }.thenByDescending { it.key.id }), cases)
    }

    /** Spam stays findable inside its own chat, where it is shown, but not from the inbox. */
    private fun plantedSpam(mail: List<Mail>) = mail.single { it.spam }

    const val THREADS = 40
    const val CACHED_PER_THREAD = 50
    private const val PLANTED = 16
    private const val MIXED_CASES = 1_500

    private fun mixCase(text: String, random: Random) = text.map { if (random.nextBoolean()) it.uppercaseChar() else it.lowercaseChar() }.joinToString("")
    private fun arabicKeyboard(text: String) = text.replace('ی', 'ي').replace('ک', 'ك')
    private fun digits(number: String, zero: Char) = number.map { zero + (it - '0') }.joinToString("")
    private fun scriptZero(number: String) = when (number.first()) {
        in '۰'..'۹' -> '۰'
        in '٠'..'٩' -> '٠'
        else -> '0'
    }

    /** [text] as another person might write it: any case, either keyboard, any digits, a space for a joiner. */
    private fun disguise(text: String, random: Random): String {
        var result = mixCase(text, random)
        if (random.nextBoolean()) result = arabicKeyboard(result)
        if (result.all { it in '0'..'9' }) result = digits(result, listOf('0', '۰', '٠')[random.nextInt(3)])
        return result
    }
}

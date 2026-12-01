package com.afsh.messages.helpers

import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Compact, pure-text linear spam scorer (quantized millilogits in `spam_model.tsv`).
 *
 * Used by [RuleBasedFilter] only as a fallback when explicit high-precision rules return
 * [FilterVerdict.NO_VERDICT] and the user is using [SpamPatterns.DEFAULT]. Scores purely from
 * general Persian/English lexical and text-structure cues — never from sender identity or
 * unsubscribe lines («لغو11») — and returns the original body ranges of the top contributing
 * tokens so Spam explanations still highlight why a message was caught.
 */
internal object SpamTextScorer {

    private const val MODEL_RESOURCE = "/spam_model.tsv"
    private const val MAX_HIGHLIGHT_TOKENS = 6

    private val URL_RX = Regex(
        "https?://\\S+|www\\.\\S+|(?<![\\w.@])(?:[\\w-]+\\.)+(?:ir|io|com|net|me|ly|app|org|co|info|xyz|link|click|site|online|tv|cc|to|eu|plus|ngo|food|shop|store|pro|ai|dev|vip|club|land|al|it)(?:/[\\w./?=&%-]*)?",
        RegexOption.IGNORE_CASE,
    )
    private val PLACEHOLDER_RX = Regex("&[a-zA-Z]+")
    private val OPT_OUT_LINE_RX = Regex(
        "(?:^|\\n)\\s*(?:لغو\\s*11|11\\s*لغو|laghv\\s*11|11l)\\b[^\\n]*",
        RegexOption.IGNORE_CASE,
    )
    private val OPT_OUT_INLINE_RX = Regex("\\b(?:لغو\\s*11|11\\s*لغو)\\b")
    private val WORD_RX = Regex("[a-zA-Z]{2,}|[\\u0621-\\u06FF]{2,}")

    private val PERCENT_RX = Regex("\\b\\d{1,2}\\s*%")
    private val USSD_RX = Regex("\\*\\d+(?:\\*\\d+)*#")
    private val TOMAN_RX = Regex("(?:تومان|تومن|میلیون|میلیارد)")
    private val RIAL_RX = Regex("ریال")
    private val EXCL_RX = Regex("[!‼️❗]")
    private val LANDLINE_RX = Regex("\\b0\\d{2,3}[- ]?\\d{6,8}\\b")
    private val EN_CURRENCY_RX = Regex("(?:£|\\$|€)\\s*\\d+|\\b\\d+\\s*(?:p/min|ppm|p/msg|gbp)\\b", RegexOption.IGNORE_CASE)
    private val EN_SHORTCODE_RX = Regex("\\b0[789]\\d{8,9}\\b|\\b\\d{5}\\b")

    private val PERSIAN_SUFFIXES = arrayOf("های", "تان", "تون", "مان", "شان", "ها")

    private class Model(
        val biasMilli: Int,
        val thresholdMilli: Int,
        val weights: Map<String, Int>,
    )

    private val model: Model? by lazy { loadModel() }

    /**
     * Returns matched [FilterMatch] spans (in original body coordinates) for the top contributing
     * tokens if the message crosses the spam threshold, or null if it stays below threshold (or the
     * model resource is unavailable).
     */
    fun matchIfSpam(
        rawBody: String,
        text: SpamText,
        hasKnownLink: Boolean,
    ): List<FilterMatch>? {
        val m = model ?: return null
        val norm = text.folded
        val hasLink = hasKnownLink || URL_RX.containsMatchIn(norm)

        // Blank out URLs, placeholders, and opt-out lines with equal-length spaces so token ranges
        // still index text.folded directly.
        val clean = blankOut(norm, URL_RX)
            .let { blankOut(it, PLACEHOLDER_RX) }
            .let { blankOut(it, OPT_OUT_LINE_RX) }
            .let { blankOut(it, OPT_OUT_INLINE_RX) }

        val tokens = ArrayList<Pair<String, IntRange>>()
        for (match in WORD_RX.findAll(clean)) {
            val rawLower = match.value.lowercase()
            val stemmed = lightStem(rawLower)
            tokens += stemmed to match.range
        }

        val seen = HashSet<String>(tokens.size * 2 + 16)
        val contributors = ArrayList<Pair<Int, IntRange>>()
        var score = m.biasMilli

        fun addFeature(key: String, span: IntRange? = null) {
            if (!seen.add(key)) return
            val w = m.weights[key] ?: return
            score += w
            if (w > 0 && span != null) {
                contributors += w to span
            }
        }

        for (i in tokens.indices) {
            val (tok, range) = tokens[i]
            addFeature("w:$tok", range)
            if (i + 1 < tokens.size) {
                val (nextTok, nextRange) = tokens[i + 1]
                addFeature("b:${tok}_$nextTok", range.first..nextRange.last)
            }
        }

        if (hasLink) addFeature("s:has_link")
        if (PERCENT_RX.containsMatchIn(norm)) addFeature("s:has_percent")
        if (USSD_RX.containsMatchIn(norm)) addFeature("s:has_ussd")
        if (TOMAN_RX.containsMatchIn(norm)) addFeature("s:has_toman")
        if (RIAL_RX.containsMatchIn(norm)) addFeature("s:has_rial")
        if (EXCL_RX.containsMatchIn(rawBody)) addFeature("s:has_excl")
        if (countChar(rawBody, '\n') >= 3) addFeature("s:multiline")
        if (rawBody.length >= 140) addFeature("s:long")
        if (rawBody.length <= 40) addFeature("s:short")
        if (LANDLINE_RX.containsMatchIn(norm)) addFeature("s:has_landline")
        if (EN_CURRENCY_RX.containsMatchIn(clean)) addFeature("s:en_currency")
        if (EN_SHORTCODE_RX.containsMatchIn(norm)) addFeature("s:en_shortcode_or_phone")
        if (hasPromoBlockEmoji(rawBody)) addFeature("s:has_emoji")
        if (hasHighEnglishCaps(clean)) addFeature("s:en_high_caps")
        if (countDigits(norm) >= 8) addFeature("s:many_digits")

        if (score < m.thresholdMilli) return null

        return contributors
            .sortedByDescending { it.first }
            .take(MAX_HIGHLIGHT_TOKENS)
            .map { FilterMatch(SpamPatternGroup.MARKETING, text.originalRange(it.second)) }
    }

    private fun lightStem(tok: String): String {
        if (tok.length >= 6 && tok[0] >= '\u0600') {
            for (suf in PERSIAN_SUFFIXES) {
                if (tok.endsWith(suf) && tok.length - suf.length >= 3) {
                    return tok.substring(0, tok.length - suf.length)
                }
            }
        }
        return tok
    }

    private fun blankOut(input: String, regex: Regex): String {
        var chars: CharArray? = null
        for (m in regex.findAll(input)) {
            if (chars == null) chars = input.toCharArray()
            for (i in m.range) {
                if (chars[i] != '\n') chars[i] = ' '
            }
        }
        return chars?.concatToString() ?: input
    }

    private fun countChar(s: String, target: Char): Int {
        var n = 0
        for (i in s.indices) if (s[i] == target) n++
        return n
    }

    private fun countDigits(s: String): Int {
        var n = 0
        for (i in s.indices) if (s[i] in '0'..'9') n++
        return n
    }

    private fun hasHighEnglishCaps(s: String): Boolean {
        var total = 0
        var upper = 0
        for (i in s.indices) {
            val c = s[i]
            if (c in 'A'..'Z') {
                total++
                upper++
            } else if (c in 'a'..'z') {
                total++
            }
        }
        return total >= 20 && upper * 4 >= total
    }

    private fun hasPromoBlockEmoji(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val cp = Character.codePointAt(s, i)
            if (cp in 0x1F300..0x1FAFF || cp in 0x2600..0x27BF) return true
            i += Character.charCount(cp)
        }
        return false
    }

    private fun loadModel(): Model? {
        val stream = SpamTextScorer::class.java.getResourceAsStream(MODEL_RESOURCE) ?: return null
        return stream.use { input ->
            BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { reader ->
                val header = reader.readLine()?.split('\t') ?: return null
                if (header.size < 2) return null
                val bias = header[0].toIntOrNull() ?: return null
                val threshold = header[1].toIntOrNull() ?: return null
                val map = HashMap<String, Int>(2048)
                var line = reader.readLine()
                while (line != null) {
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val w = line.substring(tab + 1).toIntOrNull()
                        if (w != null) map[line.substring(0, tab)] = w
                    }
                    line = reader.readLine()
                }
                Model(bias, threshold, map)
            }
        }
    }
}

package com.afsh.messages.helpers

import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlin.math.sqrt

/**
 * On-device spam model: logistic regression over the words of a message, in `spam_model.tsv`.
 *
 * [RuleBasedFilter] asks it only when the explicit rules leave a message undecided and the user is
 * on [SpamPatterns.DEFAULT], so a one-time code or a bank receipt never reaches it. It reads the
 * body alone, never the sender.
 *
 * [features] is the one definition of what the model sees: `tools/train_spam_model.py` fits the
 * weights from what [features] exports (`SpamModelFeatureExport`), so training and the app can't
 * drift apart. The model file is `bias<TAB>threshold` and then `feature<TAB>weight` lines, all in
 * millilogits; a message is spam when `bias + Σweights / √(distinct features)` reaches the
 * threshold.
 */
internal object SpamTextScorer {

    private const val MODEL_RESOURCE = "/spam_model.tsv"
    private const val MAX_HIGHLIGHTS = 6
    private const val INITIAL_WEIGHT_CAPACITY = 28_000

    /** Body length is bucketed in steps of this many characters, up to [MAX_LENGTH_BUCKET]. */
    private const val LENGTH_STEP = 40
    private const val MAX_LENGTH_BUCKET = 8
    private const val MAX_LINES = 6
    private const val MAX_LINKS = 3

    /** Digit runs are bucketed by length: short amounts, codes and phone or card numbers differ. */
    private const val CODE_DIGITS = 5
    private const val LONG_DIGITS = 9

    /** Symbols from here up (arrows, dingbats, emoji) count as emoji. */
    private const val FIRST_EMOJI = 0x2190
    private const val SIGNAL_SYMBOLS = "!?%#*@\$£€"

    private val URL_RX = Regex(
        "(?:https?://|www\\.)\\S+|(?<![\\p{L}\\p{N}_.@])(?:[a-z0-9-]+\\.)+" +
            "(?:ir|com|net|org|me|ly|app|io|co|info|xyz|link|click|site|online|" +
            "shop|store|tv|cc|to|ai|dev|vip|club|pro)" +
            "\\b(?:/\\S*)?",
    )
    private val TOKEN_RX = Regex("(\\p{N}+(?:[.,/:]\\p{N}+)*)|(\\p{L}[\\p{L}\\p{M}]*)|([^\\p{L}\\p{N}\\p{M}\\s_])")

    /** A model input and, for a word, pair or link, where in [SpamText.folded] it came from. */
    data class Feature(val key: String, val range: IntRange?)

    private class Model(val biasMilli: Int, val thresholdMilli: Int, val weights: Map<String, Int>)

    private val model: Model? by lazy { loadModel() }

    /**
     * The spans (in the original body) that pushed [text] over the threshold, strongest first, or
     * null when the model says it isn't spam or the model is missing.
     */
    fun matchIfSpam(text: SpamText): List<FilterMatch>? {
        val m = model ?: return null
        val features = features(text)
        if (features.isEmpty()) return null
        var sum = 0L
        val contributors = ArrayList<Pair<Int, Feature>>()
        for (feature in features) {
            val weight = m.weights[feature.key] ?: continue
            sum += weight
            if (weight > 0 && feature.range != null) contributors += weight to feature
        }
        val score = m.biasMilli + sum / sqrt(features.size.toDouble())
        if (score < m.thresholdMilli) return null
        return contributors
            .sortedByDescending { it.first }
            .take(MAX_HIGHLIGHTS)
            .map { (_, feature) ->
                val group = if (feature.key.startsWith("h:")) SpamPatternGroup.LINKS else SpamPatternGroup.MARKETING
                FilterMatch(group, text.originalRange(checkNotNull(feature.range)))
            }
    }

    /**
     * Distinct features of [text], first occurrence kept: each token (`w:`), each pair of
     * neighbouring tokens (`b:`), each link's site (`h:`), and the message's length, line count,
     * link count and script (of the words, outside links). A link is the token `<url>`, a number
     * `<n>`, `<n5>` or `<n9>` by its digit count, and an emoji `<emo>` plus itself.
     */
    fun features(text: SpamText): List<Feature> {
        val lower = lowercaseKeepingLength(text.folded)
        val tokens = ArrayList<Pair<String, IntRange>>()
        val out = LinkedHashMap<String, Feature>()
        fun add(key: String, range: IntRange?) {
            if (key !in out) out[key] = Feature(key, range)
        }

        val urls = URL_RX.findAll(lower).toList()
        val withoutUrls = StringBuilder(lower)
        for (url in urls) {
            tokens += "<url>" to url.range
            for (i in url.range) withoutUrls.setCharAt(i, ' ')
        }
        for (match in TOKEN_RX.findAll(withoutUrls)) {
            val (number, word, symbol) = match.destructured
            when {
                number.isNotEmpty() -> tokens += numberToken(number) to match.range
                word.isNotEmpty() -> tokens += word to match.range
                symbol.codePointAt(0) >= FIRST_EMOJI -> {
                    tokens += "<emo>" to match.range
                    tokens += symbol to match.range
                }
                symbol in SIGNAL_SYMBOLS -> tokens += symbol to match.range
            }
        }
        tokens.sortBy { it.second.first }

        for ((token, range) in tokens) add("w:$token", range)
        for (i in 0 until tokens.size - 1) {
            val (a, first) = tokens[i]
            val (b, second) = tokens[i + 1]
            add("b:$a $b", minOf(first.first, second.first)..maxOf(first.last, second.last))
        }
        for (url in urls) add("h:${site(url.value)}", url.range)
        add("len:${minOf(lower.length / LENGTH_STEP, MAX_LENGTH_BUCKET)}", null)
        add("lines:${minOf(lower.count { it == '\n' }, MAX_LINES)}", null)
        add("nurl:${minOf(urls.size, MAX_LINKS)}", null)
        add("script:${script(withoutUrls)}", null)
        return out.values.toList()
    }

    private fun numberToken(number: String): String {
        val digits = number.count { it.isDigit() }
        return when {
            digits < CODE_DIGITS -> "<n>"
            digits < LONG_DIGITS -> "<n5>"
            else -> "<n9>"
        }
    }

    /** The last two labels of a link's host: `l.mrbl.it/x` → `mrbl.it`. */
    private fun site(url: String): String {
        var start = when {
            url.startsWith("https://") -> "https://".length
            url.startsWith("http://") -> "http://".length
            else -> 0
        }
        if (url.startsWith("www.", start)) start += "www.".length
        var end = url.length
        for (i in start until url.length) {
            val c = url[i]
            if (c == '/' || c == '?' || c == '#') {
                end = i
                break
            }
        }
        val lastDot = url.lastIndexOf('.', end - 1)
        if (lastDot < start) return url.substring(start, end)
        val prevDot = url.lastIndexOf('.', lastDot - 1)
        return if (prevDot >= start) url.substring(prevDot + 1, end) else url.substring(start, end)
    }

    /** Which alphabet the words are in; links are left out, or every Persian ad with a link is mixed. */
    private fun script(text: CharSequence): String {
        var latin = 0
        var persian = 0
        for (c in text) {
            if (c in 'a'..'z') latin++ else if (c in '؀'..'ۿ') persian++
        }
        return when {
            persian > latin * 2 -> "fa"
            latin > persian * 2 -> "en"
            else -> "mix"
        }
    }

    /** [String.lowercase] can change the length ("İ"); ranges must keep indexing [SpamText.folded]. */
    private fun lowercaseKeepingLength(s: String): String =
        String(CharArray(s.length) { s[it].lowercaseChar() })

    private fun loadModel(): Model? {
        val stream = SpamTextScorer::class.java.getResourceAsStream(MODEL_RESOURCE) ?: return null
        return BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
            val header = reader.readLine()?.split('\t') ?: return null
            val bias = header.getOrNull(0)?.toIntOrNull() ?: return null
            val threshold = header.getOrNull(1)?.toIntOrNull() ?: return null
            val weights = HashMap<String, Int>(INITIAL_WEIGHT_CAPACITY)
            reader.forEachLine { line ->
                val tab = line.lastIndexOf('\t')
                val weight = if (tab > 0) line.substring(tab + 1).toIntOrNull() else null
                if (weight != null) weights[line.substring(0, tab)] = weight
            }
            Model(bias, threshold, weights)
        }
    }
}

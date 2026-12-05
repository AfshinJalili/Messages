package com.afsh.messages.helpers

import com.afsh.messages.helpers.SpamCorpora.Fixture
import com.afsh.messages.helpers.SpamCorpora.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Host-JVM accuracy of [RuleBasedFilter] (rules, then the on-device model) over PSSC and Mahdiyar
 * (Persian) + UCI (English), plus a hard-fail project-authored OTP/bank must-not-flag set.
 *
 * The model is trained on these corpora, so these are training-set scores: they catch a broken
 * model or rule, not how well it generalizes. `tools/train_spam_model.py` reports the
 * cross-validated scores.
 *
 * Mapping: BLOCK = spam prediction; ALLOW and NO_VERDICT = ham (stays in inbox).
 *
 * The filter reads only the body, so the corpora's missing senders can't hint the label (an
 * earlier gate gave spam a named sender and ham a number). Thresholds are in the companion
 * object. Precision is gated tightly; recall is a floor so the filter cannot silently go inert.
 * UCI English recall is reported but not gated.
 *
 * PSSC masks links as `&link`, emojis as `&emoji` and digits as `&number`. A link is written back
 * ([SpamCorpora.MASKED_LINK]) on spam and ham alike, so the link companion is measured. Emojis and
 * digits can't be: the promo-emoji signal and the one-time-code exemption are covered by the unit
 * tests and the synthetic rows of must-not-flag.json instead.
 */
class SpamFilterAccuracyTest {

    data class Counts(
        val tp: Int,
        val fp: Int,
        val tn: Int,
        val fn: Int,
    ) {
        val precision: Double get() = if (tp + fp == 0) 1.0 else tp.toDouble() / (tp + fp)
        val recall: Double get() = if (tp + fn == 0) 1.0 else tp.toDouble() / (tp + fn)
        val fpr: Double get() = if (fp + tn == 0) 0.0 else fp.toDouble() / (fp + tn)
        val f1: Double get() {
            val p = precision
            val r = recall
            return if (p + r == 0.0) 0.0 else 2 * p * r / (p + r)
        }
    }

    @Test
    fun mustNotFlagOtpAndBank() {
        val failures = mustNotFlag.mapNotNull { sample ->
            val result = RuleBasedFilter.explain(SpamPatterns.DEFAULT, sample.body)
            if (result.verdict == FilterVerdict.BLOCK) {
                "${sample.sender}: verdict=${result.verdict} rule=${result.rule} body=${sample.body.take(80)}"
            } else {
                null
            }
        }
        assertTrue(
            "must-not-flag set must not be BLOCK:\n${failures.joinToString("\n")}",
            failures.isEmpty(),
        )
    }

    /**
     * The synthetic code rows carry promo words, emojis and links, so the rules would block them:
     * only the one-time-code exemption keeps them out of Spam, which is what [mustNotFlagOtpAndBank]
     * checks. PSSC can't, since it masks digits.
     */
    @Test
    fun mustNotFlagLeansOnTheCodeExemption() {
        val withoutCodeWords = SpamPatterns.DEFAULT.with(SpamPatternGroup.CODE_WORDS, emptyList())
        val needExemption = mustNotFlag.count { RuleBasedFilter.explain(withoutCodeWords, it.body).verdict == FilterVerdict.BLOCK }
        assertTrue(
            "only $needExemption must-not-flag rows need the code exemption, expected $SYNTHETIC_CODE_ROWS",
            needExemption >= SYNTHETIC_CODE_ROWS,
        )
    }

    @Test
    fun psscAccuracyMeetsFloor() =
        assertMeetsFloors("PSSC", psscSamples, PSSC_PRECISION_FLOOR, PSSC_RECALL_FLOOR, PSSC_FPR_CEILING)

    @Test
    fun mahdiyarAccuracyMeetsFloor() =
        assertMeetsFloors("Mahdiyar", mahdiyarSamples, MAHDIYAR_PRECISION_FLOOR, MAHDIYAR_RECALL_FLOOR, MAHDIYAR_FPR_CEILING)

    private fun assertMeetsFloors(corpus: String, samples: List<Sample>, precision: Double, recall: Double, fpr: Double) {
        val counts = score(samples)
        report(corpus, samples, counts)
        assertTrue(
            "$corpus precision ${pct(counts.precision)} < floor ${pct(precision)}",
            counts.precision + 1e-9 >= precision,
        )
        assertTrue(
            "$corpus recall ${pct(counts.recall)} < floor ${pct(recall)}",
            counts.recall + 1e-9 >= recall,
        )
        assertTrue(
            "$corpus FPR ${pct(counts.fpr)} > ceiling ${pct(fpr)}",
            counts.fpr <= fpr + 1e-9,
        )
    }

    /**
     * The model is trained on the owner's inbox too, so it may only hold strings that a public
     * corpus also has: a word, word pair or site seen only in private messages must never ship.
     * `tools/train_spam_model.py` filters them out; this catches a model trained another way.
     */
    @Test
    fun modelHoldsOnlyPublicStrings() {
        val public = (psscSamples + mahdiyarSamples + uciSamples)
            .flatMapTo(HashSet()) { sample -> SpamTextScorer.features(foldSpamText(sample.body)).map { it.key } }
        val stream = checkNotNull(SpamTextScorer::class.java.getResourceAsStream("/spam_model.tsv")) { "missing spam_model.tsv" }
        val private = stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.drop(1)
                .map { it.substringBeforeLast('\t') }
                .filter { key -> PRIVATE_PREFIXES.any { key.startsWith(it) } && key !in public }
                .toList()
        }
        assertTrue("model strings not in any public corpus: ${private.take(20)}", private.isEmpty())
    }

    @Test
    fun uciAccuracyReported() {
        val counts = score(uciSamples)
        report("UCI", uciSamples, counts)
        // English is a supplement; gate only that the suite ran and precision is not catastrophic.
        assertTrue("UCI suite empty", uciSamples.isNotEmpty())
        assertTrue(
            "UCI precision ${pct(counts.precision)} < soft floor ${pct(UCI_PRECISION_SOFT_FLOOR)}",
            counts.precision + 1e-9 >= UCI_PRECISION_SOFT_FLOOR,
        )
    }

    private fun report(corpus: String, samples: List<Sample>, counts: Counts) {
        println(
            "$corpus: n=${samples.size} P=${pct(counts.precision)} R=${pct(counts.recall)} " +
                "F1=${pct(counts.f1)} FPR=${pct(counts.fpr)} " +
                "tp=${counts.tp} fp=${counts.fp} tn=${counts.tn} fn=${counts.fn}",
        )
        if (counts.fp > 0 || counts.fn > 0) {
            println(sampleErrors(samples, limit = 8))
        }
    }

    @Test
    fun corpusChecksumsMatchPublished() {
        assertEquals(SpamCorpusDownloader.MAHDIYAR_SHA256, SpamCorpusDownloader.sha256(SpamCorpusDownloader.mahdiyarJson().path))
        val pssc = SpamCorpusDownloader.psscSqlite()
        assertEquals(SpamCorpusDownloader.PSSC_MD5, SpamCorpusDownloader.md5(pssc.path))
        val uci = SpamCorpusDownloader.uciCollection()
        assertEquals(
            SpamCorpusDownloader.UCI_COLLECTION_SHA256,
            SpamCorpusDownloader.sha256(uci.path),
        )
    }

    private fun score(samples: List<Sample>): Counts {
        var tp = 0
        var fp = 0
        var tn = 0
        var fn = 0
        samples.forEach { sample ->
            val blocked = RuleBasedFilter.explain(SpamPatterns.DEFAULT, sample.body).verdict == FilterVerdict.BLOCK
            when {
                sample.spam && blocked -> tp++
                sample.spam && !blocked -> fn++
                !sample.spam && blocked -> fp++
                else -> tn++
            }
        }
        return Counts(tp, fp, tn, fn)
    }

    private fun sampleErrors(samples: List<Sample>, limit: Int): String {
        val lines = mutableListOf<String>()
        for (sample in samples) {
            if (lines.size >= limit) break
            val blocked = RuleBasedFilter.explain(SpamPatterns.DEFAULT, sample.body).verdict == FilterVerdict.BLOCK
            if (blocked != sample.spam) {
                val kind = if (sample.spam) "FN" else "FP"
                lines += "$kind [${sample.source}] ${sample.body.take(100).replace('\n', ' ')}"
            }
        }
        return lines.joinToString("\n")
    }

    private fun pct(v: Double) = "%.1f%%".format(v * 100.0)

    companion object {
        /**
         * Measured 2026-12-05 on the body alone, rules then the on-device model, with masked links
         * and numbers written back ([SpamCorpora]). Training-set scores (see the class comment):
         * PSSC v0.3 n=4324: P=97.5% R=93.4% F1=95.4% FPR=2.3% (tp=1990 fp=51 tn=2142 fn=141).
         * Mahdiyar n=7612: P=98.3% R=92.4% F1=95.2% FPR=3.1% (tp=4638 fp=80 tn=2510 fn=384).
         * UCI v.1 n=5574: P=99.9% R=90.0% F1=94.6% FPR=0.0% (tp=672 fp=1 tn=4826 fn=75; English
         * recall is not a gate).
         * Floors = measured − 2pp (precision/recall); FPR ceiling = measured + 2pp.
         * UCI soft precision floor = 78%, kept from the rules-only filter.
         */
        const val PSSC_PRECISION_FLOOR = 0.955
        const val PSSC_RECALL_FLOOR = 0.914
        const val PSSC_FPR_CEILING = 0.043
        const val MAHDIYAR_PRECISION_FLOOR = 0.963
        const val MAHDIYAR_RECALL_FLOOR = 0.904
        const val MAHDIYAR_FPR_CEILING = 0.051
        const val UCI_PRECISION_SOFT_FLOOR = 0.78

        /** Model features that are text from a message; the rest describe its shape. */
        val PRIVATE_PREFIXES = listOf("w:", "b:", "h:")

        /** must-not-flag.json rows with a one-time code the rules would otherwise block. */
        const val SYNTHETIC_CODE_ROWS = 5

        lateinit var mustNotFlag: List<Fixture>
        lateinit var psscSamples: List<Sample>
        lateinit var mahdiyarSamples: List<Sample>
        lateinit var uciSamples: List<Sample>

        @JvmStatic
        @BeforeClass
        fun loadCorpora() {
            mustNotFlag = SpamCorpora.mustNotFlag()
            psscSamples = SpamCorpora.pssc()
            mahdiyarSamples = SpamCorpora.mahdiyar()
            uciSamples = SpamCorpora.uci()
        }
    }
}

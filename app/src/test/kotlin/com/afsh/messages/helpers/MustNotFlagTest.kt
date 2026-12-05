package com.afsh.messages.helpers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

/**
 * Project-authored OTP, bank and receipt bodies (`spam-corpora/must-not-flag.json`) that
 * [RuleBasedFilter] must never BLOCK. Vendored, so this runs offline; the downloaded corpora are
 * measured by [SpamFilterAccuracyTest].
 */
class MustNotFlagTest {

    /** A must-not-flag row. [sender] only names the row in a failure; the filter reads the body. */
    data class Fixture(val sender: String, val body: String)

    private val mustNotFlag: List<Fixture> = loadMustNotFlag()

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

    private companion object {
        /** must-not-flag.json rows with a one-time code the rules would otherwise block. */
        const val SYNTHETIC_CODE_ROWS = 5
        const val MUST_NOT_FLAG_MIN_ROWS = 20

        fun loadMustNotFlag(): List<Fixture> {
            val loader = checkNotNull(MustNotFlagTest::class.java.classLoader)
            val stream = loader.getResourceAsStream("spam-corpora/must-not-flag.json")
                ?: error("missing spam-corpora/must-not-flag.json")
            val text = stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
            // Not org.json: unit tests get Android's stub, whose JSONArray is always empty.
            return Json.parseToJsonElement(text).jsonArray.map { row ->
                val obj = row.jsonObject
                Fixture(sender = obj.getValue("sender").jsonPrimitive.content, body = obj.getValue("body").jsonPrimitive.content)
            }.also { check(it.size >= MUST_NOT_FLAG_MIN_ROWS) { "must-not-flag too small: ${it.size}" } }
        }
    }
}

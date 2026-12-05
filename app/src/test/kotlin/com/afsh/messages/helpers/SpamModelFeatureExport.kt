package com.afsh.messages.helpers

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * Writes the training input for `tools/train_spam_model.py`: one JSON line per labeled message
 * with its [SpamTextScorer.features], the explicit rules' verdict, and a group key that keeps
 * near-copies on one side of a cross-validation split.
 *
 * Skipped unless `SPAM_MODEL_FEATURES` names the output file. `PERSONAL_SMS_EVAL` adds the local
 * personal set (sender groups); the file only ever lands on this machine.
 */
class SpamModelFeatureExport {

    @Test
    fun exportFeatures() {
        val outRaw = System.getenv(ENV_OUT)
        assumeTrue("Set $ENV_OUT to export spam-model features", !outRaw.isNullOrBlank())
        val out = Path.of(outRaw)
        out.parent?.let { Files.createDirectories(it) }

        val public = SpamCorpora.pssc() + SpamCorpora.mahdiyar() + SpamCorpora.uci()
        val personal = System.getenv(ENV_PERSONAL)?.takeIf { it.isNotBlank() }
            ?.let { SpamCorpora.personal(Path.of(it)) }
            .orEmpty()

        Files.newBufferedWriter(out, StandardCharsets.UTF_8).use { writer ->
            fun write(source: String, body: String, spam: Boolean, group: String, category: String?) {
                if (body.isBlank()) return
                val text = foldSpamText(body)
                val line = buildJsonObject {
                    put("src", source)
                    put("group", group)
                    put("spam", spam)
                    put("rule", RuleBasedFilter.explainRules(SpamPatterns.DEFAULT, text).verdict.name)
                    if (category != null) put("category", category)
                    put("features", JsonArray(SpamTextScorer.features(text).map { JsonPrimitive(it.key) }))
                }
                writer.write(line.toString())
                writer.newLine()
            }
            public.forEach { write(it.source, it.body, it.spam, "t:${template(it.body)}", null) }
            personal.forEach { write("personal", it.body, it.spam, "p:${it.sender}", it.category) }
        }
        println("SPAM MODEL FEATURES public=${public.size} personal=${personal.size} -> $out")
    }

    /** The letters of a message without its numbers and links: copies of one template share it. */
    private fun template(body: String): String =
        foldSpamText(body).folded.lowercase()
            .replace(LINK_RX, " ")
            .filter { it.isLetter() }
            .take(TEMPLATE_CHARS)

    private companion object {
        const val ENV_OUT = "SPAM_MODEL_FEATURES"
        const val ENV_PERSONAL = "PERSONAL_SMS_EVAL"
        const val TEMPLATE_CHARS = 80
        val LINK_RX = Regex("(?:https?://|www\\.)\\S+")
    }
}

package com.afsh.messages.helpers

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager

/**
 * The labeled SMS corpora the spam tests read, loaded one way for every test. Public corpora come
 * from [SpamCorpusDownloader]; the personal set is a local file and never part of the repository.
 */
object SpamCorpora {

    /** A labeled public message. [source] names the corpus. */
    data class Sample(val body: String, val spam: Boolean, val source: String)

    /** A must-not-flag row. [sender] only names the row in a failure; the filter reads the body. */
    data class Fixture(val sender: String, val body: String)

    /** A row of the personal set written by `tools/sms_spam_eval.py`. */
    data class LabeledPair(
        val pairId: String,
        val sender: String,
        val body: String,
        val count: Int,
        val spam: Boolean,
        val category: String,
        val mustNotBlock: Boolean,
    )

    /** What PSSC's `&link` mask is read as. */
    const val PSSC_LINK = "https://example.ir/x"

    private const val MUST_NOT_FLAG_MIN_ROWS = 20
    private const val PSSC_MIN_ROWS = 4000
    private const val UCI_MIN_ROWS = 5000

    fun mustNotFlag(): List<Fixture> {
        val loader = checkNotNull(SpamCorpora::class.java.classLoader)
        val stream = loader.getResourceAsStream("spam-corpora/must-not-flag.json")
            ?: error("missing spam-corpora/must-not-flag.json")
        val text = stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        // Not org.json: unit tests get Android's stub, whose JSONArray is always empty.
        return Json.parseToJsonElement(text).jsonArray.map { row ->
            val obj = row.jsonObject
            Fixture(sender = obj.getValue("sender").jsonPrimitive.content, body = obj.getValue("body").jsonPrimitive.content)
        }.also { check(it.size >= MUST_NOT_FLAG_MIN_ROWS) { "must-not-flag too small: ${it.size}" } }
    }

    fun pssc(): List<Sample> {
        Class.forName("org.sqlite.JDBC")
        val file = SpamCorpusDownloader.psscSqlite()
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT text, label FROM SMS").use { rs ->
                    val out = mutableListOf<Sample>()
                    while (rs.next()) {
                        val label = rs.getString("label")?.trim()?.lowercase()
                        val body = rs.getString("text") ?: continue
                        val spam = when (label) {
                            "spam" -> true
                            "ham" -> false
                            else -> continue
                        }
                        out += Sample(body = body.replace("&link", PSSC_LINK), spam = spam, source = "pssc")
                    }
                    check(out.size >= PSSC_MIN_ROWS) { "PSSC too small: ${out.size}" }
                    return out
                }
            }
        }
    }

    fun uci(): List<Sample> {
        val file = SpamCorpusDownloader.uciCollection()
        return Files.readAllLines(file.path, StandardCharsets.UTF_8).mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val tab = line.indexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val label = line.substring(0, tab).trim().lowercase()
            val body = line.substring(tab + 1)
            val spam = when (label) {
                "spam" -> true
                "ham" -> false
                else -> return@mapNotNull null
            }
            Sample(body = body, spam = spam, source = "uci")
        }.also { check(it.size >= UCI_MIN_ROWS) { "UCI too small: ${it.size}" } }
    }

    fun personal(path: Path): List<LabeledPair> =
        Files.readAllLines(path, StandardCharsets.UTF_8)
            .filter { it.isNotBlank() }
            .map { line ->
                val obj = Json.parseToJsonElement(line).jsonObject
                LabeledPair(
                    pairId = obj.getValue("pair_id").jsonPrimitive.content,
                    sender = obj.getValue("sender").jsonPrimitive.content,
                    body = obj.getValue("body").jsonPrimitive.content,
                    count = obj["count"]?.jsonPrimitive?.intOrNull ?: 1,
                    spam = obj.getValue("label").jsonPrimitive.content.equals("spam", ignoreCase = true),
                    category = obj["category"]?.jsonPrimitive?.content ?: "unknown",
                    mustNotBlock = obj["must_not_block"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }
}

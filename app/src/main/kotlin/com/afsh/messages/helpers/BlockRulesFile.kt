package com.afsh.messages.helpers

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

/**
 * The filter rules one device moves to another (51): app-level always-spam numbers, never-spam
 * allowlist, and phrases.
 */
data class BlockRules(
    val numbers: Set<String>,
    val phrases: Set<String>,
    val allowed: Set<String> = emptySet(),
)

/**
 * Reads and writes filter rules as
 * `{"version":1,"numbers":[…],"phrases":[…],"allowed":[…]}`. Older files without `allowed` still
 * import (empty allowlist). Files from the old keyword export (keywords joined by
 * [BLOCKED_KEYWORDS_EXPORT_DELIMITER]) still import as phrases; that export was never JSON.
 */
object BlockRulesFile {
    private const val VERSION = 1
    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val MAX_BYTES = 1_048_576
    private const val READ_BUFFER_BYTES = 8_192

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
    }

    fun write(rules: BlockRules, output: OutputStream) {
        val payload = BlockRulesJson(
            version = VERSION,
            numbers = rules.numbers.sorted(),
            phrases = rules.phrases.sorted(),
            allowed = rules.allowed.sorted(),
        )
        output.bufferedWriter().use { it.write(json.encodeToString(BlockRulesJson.serializer(), payload)) }
    }

    /**
     * Entries come back trimmed, without blanks, and with each phrase once ignoring case.
     *
     * @throws SerializationException when the text is JSON but not a rules object, such as a
     * message backup or a cut-off file, so nothing from it is imported.
     * @throws IllegalArgumentException when the file exceeds [MAX_BYTES] or looks binary/XML.
     */
    fun read(input: InputStream): BlockRules {
        val bytes = input.use(::readBounded)
        require(bytes.none { it == 0.toByte() }) { "Binary file is not a block rules file" }
        val text = bytes.toString(Charsets.UTF_8).removePrefix(BYTE_ORDER_MARK).trim()
        require(!text.startsWith('<')) { "XML file is not a block rules file" }
        if (!text.startsWith('{') && !text.startsWith('[')) {
            return BlockRules(emptySet(), phrases(text.split(BLOCKED_KEYWORDS_EXPORT_DELIMITER)))
        }
        val parsed = json.decodeFromString(BlockRulesJson.serializer(), text)
        return BlockRules(entries(parsed.numbers), phrases(parsed.phrases), entries(parsed.allowed))
    }

    private fun readBounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var total = 0
        var count = input.read(buffer)
        while (count >= 0) {
            total += count
            require(total <= MAX_BYTES) { "Block rules file exceeds $MAX_BYTES bytes" }
            out.write(buffer, 0, count)
            count = input.read(buffer)
        }
        return out.toByteArray()
    }

    private fun entries(values: List<String>): Set<String> = values.map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    private fun phrases(values: List<String>): Set<String> =
        entries(values).distinctBy { it.lowercase(Locale.ROOT) }.toSet()

    @Serializable
    private data class BlockRulesJson(
        val version: Int = VERSION,
        val numbers: List<String> = emptyList(),
        val phrases: List<String> = emptyList(),
        val allowed: List<String> = emptyList(),
    )
}

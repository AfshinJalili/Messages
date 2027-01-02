package com.afsh.messages.databases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every exported Room schema below the latest has a device check that migrates it to the latest:
 * MigrationChecks.migrationFrom<version>, seeded at that version. Exporting a new schema without adding the
 * check for the version before it fails here. Unit tests run in the app module's directory.
 */
class MigrationCoverageTest {
    private val schemas = File("schemas/com.afsh.messages.databases.MessagesDatabase")
    private val checks = File("src/androidTest/kotlin/com/afsh/messages/MigrationChecks.kt")

    private fun exportedVersions(): List<Int> =
        checkNotNull(schemas.listFiles()) { "No schemas at ${schemas.absolutePath}" }
            .filter { it.extension == "json" }
            .mapNotNull { it.nameWithoutExtension.toIntOrNull() }
            .sorted()

    @Test
    fun `every exported schema but the latest has a migration check`() {
        val versions = exportedVersions()
        assertTrue("Expected several exported schemas, found $versions", versions.size > 1)
        val source = checks.readText()
        val tested = Regex("""fun migrationFrom(\d+)\(\) = migratedToLatest\(\s*name = "[^"]+",\s*version = (\d+),""")
            .findAll(source)
            .map { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
            .toList()
        tested.forEach { (named, seeded) -> assertEquals("migrationFrom$named must start at version $named", named, seeded) }
        assertEquals(
            "Each exported version below the latest needs MigrationChecks.migrationFrom<version>",
            versions.dropLast(1),
            tested.map { it.first }.sorted(),
        )
    }

    @Test
    fun `MIGRATION_2_3 creates the conversations index name required by exported schemas`() {
        val dbSource = File("src/main/kotlin/com/afsh/messages/databases/MessagesDatabase.kt").readText()
        assertTrue(
            "MIGRATION_2_3 must not create legacy index_conversations_id",
            "index_conversations_id" !in dbSource,
        )
        assertTrue(
            "MIGRATION_2_3 must create index_conversations_thread_id matching schema 10..16",
            "index_conversations_thread_id" in dbSource,
        )
    }
}

package com.afsh.messages.ui.components

import com.afsh.messages.helpers.AppPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AfshIllustrationTest {
    @Test
    fun `every drawing ships for both palettes, light and dark`() {
        val missing = AfshIllustration.entries.flatMap { illustration ->
            AppPalette.entries.flatMap { palette ->
                listOf(false, true).map { dark -> illustration.assetPath(palette, dark) }
            }
        }.filterNot { File("src/main/assets", it).isFile }
        assertTrue("Missing $missing", missing.isEmpty())
    }

    @Test
    fun `the character keeps one size on every page wide enough for the widest drawing`() {
        assertEquals(illustrationDpPerPixel(360f), illustrationDpPerPixel(840f), 0f)
    }

    @Test
    fun `the widest drawing fits a narrow page, and the others shrink with it`() {
        assertEquals(280f, illustrationDpPerPixel(280f) * WIDEST_PIXELS, 0.01f)
    }
}

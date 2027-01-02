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
        assertEquals(240f, illustrationDpPerPixel(240f) * WIDEST_PIXELS, 0.01f)
    }

    @Test
    fun `the tallest standing drawing fits a short screen, and every pose shrinks with it`() {
        assertEquals(320f, illustrationDpPerPixel(411f, maxHeightDp = 320f) * TALLEST_PIXELS, 0.01f)
    }

    @Test
    fun `every drawing defines a positive character scale for both palettes`() {
        for (illustration in AfshIllustration.entries) {
            for (palette in AppPalette.entries) {
                assertTrue(illustration.characterScale(palette) > 0f)
            }
        }
    }
}

package com.afsh.messages

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afsh.messages.helpers.AppPalette
import com.afsh.messages.ui.components.AfshIllustration
import com.afsh.messages.ui.components.TALLEST_PIXELS
import com.afsh.messages.ui.components.WIDEST_PIXELS
import org.junit.Test
import org.junit.runner.RunWith

/** The bundled drawings: one per palette and theme, all fitting the slot that keeps the character one size. */
@RunWith(AndroidJUnit4::class)
class IllustrationChecks {
    private val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets

    @Test
    fun everyDrawingFitsTheSharedSlotAtTheCommonCharacterSize() {
        for (illustration in AfshIllustration.entries) for (palette in AppPalette.entries) for (dark in listOf(false, true)) {
            val path = illustration.assetPath(palette, dark)
            val drawing = assets.open(path).use(BitmapFactory::decodeStream)
            val (width, height) = drawing.drawnSize()
            val scale = illustration.characterScale(palette)
            check(width / scale <= WIDEST_PIXELS) { "$path is $width px wide" }
            check(height / scale <= TALLEST_PIXELS) { "$path is $height px tall" }
            // The page keeps this much room for it before it loads.
            check(height in illustration.drawnHeight - HEIGHT_SLACK..illustration.drawnHeight) {
                "$path is $height px tall, not ${illustration.drawnHeight}"
            }
        }
    }

    /** Without the transparent margin, which the app trims too. */
    private fun Bitmap.drawnSize(): Pair<Int, Int> {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        val drawn = pixels.indices.filter { Color.alpha(pixels[it]) > 8 }
        val columns = drawn.map { it % width }
        return columns.max() - columns.min() + 1 to drawn.last() / width - drawn.first() / width + 1
    }

    private companion object {
        /** Light and dark drawings of one scene differ by a few pixels of glow. */
        const val HEIGHT_SLACK = 8
    }
}

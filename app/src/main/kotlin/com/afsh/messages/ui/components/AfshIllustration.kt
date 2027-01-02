package com.afsh.messages.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.afsh.messages.helpers.AppPalette
import com.afsh.messages.ui.Afsh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ASSET_DIR = "illustrations"
private const val ALPHA_TRIM_THRESHOLD = 8

/** Every drawing is shown at this size, so the character is equally tall on every screen. */
private const val DP_PER_PIXEL = 0.9f

/**
 * Tall portrait poses never take more than this share of the viewport height, scaling all poses alike on short
 * screens.
 */
private const val MAX_SLOT_HEIGHT_FRACTION = 0.53f

/** The widest and the tallest drawing without its margin, in pixels at the common character size. */
internal const val WIDEST_PIXELS = 366f
internal const val TALLEST_PIXELS = 536f

private val FallbackIconSize = 44.dp
private val FallbackMedallionSize = 96.dp

/**
 * Single owner of editorial character illustrations (lineless soft matte-gouache style; see `docs/illustrations.md`).
 * Each entry resolves to one file per [AppPalette] and light or dark theme ([assetPath]), falling back to the light
 * one and finally to a clean Material Symbol [fallbackIcon] when the raster asset is absent.
 *
 * [blueScale] and [coralScale] record how large the character is drawn in each palette's file, next to the standing
 * pose of [OnboardingWelcome]: seated and lying poses fill the same square with a bigger figure, and the two
 * independent character sets can frame a scene differently. Showing each at `1 / characterScale(palette)` gives her
 * one body size everywhere. It is measured on her face, which every pose shares; see the guide for how.
 * [drawnHeight] is the height of the drawing in the file's pixels, without its margin, so its place is kept while
 * the file loads.
 */
enum class AfshIllustration(
    val assetName: String,
    private val blueScale: Float,
    private val coralScale: Float,
    internal val drawnHeight: Int,
    val fallbackIcon: AfshIcon,
) {
    OnboardingWelcome("onboarding_welcome", 1f, 1f, 536, AfshIcon.Conversations),
    OnboardingPrivacy("onboarding_privacy", 1.18f, 1.18f, 401, AfshIcon.Lock),
    OnboardingSpam("onboarding_spam", 1.08f, 1.15f, 394, AfshIcon.SpamShield),
    OnboardingCalendar("onboarding_calendar", 0.98f, 1.16f, 400, AfshIcon.Calendar),
    OnboardingPermissions("onboarding_permissions_alt", 1.02f, 1.02f, 536, AfshIcon.Notifications),
    EmptyInbox("empty_inbox", 1.18f, 1.18f, 348, AfshIcon.Chat),
    EmptySearch("empty_search_alt", 1f, 1f, 536, AfshIcon.Search),
    EmptyArchive("empty_archive", 1.02f, 1.12f, 536, AfshIcon.Archive),
    EmptyStarred("empty_starred", 1f, 1.02f, 536, AfshIcon.Star),
    EmptyUnread("empty_unread", 1.06f, 1.08f, 401, AfshIcon.CheckAll),
    ;

    internal fun characterScale(palette: AppPalette): Float = when (palette) {
        AppPalette.BLUE -> blueScale
        AppPalette.CORAL -> coralScale
    }

    /** Each palette ships its own character set: blue in `illustrations/`, coral in `illustrations/coral/`. */
    internal fun assetPath(palette: AppPalette, dark: Boolean): String {
        val folder = when (palette) {
            AppPalette.BLUE -> ASSET_DIR
            AppPalette.CORAL -> "$ASSET_DIR/coral"
        }
        return "$folder/$assetName${if (dark) "_dark" else ""}.webp"
    }
}

private data class IllustrationCacheKey(val illustration: AfshIllustration, val palette: AppPalette, val dark: Boolean)

private val illustrationCache =
    object : LruCache<IllustrationCacheKey, ImageBitmap>(AfshIllustration.entries.size * 2) {}

/**
 * How many dp one pixel of a drawing takes on a page [widthDp] wide and within [maxHeightDp] tall. A page too
 * narrow for the widest drawing or too short for the tallest standing drawing shrinks all of them alike, so the
 * character still never changes size from one screen to the next.
 */
internal fun illustrationDpPerPixel(widthDp: Float, maxHeightDp: Float = Float.POSITIVE_INFINITY): Float =
    minOf(DP_PER_PIXEL, widthDp / WIDEST_PIXELS, maxHeightDp / TALLEST_PIXELS)

private fun trimTransparentPadding(bitmap: Bitmap): Bitmap {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return bitmap
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    for (index in pixels.indices) {
        if (Color.alpha(pixels[index]) <= ALPHA_TRIM_THRESHOLD) continue
        val x = index % width
        val y = index / width
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }
    if (maxX < minX || maxY < minY) return bitmap
    val trimmed = Bitmap.createBitmap(bitmap, minX, minY, maxX - minX + 1, maxY - minY + 1)
    if (trimmed !== bitmap) bitmap.recycle()
    return trimmed
}

private fun openAssetBitmap(context: Context, path: String): ImageBitmap? = runCatching {
    context.assets.open(path).use { stream ->
        BitmapFactory.decodeStream(stream)?.let(::trimTransparentPadding)?.asImageBitmap()
    }
}.getOrNull()

private fun decodeIllustration(context: Context, key: IllustrationCacheKey): ImageBitmap? {
    illustrationCache.get(key)?.let { return it }
    val decoded = openAssetBitmap(context, key.illustration.assetPath(key.palette, key.dark))
        ?: openAssetBitmap(context, key.illustration.assetPath(key.palette, dark = false))
        ?: return null
    illustrationCache.put(key, decoded)
    return decoded
}

/**
 * Gives a drawing its size and place: full width, standing on the bottom edge. The slot is as tall as [illustration],
 * or as the tallest one of all with [sharedHeight], and does not change when the picture loads.
 */
private fun Modifier.illustrationSlot(
    illustration: AfshIllustration,
    palette: AppPalette,
    drawing: IntSize?,
    sharedHeight: Boolean,
    maxHeightDp: Float,
) = layout { measurable, constraints ->
    val boundedMaxHeight = if (constraints.hasBoundedHeight) {
        minOf(maxHeightDp, constraints.maxHeight.toDp().value)
    } else {
        maxHeightDp
    }
    val dpPerPixel = illustrationDpPerPixel(constraints.maxWidth.toDp().value, boundedMaxHeight)
    val scale = illustration.characterScale(palette)
    fun length(pixels: Int) = (pixels * dpPerPixel / scale).dp.roundToPx()
    val height = if (sharedHeight) (TALLEST_PIXELS * dpPerPixel).dp.roundToPx() else length(illustration.drawnHeight)
    val size = drawing?.let { IntSize(length(it.width), length(it.height)) } ?: IntSize(constraints.maxWidth, height)
    val placeable = measurable.measure(Constraints.fixed(size.width, size.height))
    layout(constraints.maxWidth, height) {
        placeable.place((constraints.maxWidth - size.width) / 2, height - size.height)
    }
}

/**
 * Renders [illustration] from app assets when present (the active theme's palette and light or dark variant, decoded
 * off the main thread and cached in memory), or a clean Material 3 circular icon medallion otherwise. It sizes itself,
 * so the character is the same height on every screen: callers never pass a size. Pages the person swipes between
 * pass [sharedHeight], which keeps the ground and the text under it in one place whatever the pose.
 */
@Composable
fun AfshIllustrationImage(
    illustration: AfshIllustration,
    modifier: Modifier = Modifier,
    sharedHeight: Boolean = false,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val dark = Afsh.dark
    val palette = Afsh.palette
    val key = remember(illustration, palette, dark) { IllustrationCacheKey(illustration, palette, dark) }
    var bitmap by remember(context, key) { mutableStateOf(illustrationCache.get(key)) }
    LaunchedEffect(context, key) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { decodeIllustration(context, key) }
        }
    }
    val loaded = bitmap
    val maxHeightDp = LocalConfiguration.current.screenHeightDp * MAX_SLOT_HEIGHT_FRACTION
    val drawingSize = loaded?.let { IntSize(it.width, it.height) }
    val slot = modifier.illustrationSlot(illustration, palette, drawingSize, sharedHeight, maxHeightDp)
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = ContentScale.FillBounds,
            modifier = slot,
        )
    } else {
        val colors = MaterialTheme.colorScheme
        Box(slot, contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(FallbackMedallionSize),
                shape = CircleShape,
                color = colors.surfaceContainerHigh,
                contentColor = colors.primary,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        illustration.fallbackIcon.painter(),
                        contentDescription = contentDescription,
                        tint = colors.primary,
                        modifier = Modifier.size(FallbackIconSize),
                    )
                }
            }
        }
    }
}

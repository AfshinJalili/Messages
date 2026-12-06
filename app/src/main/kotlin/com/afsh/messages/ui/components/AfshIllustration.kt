package com.afsh.messages.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.afsh.messages.ui.Afsh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ASSET_DIR = "illustrations"
private const val AlphaTrimThreshold = 8
private val FallbackIconSize = 44.dp
private val FallbackMedallionSize = 96.dp

/**
 * Single owner of editorial character illustrations (lineless soft matte-gouache style; see `docs/illustrations.md`).
 * Each entry resolves `app/src/main/assets/illustrations/<assetName>_dark.webp` in dark mode when bundled, falling
 * back to `<assetName>.webp` and finally to a clean Material Symbol [fallbackIcon] when the raster asset is absent.
 */
enum class AfshIllustration(val assetName: String, val fallbackIcon: AfshIcon) {
    OnboardingWelcome("onboarding_welcome", AfshIcon.Conversations),
    OnboardingPrivacy("onboarding_privacy", AfshIcon.Lock),
    OnboardingSpam("onboarding_spam", AfshIcon.SpamShield),
    OnboardingCalendar("onboarding_calendar", AfshIcon.Calendar),
    OnboardingPermissions("onboarding_permissions_alt", AfshIcon.Notifications),
    EmptyInbox("empty_inbox", AfshIcon.Chat),
    EmptySearch("empty_search_alt", AfshIcon.Search),
    EmptyArchive("empty_archive", AfshIcon.Archive),
    EmptyStarred("empty_starred", AfshIcon.Star),
    EmptyUnread("empty_unread", AfshIcon.CheckAll),
}

private data class IllustrationCacheKey(val illustration: AfshIllustration, val dark: Boolean)

private val illustrationCache =
    object : LruCache<IllustrationCacheKey, ImageBitmap>(AfshIllustration.entries.size * 2) {}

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
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if ((pixels[row + x] ushr 24) > AlphaTrimThreshold) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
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
    val name = key.illustration.assetName
    val decoded = (if (key.dark) openAssetBitmap(context, "$ASSET_DIR/${name}_dark.webp") else null)
        ?: openAssetBitmap(context, "$ASSET_DIR/$name.webp")
        ?: return null
    illustrationCache.put(key, decoded)
    return decoded
}

/**
 * Renders [illustration] from app assets when present (preferring the `_dark.webp` variant in dark theme, decoded off
 * the main thread and cached in memory), or a clean Material 3 circular icon medallion otherwise.
 */
@Composable
fun AfshIllustrationImage(
    illustration: AfshIllustration,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val dark = Afsh.dark
    val key = remember(illustration, dark) { IllustrationCacheKey(illustration, dark) }
    var bitmap by remember(context, key) { mutableStateOf(illustrationCache.get(key)) }
    LaunchedEffect(context, key) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { decodeIllustration(context, key) }
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        val colors = MaterialTheme.colorScheme
        Box(modifier, contentAlignment = Alignment.Center) {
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

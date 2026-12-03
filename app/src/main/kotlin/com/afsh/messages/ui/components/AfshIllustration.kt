package com.afsh.messages.ui.components

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ASSET_DIR = "illustrations"
private val FallbackIconSize = 44.dp
private val FallbackMedallionSize = 96.dp

/**
 * Single owner of editorial character illustrations (lineless soft matte-gouache style; see `docs/illustrations.md`).
 * Each entry maps to a transparent WebP in `app/src/main/assets/illustrations/<assetName>.webp` and provides a
 * Material Symbol [fallbackIcon] when the raster asset is not bundled (such as in previews or lightweight test builds).
 */
enum class AfshIllustration(val assetName: String, val fallbackIcon: AfshIcon) {
    OnboardingWelcome("onboarding_welcome", AfshIcon.Conversations),
    OnboardingSpam("onboarding_spam", AfshIcon.SpamShield),
    OnboardingCalendar("onboarding_calendar", AfshIcon.Calendar),
    OnboardingPrivacy("onboarding_privacy", AfshIcon.Lock),
    EmptySearch("empty_search", AfshIcon.Search),
    EmptyArchive("empty_archive", AfshIcon.Archive),
    EmptyUnread("empty_unread", AfshIcon.CheckAll),
}

private val illustrationCache = object : LruCache<AfshIllustration, ImageBitmap>(AfshIllustration.entries.size) {}

private fun decodeIllustration(context: Context, illustration: AfshIllustration): ImageBitmap? {
    illustrationCache.get(illustration)?.let { return it }
    val decoded = runCatching {
        context.assets.open("$ASSET_DIR/${illustration.assetName}.webp").use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    }.getOrNull() ?: return null
    illustrationCache.put(illustration, decoded)
    return decoded
}

/**
 * Renders [illustration] from app assets when present (decoded off the main thread and cached in memory),
 * or a clean Material 3 circular icon medallion otherwise. Decorative illustrations pass `contentDescription = null`.
 */
@Composable
fun AfshIllustrationImage(
    illustration: AfshIllustration,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    var bitmap by remember(context, illustration) { mutableStateOf(illustrationCache.get(illustration)) }
    LaunchedEffect(context, illustration) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { decodeIllustration(context, illustration) }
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

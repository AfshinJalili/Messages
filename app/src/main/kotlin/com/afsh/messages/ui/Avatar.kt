package com.afsh.messages.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ContentText
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DecodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Avatar(title: String, photoUri: String, isGroup: Boolean, size: Dp = 50.dp) {
    val extras = Afsh.colors
    // Empty URI is the common inbox case (synthetic seed, unknown numbers): skip produceState /
    // Glide entirely so scrolling 2k threads does not start a coroutine per row.
    val photo = if (photoUri.isEmpty()) {
        null
    } else {
        val sizePx = with(LocalDensity.current) { size.roundToPx() }
        rememberBitmap(photoUri, sizePx, sizePx, circle = true)
    }
    if (photo != null) {
        Image(
            photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
        return
    }
    val initials = remember(title) { initials(title) }
    val avatarColor = remember(title, extras) {
        extras.avatars[Math.floorMod(title.hashCode(), extras.avatars.size)]
    }
    Surface(
        Modifier.size(size),
        shape = CircleShape,
        color = avatarColor,
        contentColor = extras.onAvatar,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (initials != null && !isGroup) {
                ContentText(initials, style = MaterialTheme.typography.labelLarge.copy(fontSize = (size.value * 0.34f).sp))
            } else {
                val icon = if (isGroup) AfshIcon.People else AfshIcon.Person
                Icon(icon.painter(), contentDescription = null)
            }
        }
    }
}

internal fun initials(title: String): String? = title.split(' ')
    .filter { it.firstOrNull()?.isLetter() == true }
    .take(2)
    .joinToString("") { it.first().uppercase() }
    .ifEmpty { null }

private const val MAX_BITMAP_DIM = 2048
private const val LARGE_BITMAP_PIXELS = 512L * 512L
private const val BITMAP_CACHE_BYTES = 8 * 1024 * 1024
private const val BYTES_PER_PIXEL_RGB565 = 2
private const val BYTES_PER_PIXEL_ARGB8888 = 4

/** Tri-state result for image loading so full-screen viewers can distinguish loading from failure. */
sealed interface BitmapLoadState {
    data object Loading : BitmapLoadState
    data object Failed : BitmapLoadState
    data class Ready(val bitmap: ImageBitmap) : BitmapLoadState
}

/**
 * Decoded bitmaps survive row disposal so the inbox scroll does not decode the same URI again.
 * ~8 MB of bitmaps; keys are uri + capped size + crop.
 */
private val bitmapCache = object : LruCache<String, ImageBitmap>(BITMAP_CACHE_BYTES) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.byteSize()
}

private fun capBitmapBounds(widthPx: Int, heightPx: Int): Pair<Int, Int> {
    val maxSide = maxOf(widthPx, heightPx)
    if (maxSide <= MAX_BITMAP_DIM) return widthPx to heightPx
    val scale = MAX_BITMAP_DIM.toFloat() / maxSide.toFloat()
    return (widthPx * scale).toInt().coerceAtLeast(1) to (heightPx * scale).toInt().coerceAtLeast(1)
}

/** Null until loaded, and when [uri] is empty or fails to decode. Fits inside [widthPx] × [heightPx]. */
@Composable
fun rememberBitmap(uri: String, widthPx: Int, heightPx: Int, circle: Boolean = false): ImageBitmap? =
    (rememberBitmapState(uri, widthPx, heightPx, circle) as? BitmapLoadState.Ready)?.bitmap

/** Loads [uri] bounded to [MAX_BITMAP_DIM], using RGB_565 for large opaque images and catching OOM. */
@Composable
fun rememberBitmapState(uri: String, widthPx: Int, heightPx: Int, circle: Boolean = false): BitmapLoadState {
    val context = LocalContext.current
    val (reqW, reqH) = capBitmapBounds(widthPx, heightPx)
    val valid = uri.isNotEmpty() && reqW > 0 && reqH > 0
    val cacheKey = "$uri|$reqW|$reqH|$circle"
    val cached = if (valid) bitmapCache.get(cacheKey) else null
    val initial: BitmapLoadState = when {
        !valid -> BitmapLoadState.Failed
        cached != null -> BitmapLoadState.Ready(cached)
        else -> BitmapLoadState.Loading
    }
    val state by produceState(initial, uri, reqW, reqH, circle) {
        if (!valid) {
            value = BitmapLoadState.Failed
            return@produceState
        }
        bitmapCache.get(cacheKey)?.let {
            value = BitmapLoadState.Ready(it)
            return@produceState
        }
        value = BitmapLoadState.Loading
        val decoded = decodeScaledBitmap(context.applicationContext, uri, reqW, reqH, circle)
        if (decoded != null) {
            if (decoded.byteSize() <= BITMAP_CACHE_BYTES) bitmapCache.put(cacheKey, decoded)
            value = BitmapLoadState.Ready(decoded)
        } else {
            value = BitmapLoadState.Failed
        }
    }
    return state
}

private fun ImageBitmap.byteSize(): Int {
    val bytesPerPixel = if (config == ImageBitmapConfig.Rgb565) BYTES_PER_PIXEL_RGB565 else BYTES_PER_PIXEL_ARGB8888
    return width * height * bytesPerPixel
}

private suspend fun decodeScaledBitmap(
    appContext: android.content.Context,
    uri: String,
    reqW: Int,
    reqH: Int,
    circle: Boolean,
): ImageBitmap? {
    val largeOpaqueCandidate = !circle && reqW.toLong() * reqH.toLong() > LARGE_BITMAP_PIXELS
    val glide = Glide.with(appContext)
    val base = glide.asBitmap().load(uri)
    val formatted = if (largeOpaqueCandidate) base.format(DecodeFormat.PREFER_RGB_565) else base
    val target = (if (circle) formatted.circleCrop() else formatted.fitCenter()).submit(reqW, reqH)
    // Glide recycles the bitmap it hands out once the target is cleared, so keep a private copy.
    return try {
        withContext(Dispatchers.IO) { copyDecodedBitmap(target, largeOpaqueCandidate) }
    } finally {
        glide.clear(target)
    }
}

private fun copyDecodedBitmap(
    target: com.bumptech.glide.request.FutureTarget<Bitmap>,
    largeOpaqueCandidate: Boolean,
): ImageBitmap? = try {
    val bmp = target.get()
    val config = if (largeOpaqueCandidate && !bmp.hasAlpha()) {
        Bitmap.Config.RGB_565
    } else {
        bmp.config ?: Bitmap.Config.ARGB_8888
    }
    bmp.copy(config, false)?.asImageBitmap()
} catch (_: OutOfMemoryError) {
    bitmapCache.evictAll()
    null
} catch (_: Exception) {
    null
}

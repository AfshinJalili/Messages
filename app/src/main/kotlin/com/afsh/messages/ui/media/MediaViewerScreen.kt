package com.afsh.messages.ui.media

import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.extensions.isVideoMimeType
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.BitmapLoadState
import com.afsh.messages.ui.components.AfshDropdownMenu
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshMenuItem
import com.afsh.messages.ui.components.ContentDirection
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.message.MessageFacts
import com.afsh.messages.ui.rememberBitmapState

private val ActionIconSize = 21.dp
private val PlayIconSize = 56.dp
private const val ZOOM_IN = 2.5f
private const val MAX_ZOOM = 5f

/** One photo or video in the conversation, with who sent it, when, and the message around it. */
@Immutable
data class MediaItem(
    val uri: String,
    val mimetype: String,
    val filename: String,
    val sender: String,
    val time: String,
    val caption: String,
    val facts: MessageFacts,
) {
    fun toBundle() = Bundle().apply {
        putString(URI, uri)
        putString(MIMETYPE, mimetype)
        putString(FILENAME, filename)
        putString(SENDER, sender)
        putString(TIME, time)
        putString(CAPTION, caption)
        putBundle(FACTS, facts.toBundle())
    }

    companion object {
        private const val URI = "uri"
        private const val MIMETYPE = "mimetype"
        private const val FILENAME = "filename"
        private const val SENDER = "sender"
        private const val TIME = "time"
        private const val CAPTION = "caption"
        private const val FACTS = "facts"

        fun from(bundle: Bundle) = MediaItem(
            uri = bundle.getString(URI).orEmpty(),
            mimetype = bundle.getString(MIMETYPE).orEmpty(),
            filename = bundle.getString(FILENAME).orEmpty(),
            sender = bundle.getString(SENDER).orEmpty(),
            time = bundle.getString(TIME).orEmpty(),
            caption = bundle.getString(CAPTION).orEmpty(),
            facts = MessageFacts.from(bundle.getBundle(FACTS) ?: Bundle()),
        )
    }
}

sealed interface MediaEvent {
    data object Close : MediaEvent
    data class Save(val item: MediaItem) : MediaEvent
    data class Share(val item: MediaItem) : MediaEvent
    data class Details(val item: MediaItem) : MediaEvent
    data class OpenElsewhere(val item: MediaItem) : MediaEvent
}

/**
 * 45 · Media / full screen, always dark (R1-04): close, "1 of 2" and more on top; the media,
 * swiped between the conversation's photos and videos; who sent it and when; Save, Share, Details.
 * Double-tap zooms a photo; while zoomed it pans instead of paging.
 */
@Composable
fun MediaViewerScreen(items: List<MediaItem>, initial: Int, onEvent: (MediaEvent) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val pager = rememberPagerState(initialPage = initial.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var zoomed by remember { mutableStateOf(false) }
    LaunchedEffect(pager.currentPage) { zoomed = false }
    val current = items.getOrNull(pager.currentPage) ?: return
    Column(
        modifier
            .fillMaxSize()
            .background(colors.surface)
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))),
    ) {
        TopControls(pager.currentPage, items.size, current, onEvent)
        HorizontalPager(
            state = pager,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colors.surface),
            userScrollEnabled = !zoomed,
            key = { "$it:${items[it].uri}" },
        ) { page ->
            MediaPage(
                item = items[page],
                isCurrent = page == pager.currentPage,
                onZoomChange = { if (page == pager.currentPage) zoomed = it },
                onPlay = { onEvent(MediaEvent.OpenElsewhere(items[page])) },
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Afsh.spacing.xl, vertical = Afsh.spacing.lg), verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
            ContentText(current.sender, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(current.time, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (current.caption.isNotEmpty()) {
                ContentText(
                    current.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    direction = ContentDirection.Text,
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .background(colors.surfaceContainer)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = Afsh.spacing.xl, vertical = Afsh.spacing.sm),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            MediaAction(AfshIcon.Download, stringResource(R.string.save)) { onEvent(MediaEvent.Save(current)) }
            MediaAction(AfshIcon.Share, stringResource(com.afsh.commons.R.string.share)) { onEvent(MediaEvent.Share(current)) }
            MediaAction(AfshIcon.Info, stringResource(R.string.media_details)) { onEvent(MediaEvent.Details(current)) }
        }
    }
}

@Composable
private fun TopControls(page: Int, count: Int, current: MediaItem, onEvent: (MediaEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Afsh.spacing.sm, vertical = Afsh.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val close = stringResource(com.afsh.commons.R.string.close)
        IconButton(onClick = { onEvent(MediaEvent.Close) }, modifier = Modifier.semantics { contentDescription = close }) {
            Icon(AfshIcon.Close.painter(), contentDescription = null, tint = colors.onSurface)
        }
        Text(
            stringResource(R.string.media_position, page + 1, count),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Box {
            val more = stringResource(com.afsh.commons.R.string.more_options)
            IconButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = more }) {
                Icon(AfshIcon.More.painter(), contentDescription = null, tint = colors.onSurface)
            }
            AfshDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                AfshMenuItem(
                    label = stringResource(R.string.open_in_another_app),
                    icon = AfshIcon.OpenExternal,
                    onClick = {
                        menu = false
                        onEvent(MediaEvent.OpenElsewhere(current))
                    },
                )
            }
        }
    }
}

/** A photo fitted to the page, or a video's frame with a play button that opens a player. */
@Composable
private fun MediaPage(item: MediaItem, isCurrent: Boolean, onZoomChange: (Boolean) -> Unit, onPlay: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val viewportWidth = with(density) { maxWidth.toPx() }
        val viewportHeight = with(density) { maxHeight.toPx() }
        val bitmapState = rememberBitmapState(item.uri, viewportWidth.toInt(), viewportHeight.toInt())
        val video = item.mimetype.isVideoMimeType()
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val currentScale by rememberUpdatedState(scale)
        val currentOffset by rememberUpdatedState(offset)
        val currentOnZoomChange by rememberUpdatedState(onZoomChange)

        fun clampOffset(candidate: Offset, targetScale: Float): Offset {
            if (targetScale <= 1f) return Offset.Zero
            val maxX = (viewportWidth * (targetScale - 1f) / 2f).coerceAtLeast(0f)
            val maxY = (viewportHeight * (targetScale - 1f) / 2f).coerceAtLeast(0f)
            return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
        }

        fun setScale(value: Float) {
            scale = value
            if (value <= 1f) offset = Offset.Zero else offset = clampOffset(offset, value)
            currentOnZoomChange(value > 1f)
        }

        LaunchedEffect(isCurrent) {
            if (!isCurrent && scale != 1f) setScale(1f)
        }

        val zoom = if (video) {
            Modifier
        } else {
            Modifier.photoZoomGestures(
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                getScale = { currentScale },
                getOffset = { currentOffset },
                onTransform = { nextScale, nextOffset ->
                    offset = nextOffset
                    setScale(nextScale)
                },
                onDoubleTap = { setScale(if (currentScale > 1f) 1f else ZOOM_IN) },
                clampOffset = ::clampOffset,
            )
        }
        MediaContent(bitmapState, item, video, zoom, scale, offset)
        if (video) {
            val play = stringResource(R.string.play_video)
            Icon(
                AfshIcon.Play.painter(),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier
                    .size(PlayIconSize)
                    .clickable(role = Role.Button, onClickLabel = play, onClick = onPlay),
            )
        }
    }
}

private fun Modifier.photoZoomGestures(
    viewportWidth: Float,
    viewportHeight: Float,
    getScale: () -> Float,
    getOffset: () -> Offset,
    onTransform: (Float, Offset) -> Unit,
    onDoubleTap: () -> Unit,
    clampOffset: (Offset, Float) -> Offset,
): Modifier = this
    .pointerInput(Unit) {
        detectTapGestures(onDoubleTap = { onDoubleTap() })
    }
    .pointerInput(viewportWidth, viewportHeight) {
        // Pinch zooms from 1x with two fingers; single-finger swipe still pages when not zoomed.
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                val pressed = event.changes.count { it.pressed }
                val activeScale = getScale()
                if (pressed >= 2 || activeScale > 1f) {
                    val zoomChange = event.calculateZoom()
                    val panChange = event.calculatePan()
                    if (zoomChange != 1f || (activeScale > 1f && panChange != Offset.Zero)) {
                        val nextScale = (activeScale * zoomChange).coerceIn(1f, MAX_ZOOM)
                        val nextOffset = clampOffset(getOffset() + panChange, nextScale)
                        onTransform(nextScale, nextOffset)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }

@Composable
private fun MediaContent(
    bitmapState: BitmapLoadState,
    item: MediaItem,
    video: Boolean,
    zoom: Modifier,
    scale: Float,
    offset: Offset,
) {
    when (bitmapState) {
        BitmapLoadState.Loading -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        BitmapLoadState.Failed -> Icon(
            if (video) AfshIcon.Video.painter() else AfshIcon.Image.painter(),
            contentDescription = item.filename.ifEmpty { null },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(PlayIconSize),
        )
        is BitmapLoadState.Ready -> Image(
            bitmapState.bitmap,
            contentDescription = item.filename.ifEmpty { null },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .then(zoom)
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
        )
    }
}

@Composable
private fun MediaAction(icon: AfshIcon, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .widthIn(min = 90.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = Afsh.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        Icon(icon.painter(), contentDescription = null, tint = Afsh.colors.accent, modifier = Modifier.size(ActionIconSize))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

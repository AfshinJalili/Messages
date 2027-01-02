package com.afsh.messages.ui.inbox

import androidx.compose.animation.core.animate
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.afsh.messages.R
import com.afsh.messages.helpers.InboxFolder
import com.afsh.messages.helpers.moved
import com.afsh.messages.ui.components.AfshDropdownMenu
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshMenuItem
import com.afsh.messages.ui.components.ContentText
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val LIFTED_SCALE = 1.06f
private val MaxFolderChipWidth = 180.dp
/** How near the row's end a dragged chip scrolls it, as a share of the row, and how much of the overlap each frame. */
private const val SCROLL_EDGE = 0.15f
private const val SCROLL_PACE = 0.12f

/**
 * The person's folders after the built-in filters, in the row [scroll] moves. Hold one and drag to move it among the
 * others; hold and let go for its menu. TalkBack gets the same moves as actions.
 */
@Composable
internal fun FolderChips(
    folders: List<InboxFolder>,
    shown: Long?,
    scroll: ScrollState,
    onFolder: (FolderEvent) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drag = remember { FolderDrag(scope) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(folders)
    val event by rememberUpdatedState(onFolder)
    if (drag.id != null) ScrollAtTheEnds(drag, scroll)
    // The dragged order stays until the saved one arrives, so the row never falls back in between.
    LaunchedEffect(folders) { drag.saved() }
    drag.order.ifEmpty { folders }.forEach { folder ->
        key(folder.id) {
            Box(
                Modifier
                    .zIndex(if (drag.id == folder.id) 1f else 0f)
                    .onGloballyPositioned { drag.placed(folder.id, it.boundsInParent()) }
                    .graphicsLayer {
                        translationX = drag.shift(folder.id)
                        if (drag.id == folder.id) {
                            scaleX = LIFTED_SCALE
                            scaleY = LIFTED_SCALE
                        }
                    },
            ) {
                FolderChip(
                    folder,
                    selected = folder.id == shown,
                    onShow = { onFolder(FolderEvent.Show(folder.id)) },
                    actions = folderActions(folder, folders, onFolder),
                    // Inside the chip's own click, so letting go after holding is not a tap.
                    hold = Modifier.pointerInput(folder.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                drag.start(folder.id, current)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                // The finger's distance, not the lifted chip's own, larger scale.
                                val crossed = drag.by(amount.x * LIFTED_SCALE, viewConfiguration.touchSlop)
                                if (crossed) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            },
                            onDragEnd = {
                                val nextIds = drag.order.map { it.id }
                                val changed = nextIds != current.map { it.id }
                                if (drag.moved && changed) {
                                    event(FolderEvent.Reorder(nextIds))
                                } else if (!drag.moved) {
                                    menuFor = folder.id
                                }
                                drag.end()
                                if (!changed) drag.saved()
                            },
                            onDragCancel = { drag.cancel() },
                        )
                    },
                )
                FolderMenu(expanded = menuFor == folder.id, folder, onFolder, onDismiss = { menuFor = null })
            }
        }
    }
}

@Composable
private fun FolderMenu(expanded: Boolean, folder: InboxFolder, onFolder: (FolderEvent) -> Unit, onDismiss: () -> Unit) {
    fun act(event: FolderEvent) {
        onDismiss()
        onFolder(event)
    }
    AfshDropdownMenu(expanded, onDismissRequest = onDismiss) {
        AfshMenuItem(stringResource(R.string.rename_folder), AfshIcon.Edit, { act(FolderEvent.Rename(folder)) })
        AfshMenuItem(
            stringResource(R.string.delete_folder),
            AfshIcon.Delete,
            onClick = { act(FolderEvent.Delete(folder)) },
            destructive = true,
        )
    }
}

/** Brings more of the row in while the dragged chip is held near either end of it. */
@Composable
private fun ScrollAtTheEnds(drag: FolderDrag, scroll: ScrollState) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    LaunchedEffect(drag, scroll) {
        while (drag.id != null) {
            withFrameNanos {}
            val hidden = if (rtl) scroll.maxValue - scroll.value else scroll.value
            val over = drag.pastTheEnds(hidden.toFloat(), scroll.viewportSize.toFloat())
            val direction = if (rtl) -1 else 1
            if (over != 0f) drag.by(scroll.scrollBy(over * SCROLL_PACE * direction) * direction, slop = 0f)
        }
    }
}

@Composable
private fun FolderChip(
    folder: InboxFolder,
    selected: Boolean,
    onShow: () -> Unit,
    actions: List<CustomAccessibilityAction>,
    hold: Modifier,
) = FilterChip(
    selected,
    Modifier
        .selectable(selected = selected, role = Role.Tab, onClick = onShow)
        .then(hold)
        .semantics { customActions = actions },
) { color ->
    Icon(AfshIcon.Folder.painter(), contentDescription = null, tint = color, modifier = Modifier.size(FolderIconSize))
    ContentText(
        folder.name,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = MaxFolderChipWidth),
    )
}

@Composable
private fun folderActions(
    folder: InboxFolder,
    folders: List<InboxFolder>,
    onFolder: (FolderEvent) -> Unit,
): List<CustomAccessibilityAction> {
    val earlier = stringResource(R.string.move_folder_earlier)
    val later = stringResource(R.string.move_folder_later)
    val rename = stringResource(R.string.rename_folder)
    val delete = stringResource(R.string.delete_folder)
    fun action(label: String, event: () -> FolderEvent) = CustomAccessibilityAction(label) { onFolder(event()); true }
    fun move(steps: Int) = FolderEvent.Reorder(folders.moved(folder.id, steps).map { it.id })
    return buildList {
        if (folder != folders.first()) add(action(earlier) { move(-1) })
        if (folder != folders.last()) add(action(later) { move(1) })
        add(action(rename) { FolderEvent.Rename(folder) })
        add(action(delete) { FolderEvent.Delete(folder) })
    }
}

/**
 * The chip under the finger, and the order it has made so far, to be saved when it is let go. Positions are along the
 * row from its left, the same in both directions of writing.
 */
private class FolderDrag(private val scope: CoroutineScope) {
    /** Empty while the row stands as it is saved. */
    var order by mutableStateOf(emptyList<InboxFolder>())
        private set
    var id by mutableStateOf<Long?>(null)
        private set
    /** Where the finger holds the middle of the dragged chip. */
    var position by mutableFloatStateOf(0f)
        private set
    /** The finger went somewhere, so this is a move and not a hold. */
    var moved = false
        private set
    private var startedAt = 0f

    /** Each chip's own place in the row, whatever a finger or an animation does to it. */
    private val places = mutableStateMapOf<Long, Rect>()
    /** How far a chip still is from its new place. */
    private val slides = mutableStateMapOf<Long, Float>()
    private val slideJobs = mutableMapOf<Long, Job>()

    fun placed(folder: Long, bounds: Rect) {
        places[folder] = bounds
    }

    fun shift(folder: Long): Float =
        if (folder == id) position - (places[folder]?.center?.x ?: position) else slides[folder] ?: 0f

    fun start(folder: Long, folders: List<InboxFolder>) {
        startedAt = places[folder]?.center?.x ?: return
        order = folders
        position = startedAt
        moved = false
        id = folder
    }

    /** Moves the finger [distance] along; true when the chip crossed a neighbour and took its place. */
    fun by(distance: Float, slop: Float): Boolean {
        position += distance
        if (abs(position - startedAt) > slop) moved = true
        return cross(-1) || cross(1)
    }

    /** How far the finger is into either end of the [width] of the row on screen, [hidden] of it being before that. */
    fun pastTheEnds(hidden: Float, width: Float): Float {
        if (!moved) return 0f
        val inView = position - hidden
        val edge = width * SCROLL_EDGE
        return minOf(0f, inView - edge) + maxOf(0f, inView - (width - edge))
    }

    fun end() {
        val dropped = id ?: return
        val from = shift(dropped)
        id = null
        slide(dropped, from)
    }

    fun cancel() {
        id = null
        saved()
    }

    fun saved() {
        if (id == null) order = emptyList()
    }

    /** Swaps the dragged chip with the neighbour [steps] away once it is past that one's middle. */
    private fun cross(steps: Int): Boolean {
        val dragged = id ?: return false
        val own = places[dragged] ?: return false
        val neighbour = order.getOrNull(order.indexOfFirst { it.id == dragged } + steps)?.id ?: return false
        val other = places[neighbour] ?: return false
        val side = sign(other.center.x - own.center.x)
        if ((position - other.center.x) * side <= 0) return false
        val gap = if (side > 0) other.left - own.right else own.left - other.right
        order = order.moved(dragged, steps)
        // Where the row is about to put them, for another move before it does.
        places[dragged] = own.translate(side * (other.width + gap), 0f)
        places[neighbour] = other.translate(-side * (own.width + gap), 0f)
        slide(neighbour, side * (own.width + gap) + (slides[neighbour] ?: 0f))
        return true
    }

    private fun slide(folder: Long, from: Float) {
        slideJobs.remove(folder)?.cancel()
        slides[folder] = from
        slideJobs[folder] = scope.launch { animate(from, 0f) { value, _ -> slides[folder] = value } }
    }
}

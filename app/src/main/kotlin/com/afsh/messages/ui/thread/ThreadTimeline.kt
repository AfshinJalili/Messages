package com.afsh.messages.ui.thread

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.afsh.messages.R
import com.afsh.messages.helpers.THREAD_DATE_TIME
import com.afsh.messages.helpers.THREAD_UNREAD_SEPARATOR
import com.afsh.messages.helpers.findSearchRanges
import com.afsh.messages.helpers.generateStableId
import com.afsh.messages.models.Message
import com.afsh.messages.models.ThreadItem
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AfshSheet
import com.afsh.messages.ui.components.AfshSheetItem
import com.afsh.messages.ui.components.AfshSnackbarHost
import com.afsh.messages.ui.components.FloatingButton
import com.afsh.messages.ui.components.MixedLocaleText
import com.afsh.messages.ui.components.UnreadDivider
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.tabular
import kotlinx.coroutines.flow.distinctUntilChanged

// Same limits the View timeline used.
private const val JUMP_BUTTON_ITEM_LIMIT = 20
private const val LOAD_OLDER_THRESHOLD = 45
private const val CHEVRON_DOWN_DEGREES = 180f

private val SearchPillMinHeight = 40.dp
private val SearchPillElevation = 2.dp

/** Share of the viewport kept above the "New messages" divider when unread messages overflow the screen. */
internal const val UNREAD_TOP_FRACTION = 0.25f

const val THREAD_LIST_TAG = "thread_list"
const val THREAD_JUMP_TAG = "thread_jump_to_latest"
const val THREAD_SEARCH_PILLS_TAG = "thread_search_pills"

/**
 * The list is laid out newest-first from the bottom (reverseLayout), so it opens at the latest
 * message, keeps its place while older pages load above, and stays pinned to the bottom when the
 * keyboard resizes the window.
 */
@Composable
fun ThreadTimeline(
    state: ThreadUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ThreadEvent) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onDim: (Float) -> Unit = {},
) {
    val shown = remember(state.items) {
        state.items.filter { it !is ThreadItem.ThreadError && it !is ThreadItem.ThreadSending && it !is ThreadItem.ThreadSent }
    }
    val newestFirst = remember(shown) { shown.asReversed() }
    val event by rememberUpdatedState(onEvent)
    var tappedNumber by remember { mutableStateOf<String?>(null) }
    val stableOnEvent = remember {
        { e: ThreadEvent ->
            if (e is ThreadEvent.CopyText) android.util.Log.i("DEMO", "link tapped ${e.text} phone=${isPhoneNumber(e.text)}")
            if (e is ThreadEvent.CopyText && isPhoneNumber(e.text)) tappedNumber = e.text else event(e)
        }
    }
    val strings = rememberBubbleStrings()
    val hideForLanding = state.hideForLanding
    val searchActive = state.searching && !state.selecting
    val searchQuery = if (searchActive) state.search.query else ""
    val searchActiveKey = if (searchActive) state.search.activeKey else null
    val showSearchPills = searchActive && state.search.searched
    TimelineEffects(state, newestFirst, listState, stableOnEvent)
    val stickyDate = rememberStickyDateState(newestFirst, listState)
    // Off while selecting, searching (the pills sit where it reveals) or landing on a message.
    val nextUnreadEnabled = !state.selecting && !searchActive && !hideForLanding && !state.isRecycleBin &&
        state.initialScroll == null
    val nextUnreadPull = rememberNextUnreadPullState(
        nextUnread = state.nextUnread,
        enabled = nextUnreadEnabled,
        onOpenNext = { stableOnEvent(ThreadEvent.OpenNextUnread(it)) },
    )
    // The pull is a gesture; screen readers get the same move as an action.
    val openNextUnreadLabel = state.nextUnread?.let {
        stringResource(R.string.thread_open_next_unread, isolate(it.title))
    }
    var lifted by remember { mutableStateOf<LiftedBubble?>(null) }
    // The sheet's own message: the lift can land and clear before the sheet's dismissal settles, and the sheet
    // must stay composed until then or a dismissThen action (Delete, Forward) is cancelled with its scope.
    var sheetFor by remember { mutableStateOf<Message?>(null) }
    // Set when the sheet starts to slide away, well before onDismiss, so the bubble leaves with it (#308).
    var sheetLeaving by remember { mutableStateOf(false) }
    var sheetTop by remember { mutableFloatStateOf(Float.NaN) }
    val openSheet = remember {
        { message: Message, groupedBelow: Boolean, coordinates: LayoutCoordinates ->
            lifted = LiftedBubble(message, groupedBelow, Rect(coordinates.positionOnScreen(), coordinates.size.toSize()))
            sheetTop = Float.NaN
            sheetLeaving = false
            sheetFor = message
        }
    }
    val liftedId = lifted?.message?.getStableId()

    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .nestedScroll(nextUnreadPull.nestedScrollConnection)
                .semantics {
                    val next = state.nextUnread
                    if (nextUnreadEnabled && next != null && openNextUnreadLabel != null) {
                        customActions = listOf(
                            CustomAccessibilityAction(openNextUnreadLabel) {
                                stableOnEvent(ThreadEvent.OpenNextUnread(next))
                                true
                            },
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            LazyColumn(
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(vertical = Afsh.spacing.md),
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    // Clipped before the lift, so the lifted list slides under the top bar instead of over it.
                    .clipToBounds()
                    .graphicsLayer {
                        // Keep layout running while landing positions the list so it reveals directly at the target.
                        alpha = if (hideForLanding) 0f else 1f
                        translationY = -nextUnreadPull.listLiftPx
                    }
                    .testTag(THREAD_LIST_TAG),
            ) {
                items(newestFirst.size, key = { newestFirst[it].key() }, contentType = { newestFirst[it]::class }) { index ->
                    // Chronological neighbours: index + 1 is older, index - 1 newer.
                    val item = newestFirst[index]
                    val older = newestFirst.getOrNull(index + 1)
                    val newer = newestFirst.getOrNull(index - 1)
                    when (item) {
                        is Message -> {
                            val stableId = item.getStableId()
                            val searchHighlight = if (searchQuery.isEmpty()) {
                                BubbleSearchHighlight.None
                            } else {
                                BubbleSearchHighlight(query = searchQuery, focused = searchActiveKey == stableId)
                            }
                            MessageRow(
                                message = item,
                                older = older,
                                newer = newer,
                                selecting = state.selecting,
                                selected = stableId in state.selected,
                                starred = state.isStarred(item),
                                spamReason = state.spamReason(item),
                                simLabel = state.simLabels[item.subscriptionId],
                                sendSim = state.sendSim,
                                isGroup = state.isGroup,
                                isRecycleBin = state.isRecycleBin,
                                hidden = liftedId == stableId,
                                strings = strings,
                                onEvent = stableOnEvent,
                                onOpen = openSheet,
                                searchHighlight = searchHighlight,
                                extras = remember(item, state.extras, state.selected) { state.bubbleExtras(item) },
                            )
                        }
                        is ThreadItem.ThreadDateTime -> DayRow(item.date, Modifier.graphicsLayer { alpha = stickyDate.rowAlpha(index) })
                        is ThreadItem.ThreadUnreadSeparator -> UnreadDivider()
                        else -> Unit
                    }
                }
            }
            if (state.empty && shown.isEmpty()) EmptyConversation(state.firstName)
            if (!hideForLanding) {
                StickyDate(stickyDate, Modifier.align(Alignment.TopCenter))
                SearchResultPills(showSearchPills, state.search, stableOnEvent, Modifier.align(Alignment.BottomCenter))
                val nextUnread = state.nextUnread
                if (nextUnread != null && nextUnreadPull.visualPullPx > 0f) {
                    NextUnreadPullIndicator(
                        next = nextUnread,
                        progress = nextUnreadPull.progress,
                        armed = nextUnreadPull.armed,
                        visualPullPx = nextUnreadPull.visualPullPx,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                if (!showSearchPills) {
                    JumpToLatest(state, newestFirst, listState, stableOnEvent, Modifier.align(Alignment.BottomEnd))
                }
            }
            AfshSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            lifted?.let { lift ->
                val liftMsg = lift.message
                LiftOverlay(
                    lift = lift,
                    up = sheetFor != null && !sheetLeaving,
                    sheetTop = sheetTop,
                    selecting = state.selecting,
                    selected = liftMsg.getStableId() in state.selected,
                    starred = state.isStarred(liftMsg),
                    spamReason = state.spamReason(liftMsg),
                    simLabel = state.simLabels[liftMsg.subscriptionId],
                    sendSim = state.sendSim,
                    isRecycleBin = state.isRecycleBin,
                    strings = strings,
                    extras = remember(liftMsg, state.extras) { state.bubbleExtras(liftMsg) },
                    onDim = onDim,
                    onGone = { if (lifted === lift) lifted = null },
                )
            }
        }
    }
    androidx.compose.runtime.SideEffect { android.util.Log.i("DEMO", "timeline composed tapped=$tappedNumber sheetFor=${sheetFor?.id}") }
    tappedNumber?.let { number ->
        AfshSheet(title = ltr(number), onDismiss = { tappedNumber = null }) {
            NumberAction.entries.forEach { action ->
                AfshSheetItem(
                    label = stringResource(action.label),
                    icon = action.icon,
                    onClick = { dismissThen { stableOnEvent(ThreadEvent.Number(number, action)) } },
                )
            }
        }
    }
    sheetFor?.let { message ->
        MessageSheet(
            message, state,
            onRestingTop = { sheetTop = it },
            onLeavingChange = { sheetLeaving = it },
            onEvent = stableOnEvent,
            onDismiss = { sheetFor = null },
        )
    }
}

/**
 * Two floating pills above the composer while searching: a tabular match-counter pill (or "No matches"
 * on errorContainer) beside an up/down navigation pill for stepping older/newer through matches.
 */
@Composable
private fun SearchResultPills(
    visible: Boolean,
    search: ThreadSearchState,
    onEvent: (ThreadEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val hasMatches = search.total > 0
    val counterBg = if (hasMatches) Afsh.colors.secondaryButton.container else colors.errorContainer
    val counterFg = if (hasMatches) Afsh.colors.secondaryButton.content else colors.onErrorContainer
    val countText = if (hasMatches) {
        stringResource(R.string.thread_search_position, search.currentIndex + 1, search.total)
    } else {
        stringResource(R.string.search_no_matches)
    }
    val olderLabel = stringResource(R.string.thread_search_next)
    val newerLabel = stringResource(R.string.thread_search_previous)

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md)
                .testTag(THREAD_SEARCH_PILLS_TAG),
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = counterBg,
                contentColor = counterFg,
                shadowElevation = SearchPillElevation,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Box(
                    Modifier
                        .heightIn(min = SearchPillMinHeight)
                        .padding(horizontal = Afsh.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        countText,
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        maxLines = 1,
                    )
                }
            }
            if (hasMatches) {
                val canStep = search.total > 1
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh,
                    contentColor = colors.onSurface,
                    shadowElevation = SearchPillElevation,
                ) {
                    Row(
                        Modifier.padding(horizontal = Afsh.spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { onEvent(ThreadEvent.SearchOlder) },
                            enabled = canStep,
                            modifier = Modifier.semantics { contentDescription = olderLabel },
                        ) {
                            Icon(AfshIcon.ChevronUp.painter(), contentDescription = null)
                        }
                        IconButton(
                            onClick = { onEvent(ThreadEvent.SearchNewer) },
                            enabled = canStep,
                            modifier = Modifier.semantics { contentDescription = newerLabel },
                        ) {
                            Icon(
                                AfshIcon.ChevronUp.painter(),
                                contentDescription = null,
                                modifier = Modifier.graphicsLayer { rotationZ = CHEVRON_DOWN_DEGREES },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyConversation(firstName: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .semantics(mergeDescendants = true) {}
            .padding(Afsh.spacing.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        Icon(AfshIcon.Chat.painter(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(32.dp))
        Text(stringResource(R.string.thread_empty_title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        if (firstName.isNotEmpty()) {
            MixedLocaleText(stringResource(R.string.thread_empty_text, isolate(firstName)), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TimelineEffects(state: ThreadUiState, newestFirst: List<ThreadItem>, listState: LazyListState, onEvent: (ThreadEvent) -> Unit) {
    // Only a scroll (by the user or by us) moves the anchor; new data never does. So a refresh that
    // lands while the reader is up in the history leaves them there.
    var stickToBottom by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.viewport() }
            .distinctUntilChanged()
            .collect { (scrolling, atBottom, newestVisible) ->
                // Leaving the bottom unsticks at once, so a message arriving mid-fling does not yank
                // the reader back; only coming to rest at the bottom sticks again.
                if (!atBottom) stickToBottom = false else if (!scrolling) stickToBottom = true
                onEvent(ThreadEvent.Viewport(atBottom = atBottom, newestVisible = newestVisible, scrolling = scrolling))
            }
    }
    // Applied in this frame's measure pass, so a message that arrives while the reader is at the
    // bottom is shown at once instead of being kept just below the viewport by the key anchor.
    val newestKey = newestFirst.firstOrNull()?.key()
    val seenNewest = remember { longArrayOf(Long.MIN_VALUE) }
    SideEffect {
        if (newestKey != null && newestKey != seenNewest[0]) {
            seenNewest[0] = newestKey
            if (stickToBottom && !state.hideForLanding) {
                listState.requestScrollToItem(0)
            }
        }
    }
    // Read state is decided in the activity from the viewport; re-evaluate once new items are laid out.
    LaunchedEffect(state.items) {
        awaitFrame()
        val (scrolling, atBottom, newestVisible) = listState.viewport()
        onEvent(ThreadEvent.Viewport(atBottom = atBottom, newestVisible = newestVisible, scrolling = scrolling))
    }
    LaunchedEffect(listState, newestFirst.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { top -> if (newestFirst.isNotEmpty() && newestFirst.size - 1 - top <= LOAD_OLDER_THRESHOLD) onEvent(ThreadEvent.LoadOlder) }
    }
    // Which pinned message is above depends on where the reader is.
    LaunchedEffect(listState, newestFirst) {
        fun visible() = listState.layoutInfo.visibleItemsInfo
        snapshotFlow { (visible().firstOrNull()?.index ?: 0)..(visible().lastOrNull()?.index ?: -1) }
            .distinctUntilChanged()
            .collect { visible ->
                val dates = visible.mapNotNull { (newestFirst.getOrNull(it) as? Message)?.date }
                if (dates.isNotEmpty()) onEvent(ThreadEvent.VisibleDates(dates.min()..dates.max()))
            }
    }
    val initial = state.initialScroll
    LaunchedEffect(initial) {
        initial ?: return@LaunchedEffect
        // Settles even when a touch or a new message cancels the scroll, or read state stays blocked.
        try {
            awaitFrame()
            when (initial) {
                InitialScroll.FirstUnread -> {
                    val index = newestFirst.indexOfFirst { it is ThreadItem.ThreadUnreadSeparator }
                    if (index >= 0 && !listState.isFullyVisible(index)) {
                        listState.scrollItemToPosition(index, topFraction = UNREAD_TOP_FRACTION)
                    }
                }

                is InitialScroll.Message -> {
                    val index = newestFirst.indexOfFirst { it is Message && it.id == initial.messageId && it.isMMS == initial.isMms }
                    if (index >= 0) listState.scrollItemToPosition(index)
                }
            }
        } finally {
            onEvent(ThreadEvent.InitialScrollSettled)
        }
    }
    val request = state.scrollRequest
    LaunchedEffect(request) {
        when (request) {
            null -> Unit
            is ScrollRequest.Bottom -> if (request.smooth) listState.animateScrollToItem(0) else listState.scrollToItem(0)
            is ScrollRequest.ToMessage -> {
                // Also when a newer request cancels this one: the activity holds page loads and read
                // state until it hears back.
                try {
                    val index = newestFirst.indexOfFirst { it is Message && request.matches(it) }
                    if (index >= 0) {
                        val targetMessage = newestFirst[index] as? Message
                        val matchFraction = if (targetMessage != null && state.searching && state.search.query.isNotEmpty()) {
                            searchMatchFraction(targetMessage.body, state.search.query)
                        } else {
                            null
                        }
                        listState.animateScrollToItem(index)
                        listState.scrollItemToPosition(index, centre = true, matchFraction = matchFraction)
                    }
                } finally {
                    onEvent(ThreadEvent.JumpSettled(request.nonce))
                }
            }
        }
    }
}

/** Approximate vertical fraction (0f = top, 1f = bottom) of the first [query] match inside [body]. */
internal fun searchMatchFraction(body: String, query: String): Float? {
    if (body.isEmpty() || query.isBlank()) return null
    val range = findSearchRanges(body, query).firstOrNull() ?: return null
    val midpoint = (range.first + range.last + 1) / 2f
    return (midpoint / body.length.toFloat()).coerceIn(0f, 1f)
}

private suspend fun awaitFrame() = withFrameNanos { }

/** Scrolling, at the very bottom, and the newest message (index 0 of the reversed list) on screen. */
private fun LazyListState.viewport(): Triple<Boolean, Boolean, Boolean> =
    Triple(isScrollInProgress, !canScrollBackward, layoutInfo.visibleItemsInfo.firstOrNull()?.index == 0)

// Offsets in a reversed list are measured from the bottom edge, so an item's top edge is at
// viewportEndOffset - (offset + size) from the top.
private fun LazyListState.isFullyVisible(index: Int): Boolean {
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return false
    return info.offset >= layoutInfo.viewportStartOffset && info.offset + info.size <= layoutInfo.viewportEndOffset
}

/**
 * Pixels to scroll toward the newest end (a negative [scrollBy] in a reversed list) so an item at
 * [itemOffset] with [itemSize] lands with its top edge [topFraction] down from the top of the viewport,
 * or centred vertically when [centre] is true. When [itemSize] exceeds the viewport height and
 * [matchFraction] is provided (e.g. a long message matched in search), returns a signed shift that
 * centres the highlighted match inside the viewport instead of pinning the bottom of the bubble.
 */
internal fun reversedScrollShift(
    viewportStart: Int,
    viewportEnd: Int,
    itemOffset: Int,
    itemSize: Int,
    topFraction: Float = 0f,
    centre: Boolean = false,
    matchFraction: Float? = null,
): Int {
    val viewportHeight = viewportEnd - viewportStart
    if (viewportHeight <= 0) return 0
    if (centre && itemSize > viewportHeight && matchFraction != null) {
        val matchFromTop = (itemSize * matchFraction.coerceIn(0f, 1f)).toInt()
        val currentMatchFromBottom = (itemOffset + itemSize) - matchFromTop
        val desiredMatchFromBottom = viewportStart + viewportHeight / 2
        return desiredMatchFromBottom - currentMatchFromBottom
    }
    val desiredTopFromBottom = if (centre) {
        viewportEnd - ((viewportHeight - itemSize) / 2).coerceAtLeast(0)
    } else {
        viewportEnd - (viewportHeight * topFraction).toInt()
    }
    val currentTopFromBottom = itemOffset + itemSize
    return (desiredTopFromBottom - currentTopFromBottom).coerceAtLeast(0)
}

private suspend fun LazyListState.scrollItemToPosition(
    index: Int,
    topFraction: Float = 0f,
    centre: Boolean = false,
    matchFraction: Float? = null,
) {
    scrollToItem(index)
    awaitFrame()
    val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
    val shift = reversedScrollShift(
        viewportStart = layoutInfo.viewportStartOffset,
        viewportEnd = layoutInfo.viewportEndOffset,
        itemOffset = info.offset,
        itemSize = info.size,
        topFraction = topFraction,
        centre = centre,
        matchFraction = matchFraction,
    )
    if (shift != 0) scrollBy(-shift.toFloat())
}

private fun ThreadItem.key(): Long = when (this) {
    is Message -> getStableId()
    is ThreadItem.ThreadDateTime -> generateStableId(THREAD_DATE_TIME, date.toLong())
    is ThreadItem.ThreadUnreadSeparator -> generateStableId(THREAD_UNREAD_SEPARATOR, 0)
    // Filtered out before display.
    is ThreadItem.ThreadError, is ThreadItem.ThreadSending, is ThreadItem.ThreadSent -> 0L
}

private fun Message.isUnreadIncoming() = !read && isReceivedMessage() && !isScheduled

@Composable
private fun JumpToLatest(state: ThreadUiState, newestFirst: List<ThreadItem>, listState: LazyListState, onEvent: (ThreadEvent) -> Unit, modifier: Modifier = Modifier) {
    val unread = remember(newestFirst) { newestFirst.count { it is Message && it.isUnreadIncoming() && state.spamReason(it) == null } }
    val show by remember(newestFirst) {
        derivedStateOf {
            val bottom = listState.firstVisibleItemIndex
            listState.canScrollBackward && (bottom >= JUMP_BUTTON_ITEM_LIMIT ||
                (0 until bottom.coerceAtMost(newestFirst.size)).any { (newestFirst[it] as? Message)?.isUnreadIncoming() == true })
        }
    }
    val description = if (unread > 0) {
        stringResource(R.string.scroll_to_unread_messages, unread)
    } else {
        stringResource(R.string.scroll_to_latest_message)
    }
    AnimatedVisibility(show && !state.selecting, modifier.padding(Afsh.spacing.lg), enter = fadeIn(), exit = fadeOut()) {
        FloatingButton(
            AfshIcon.ArrowDown,
            description = description,
            onClick = { onEvent(ThreadEvent.JumpToLatest) },
            modifier = Modifier.testTag(THREAD_JUMP_TAG),
            text = if (unread > 0) pluralStringResource(R.plurals.thread_new_count, unread, unread) else null,
            secondary = true,
        )
    }
}

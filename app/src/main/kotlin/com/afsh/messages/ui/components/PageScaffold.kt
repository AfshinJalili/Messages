package com.afsh.messages.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.afsh.messages.R
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.afsh.messages.helpers.NavBadges
import com.afsh.messages.ui.Afsh

private const val COMPACT_HEIGHT_DP = 480
private const val EXPANDED_WIDTH_DP = 600

/** Content padding of every page body: 20dp sides, 20dp top, 24dp bottom. */
val PageContentPadding: PaddingValues
    @Composable get() = PaddingValues(start = Afsh.spacing.xl, top = Afsh.spacing.xl, end = Afsh.spacing.xl, bottom = Afsh.spacing.xxl)

/**
 * What a page's body sits on. [SURFACE] is the flat page of lists that fill the width (inbox-style rows);
 * [GROUPED] is the cool surfaceContainerLow canvas under [ListGroup] cards (Settings, conversation details,
 * New message). The app bar takes the same colour, so the canvas reads as one plane.
 */
enum class PageCanvas {
    SURFACE, GROUPED;

    val color: Color
        @Composable get() = when (this) {
            SURFACE -> MaterialTheme.colorScheme.surface
            GROUPED -> MaterialTheme.colorScheme.surfaceContainerLow
        }

    /** The app bar keeps the header role on a flat page and takes the canvas colour on a grouped one. */
    val barColor: Color
        @Composable get() = when (this) {
            SURFACE -> Afsh.colors.header.container
            GROUPED -> color
        }
}

/**
 * Where a page sits in the primary navigation, or null for a page outside it (a flow step). Badges
 * come from [counts], or from the shared [NavBadges] when it is null, so every page shows the same ones.
 */
class PageNavigation(
    val selected: TopDestination,
    val onSelect: (TopDestination) -> Unit,
    val counts: NavCounts? = null,
)

/** The navigation is a rail on wide and on short windows, the same rule the inbox uses. */
@Composable
fun usesNavigationRail(): Boolean {
    val configuration = LocalConfiguration.current
    return LocalListPane.current || configuration.screenHeightDp < COMPACT_HEIGHT_DP || configuration.screenWidthDp >= EXPANDED_WIDTH_DP
}

/**
 * True when the page is the list pane of 85's list-detail split: narrow, but the window is wide,
 * so the navigation is the rail, never a bottom bar under one pane.
 */
val LocalListPane = staticCompositionLocalOf { false }

/**
 * Selection mode of a page, owned by [PageScaffold]: while it is set, the app bar shows "[count] selected" with
 * Close and Select all, [SelectionBar] rises over the navigation with [actions] and [overflow], and Back clears.
 * Screens describe what is selected and what can be done; they never draw selection chrome themselves.
 */
@Immutable
class PageSelection(
    val count: Int,
    val onClear: () -> Unit,
    val actions: List<BarAction>,
    val overflow: List<BarAction> = emptyList(),
    val onSelectAll: (() -> Unit)? = null,
)

/**
 * A secondary page: [PageAppBar], the page body and the primary navigation, with one snackbar
 * host for Undo and [Notices]; null when the screen around this one has it. The app bar follows the body's scroll
 * (Material 3 pinned behavior). [badge] is a word beside the title. [selection] puts the page in selection mode (see
 * [PageSelection]). [bottomBar] replaces the navigation for anything else that sits at the bottom, such as a disabled
 * composer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    onBack: (() -> Unit)? = null,
    upAction: UpAction = UpAction.BACK,
    canvas: PageCanvas = PageCanvas.SURFACE,
    navigation: PageNavigation? = null,
    snackbarHostState: SnackbarHostState? = remember { SnackbarHostState() },
    selection: PageSelection? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    /** When set, replaces the default inset rule (use zero insets when a parent scaffold already cleared the nav bar). */
    contentWindowInsets: WindowInsets? = null,
    content: @Composable () -> Unit,
) {
    BackHandler(enabled = selection != null) { selection?.onClear?.invoke() }
    // The leaving bar keeps its icons until it has sunk, instead of blanking first.
    val leavingSelection = keptWhileLeaving(selection ?: NoSelection, empty = selection == null)
    val activeBar: (@Composable () -> Unit)? = if (selection != null) {
        { SelectionBar(leavingSelection.actions, overflow = leavingSelection.overflow) }
    } else {
        bottomBar
    }
    val railNav = navigation.takeIf { activeBar == null && usesNavigationRail() }
    val rail = railNav != null
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = canvas.color,
        // The app bar and navigation handle the top and bottom insets themselves.
        contentWindowInsets = contentWindowInsets ?: if (rail || (navigation == null && activeBar == null)) {
            WindowInsets.navigationBars
        } else {
            WindowInsets(0)
        },
        snackbarHost = { snackbarHostState?.let { AfshSnackbarHost(it) } },
        bottomBar = { PageBottom(navigation.takeUnless { rail }, activeBar) },
    ) { padding ->
        Row(
            Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            if (railNav != null) {
                PrimaryNavigation(railNav, vertical = true)
            }
            Column(Modifier.weight(1f)) {
                if (selection != null) {
                    SelectionAppBar(selection, scrollBehavior, canvas.barColor)
                } else {
                    PageAppBar(
                        title,
                        subtitle = subtitle,
                        badge = badge,
                        onBack = onBack,
                        upAction = upAction,
                        scrollBehavior = scrollBehavior,
                        containerColor = canvas.barColor,
                        actions = actions,
                    )
                }
                Box(Modifier.weight(1f)) { content() }
            }
        }
    }
}

/** The [bar] rises over the navigation instead of snapping in, as on the conversation list. */
@Composable
private fun PageBottom(navigation: PageNavigation?, bar: (@Composable () -> Unit)?) {
    val shown = when {
        bar != null -> PageBottomBar.CUSTOM
        navigation != null -> PageBottomBar.NAVIGATION
        else -> PageBottomBar.NONE
    }
    val leaving = keptWhileLeaving(bar ?: NoBottomBar, empty = bar == null)
    BottomBarSwitch(shown) {
        when (it) {
            PageBottomBar.CUSTOM -> leaving()
            PageBottomBar.NAVIGATION -> navigation?.let { nav -> PrimaryNavigation(nav) }
            PageBottomBar.NONE -> Unit
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionAppBar(selection: PageSelection, scrollBehavior: TopAppBarScrollBehavior, containerColor: Color) =
    PageAppBar(
        selectionTitle(selection.count),
        onBack = selection.onClear,
        upAction = UpAction.CLOSE,
        scrollBehavior = scrollBehavior,
        containerColor = containerColor,
    ) {
        selection.onSelectAll?.let { selectAll ->
            PageAppBarAction(AfshIcon.CheckAll, stringResource(com.afsh.commons.R.string.select_all), onClick = selectAll)
        }
    }

/** "3 selected": the title of every screen in selection mode. */
@Composable
fun selectionTitle(count: Int): String = pluralStringResource(R.plurals.inbox_selected, count, count)

private val NoSelection = PageSelection(0, onClear = {}, actions = emptyList())

private enum class PageBottomBar { CUSTOM, NAVIGATION, NONE }

private val NoBottomBar: @Composable () -> Unit = {}

@Composable
private fun PrimaryNavigation(navigation: PageNavigation, vertical: Boolean = false) {
    val shared by NavBadges.counts.collectAsState()
    PrimaryNavigation(navigation.selected, navigation.onSelect, counts = navigation.counts ?: shared, vertical = vertical)
}

/**
 * Component / undo snackbar: inverseSurface slab, bold message, inverseAccent action. While its screen is in front it
 * also shows what [Notices] says.
 */
@Composable
fun AfshSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, activity, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            Notices.showIn(state, leaving = { activity?.isFinishing == true })
        }
    }
    SnackbarHost(state, modifier) { data ->
        Snackbar(
            data,
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            actionColor = Afsh.colors.inverseAccent,
        )
    }
}

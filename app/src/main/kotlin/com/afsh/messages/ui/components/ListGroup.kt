package com.afsh.messages.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import com.afsh.messages.ui.Afsh

/**
 * True inside a [ListGroup]: setting rows then sit on their own surface card instead of bleeding into the page.
 * Read by [SettingItem] and the setting rows built on it.
 */
internal val LocalListGroup = staticCompositionLocalOf { false }

/** Where an item sits in a group of cards: outer corners round, the corners it shares with a neighbour stay tight. */
enum class GroupPosition {
    ONLY, FIRST, MIDDLE, LAST;

    companion object {
        fun of(index: Int, count: Int): GroupPosition = when {
            count <= 1 -> ONLY
            index == 0 -> FIRST
            index == count - 1 -> LAST
            else -> MIDDLE
        }
    }
}

/** The card shape of an item at [position]: the group's [MaterialTheme.shapes].medium outside, extraSmall inside. */
@Composable
fun GroupPosition.shape(): Shape {
    val outer = MaterialTheme.shapes.medium
    val inner = MaterialTheme.shapes.extraSmall
    return when (this) {
        GroupPosition.ONLY -> outer
        GroupPosition.FIRST -> outer.copy(bottomStart = inner.bottomStart, bottomEnd = inner.bottomEnd)
        GroupPosition.MIDDLE -> inner
        GroupPosition.LAST -> outer.copy(topStart = inner.topStart, topEnd = inner.topEnd)
    }
}

/**
 * Component / grouped list: related rows as a stack of surface cards on a [PageCanvas.GROUPED] page, with
 * [Afsh.spacing].xxs between them so the canvas shows through. The stack is clipped to the outer shape, so the
 * first and last cards take the round corners. Setting rows inside need nothing else: they draw their own card.
 * Any other content draws its card with [GroupedItem] (position [GroupPosition.MIDDLE]).
 */
@Composable
fun ListGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs),
    ) {
        CompositionLocalProvider(LocalListGroup provides true) { content() }
    }
}

/**
 * One card of a group in a lazy list, where a [ListGroup] cannot wrap the items: a surface in [position]'s shape,
 * with the group's gap above every card but the first. For custom rows (people, actions); setting rows go in a
 * [ListGroup], which gives them their card.
 */
@Composable
fun GroupedItem(position: GroupPosition, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val gap = if (position == GroupPosition.ONLY || position == GroupPosition.FIRST) Modifier else Modifier.padding(top = Afsh.spacing.xxs)
    Surface(
        modifier = gap.then(modifier).fillMaxWidth(),
        shape = position.shape(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        content()
    }
}

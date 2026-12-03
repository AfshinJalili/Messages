package com.afsh.messages.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.AfshTheme
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.DestinationCard
import com.afsh.messages.ui.components.PageAppBar
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.inbox.LibraryDestination

private val SpamRulesPillMinHeight = 40.dp
private val SpamRulesIconSize = 18.dp
private val SpamRulesBorderWidth = 1.dp

/** 17 · Library / destinations. [destinations] are the ones the current settings make available. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    destinations: List<LibraryDestination>,
    unreadSpam: Int,
    onOpen: (LibraryDestination) -> Unit,
    modifier: Modifier = Modifier,
    onSpamRules: (() -> Unit)? = null,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        PageAppBar(
            stringResource(R.string.inbox_nav_library),
            scrollBehavior = scrollBehavior,
            actions = {
                if (onSpamRules != null) {
                    Surface(
                        onClick = onSpamRules,
                        shape = CircleShape,
                        color = colors.surface,
                        contentColor = colors.primary,
                        border = BorderStroke(SpamRulesBorderWidth, colors.outlineVariant),
                        modifier = Modifier
                            .padding(end = Afsh.spacing.md)
                            .heightIn(min = SpamRulesPillMinHeight),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Afsh.spacing.md, vertical = Afsh.spacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painter = AfshIcon.SpamShield.painter(),
                                contentDescription = null,
                                modifier = Modifier.size(SpamRulesIconSize),
                            )
                            Text(
                                text = stringResource(R.string.spam_rules),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            destinations.forEach { destination ->
                DestinationCard(
                    icon = destination.icon,
                    label = stringResource(destination.label),
                    description = stringResource(destination.description),
                    onClick = { onOpen(destination) },
                    badge = if (destination == LibraryDestination.SPAM) unreadSpam else 0,
                )
            }
        }
    }
}

@Preview(name = "17 · Library")
@Composable
private fun LibraryPreview() = AfshTheme(dark = false) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        LibraryScreen(LibraryDestination.entries, unreadSpam = 3, onOpen = {}, onSpamRules = {})
    }
}

@Preview(name = "17 · Library · dark")
@Composable
private fun LibraryDarkPreview() = AfshTheme(dark = true) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        LibraryScreen(LibraryDestination.entries, unreadSpam = 0, onOpen = {}, onSpamRules = {})
    }
}

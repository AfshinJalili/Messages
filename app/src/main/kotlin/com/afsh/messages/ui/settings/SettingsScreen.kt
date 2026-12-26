package com.afsh.messages.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.afsh.messages.R
import com.afsh.messages.helpers.SwipeAction
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ListGroup
import com.afsh.messages.ui.components.MessageDialog
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.PageCanvas
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageNavigation
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.PickerOption
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SettingIconTone
import com.afsh.messages.ui.components.SettingsBottomSheetPicker
import com.afsh.messages.ui.components.SwitchSetting
import com.afsh.messages.ui.ltr

/**
 * Settings: the overview (24) and its pages, one at a time. [page] and [onPage] keep the stack in
 * the activity, so Back and recreation return to the right page.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    page: SettingsPage,
    navigation: PageNavigation?,
    snackbarHostState: SnackbarHostState?,
    onBack: () -> Unit,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    /** True when hosted as a MainActivity tab: the outer scaffold already owns nav and snackbar. */
    embedded: Boolean = false,
) {
    // Back (including predictive) is owned by ScreenStack in SettingsController so the gesture
    // drives the same slide-out as the up arrow and the system back button.
    PageScaffold(
        title = stringResource(page.title),
        modifier = modifier,
        subtitle = page.subtitle?.let { stringResource(it) },
        // The overview is a top-level tab: no back button there (R1-01).
        onBack = onBack.takeIf { page != SettingsPage.OVERVIEW },
        canvas = PageCanvas.GROUPED,
        navigation = navigation.takeUnless { embedded },
        snackbarHostState = snackbarHostState.takeUnless { embedded },
        contentWindowInsets = if (embedded) WindowInsets(0) else null,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
        ) {
            when (page) {
                SettingsPage.OVERVIEW -> Overview(state, onEvent)
                SettingsPage.APPEARANCE -> AppearancePage(state, onEvent)
                SettingsPage.WRITING -> WritingPage(state, onEvent)
                SettingsPage.NOTIFICATIONS -> NotificationsPage(state, onEvent)
                SettingsPage.INTERACTIONS -> InteractionsPage(state, onEvent)
                SettingsPage.PRIVACY -> PrivacyPage(state, onEvent)
                SettingsPage.BACKUP -> BackupPage(state, onEvent)
                SettingsPage.EXPORT -> ExportPage(state, onEvent)
                SettingsPage.IMPORT_REVIEW -> ImportReviewPage(state, onEvent)
                SettingsPage.ABOUT -> AboutPage(state, onEvent)
                SettingsPage.FILTER_RULES, SettingsPage.BLOCK_PHRASES ->
                    error("${page.name} is hosted by SettingsController")
            }
        }
    }
}

/** 24 · Settings / overview, ordered by daily frequency with tinted icons and live summaries. */
@Composable
private fun ColumnScope.Overview(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    fun open(page: SettingsPage) = onEvent(SettingsEvent.Open(page))
    val appearanceSummary = stringResource(
        R.string.detail_pair,
        stringResource(state.theme.label),
        stringResource(fontSizeLabel(state.fontSize)),
    )
    val notificationsSummary = stringResource(
        R.string.detail_pair,
        stringResource(if (state.alertsEnabled) R.string.setting_on else R.string.setting_off),
        stringResource(lockScreenLabel(state.lockScreen)),
    )
    val interactionsSummary = if (state.swipeRight != SwipeAction.NONE || state.swipeLeft != SwipeAction.NONE) {
        stringResource(
            R.string.detail_pair,
            stringResource(state.swipeRight.label),
            stringResource(state.swipeLeft.label),
        )
    } else {
        stringResource(R.string.settings_interactions_summary)
    }
    val backupSummary = if (state.weeklyBackup && state.lastBackup.isNotEmpty()) {
        stringResource(R.string.last_backup, state.lastBackup)
    } else {
        stringResource(R.string.settings_backup_summary)
    }

    SectionHeading(stringResource(R.string.settings_your_experience))
    ListGroup {
        NavigationSetting(
            stringResource(R.string.settings_appearance),
            onClick = { open(SettingsPage.APPEARANCE) },
            icon = AfshIcon.Language,
            iconTone = SettingIconTone.Accent,
            value = appearanceSummary,
        )
        NavigationSetting(
            stringResource(com.afsh.commons.R.string.notifications),
            onClick = { open(SettingsPage.NOTIFICATIONS) },
            icon = AfshIcon.Notifications,
            iconTone = SettingIconTone.Accent,
            value = notificationsSummary,
        )
        NavigationSetting(
            stringResource(R.string.settings_writing),
            onClick = { open(SettingsPage.WRITING) },
            icon = AfshIcon.Send,
            iconTone = SettingIconTone.Accent,
            value = stringResource(R.string.settings_writing_summary),
        )
        NavigationSetting(
            stringResource(R.string.settings_interactions),
            onClick = { open(SettingsPage.INTERACTIONS) },
            icon = AfshIcon.Swipe,
            iconTone = SettingIconTone.Accent,
            value = interactionsSummary,
        )
    }
    SectionHeading(stringResource(R.string.settings_control))
    ListGroup {
        NavigationSetting(
            stringResource(R.string.spam_rules),
            onClick = { open(SettingsPage.FILTER_RULES) },
            icon = AfshIcon.SpamShield,
            iconTone = SettingIconTone.Accent,
            value = stringResource(R.string.settings_filter_rules_summary),
        )
        NavigationSetting(
            stringResource(R.string.settings_privacy),
            onClick = { open(SettingsPage.PRIVACY) },
            icon = AfshIcon.Lock,
            iconTone = SettingIconTone.Accent,
            value = stringResource(R.string.settings_privacy_summary),
        )
        NavigationSetting(
            stringResource(R.string.settings_backup),
            onClick = { open(SettingsPage.BACKUP) },
            icon = AfshIcon.Backup,
            iconTone = SettingIconTone.Subtle,
            value = backupSummary,
        )
        NavigationSetting(
            stringResource(R.string.about_app),
            onClick = { open(SettingsPage.ABOUT) },
            icon = AfshIcon.Info,
            iconTone = SettingIconTone.Subtle,
            value = stringResource(R.string.about_summary),
        )
    }
    if (state.version.isNotEmpty()) {
        SettingsVersionFooter(state.version)
    }
}

/** Minimal centered version caption at the bottom of Settings overview and About. */
@Composable
private fun SettingsVersionFooter(version: String) {
    Text(
        text = stringResource(R.string.settings_footer, stringResource(R.string.messages), ltr(version)),
        style = MaterialTheme.typography.bodySmall,
        color = Afsh.colors.mutedText,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Afsh.spacing.lg, bottom = Afsh.spacing.sm),
    )
}

/** 49 · Settings / gestures and dates ("Interactions"). Swipe directions are physical, not mirrored. */
@Composable
private fun InteractionsPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf<Boolean?>(null) }
    SectionHeading(stringResource(R.string.swipe_in_the_inbox))
    ListGroup {
        NavigationSetting(
            stringResource(R.string.swipe_right),
            onClick = { choosing = true },
            value = stringResource(state.swipeRight.label),
        )
        NavigationSetting(
            stringResource(R.string.swipe_left),
            onClick = { choosing = false },
            value = stringResource(state.swipeLeft.label),
        )
    }
    SectionHeading(stringResource(R.string.archive_behavior))
    ListGroup {
        SwitchSetting(
            stringResource(R.string.keep_conversations_archived),
            checked = state.keepArchived,
            onCheckedChange = { onEvent(SettingsEvent.SetKeepArchived(it)) },
            value = stringResource(if (state.keepArchived) R.string.keep_archived_on else R.string.keep_archived_off),
        )
    }
    choosing?.let { towardsRight ->
        val current = if (towardsRight) state.swipeRight else state.swipeLeft
        // "Off" reads best last; Archive goes where the provider cannot archive.
        val actions = (SwipeAction.entries - SwipeAction.NONE)
            .filter { it != SwipeAction.ARCHIVE || state.archiveAvailable } +
            SwipeAction.NONE
        SettingsBottomSheetPicker(
            title = stringResource(if (towardsRight) R.string.swipe_right else R.string.swipe_left),
            options = actions.map { action ->
                PickerOption(
                    value = action,
                    title = stringResource(action.label),
                    subtitle = stringResource(swipeActionDescription(action)),
                )
            },
            selected = current,
            onSelect = { onEvent(SettingsEvent.SetSwipe(towardsRight, it)) },
            onDismiss = { choosing = null },
        )
    }
}

private fun swipeActionDescription(action: SwipeAction) = when (action) {
    SwipeAction.ARCHIVE -> R.string.swipe_action_archive_desc
    SwipeAction.DELETE -> R.string.swipe_action_delete_desc
    SwipeAction.MUTE -> R.string.swipe_action_mute_desc
    SwipeAction.NONE -> R.string.swipe_action_none_desc
}

/** 48 · About / app information. */
@Composable
private fun AboutPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    var privacyOpen by rememberSaveable { mutableStateOf(false) }
    var licensesOpen by rememberSaveable { mutableStateOf(false) }
    ListGroup {
        NavigationSetting(
            stringResource(R.string.help_and_support),
            onClick = { onEvent(SettingsEvent.OpenHelp) },
        )
        NavigationSetting(
            stringResource(R.string.privacy_information),
            onClick = { privacyOpen = true },
        )
        NavigationSetting(
            stringResource(R.string.open_source_licenses),
            onClick = { licensesOpen = true },
        )
        // The app stays offline (#214): the browser fetches the release and Android installs it.
        NavigationSetting(
            stringResource(R.string.check_for_updates),
            onClick = { onEvent(SettingsEvent.CheckForUpdates) },
            value = stringResource(R.string.check_for_updates_summary),
            disclosureIcon = AfshIcon.OpenExternal,
        )
    }
    if (state.version.isNotEmpty()) {
        SettingsVersionFooter(state.version)
    }
    if (privacyOpen) {
        MessageDialog(
            title = stringResource(R.string.privacy_information),
            text = stringResource(R.string.privacy_information_text),
            dismissLabel = stringResource(com.afsh.commons.R.string.ok),
            onDismiss = { privacyOpen = false },
        )
    }
    if (licensesOpen) {
        MessageDialog(
            title = stringResource(R.string.open_source_licenses),
            text = stringResource(R.string.open_source_licenses_text),
            dismissLabel = stringResource(com.afsh.commons.R.string.ok),
            onDismiss = { licensesOpen = false },
        )
    }
}

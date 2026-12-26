package com.afsh.messages.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afsh.commons.helpers.DATE_FORMAT_EIGHT
import com.afsh.commons.helpers.DATE_FORMAT_FIVE
import com.afsh.commons.helpers.DATE_FORMAT_FOUR
import com.afsh.commons.helpers.DATE_FORMAT_ONE
import com.afsh.commons.helpers.DATE_FORMAT_SEVEN
import com.afsh.commons.helpers.DATE_FORMAT_SIX
import com.afsh.commons.helpers.DATE_FORMAT_THREE
import com.afsh.commons.helpers.DATE_FORMAT_TWO
import com.afsh.commons.helpers.FONT_SIZE_EXTRA_LARGE
import com.afsh.commons.helpers.FONT_SIZE_LARGE
import com.afsh.commons.helpers.FONT_SIZE_MEDIUM
import com.afsh.commons.helpers.FONT_SIZE_SMALL
import com.afsh.messages.R
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.FILE_SIZE_100_KB
import com.afsh.messages.helpers.FILE_SIZE_1_MB
import com.afsh.messages.helpers.FILE_SIZE_200_KB
import com.afsh.messages.helpers.FILE_SIZE_2_MB
import com.afsh.messages.helpers.FILE_SIZE_300_KB
import com.afsh.messages.helpers.FILE_SIZE_600_KB
import com.afsh.messages.helpers.FILE_SIZE_NONE
import com.afsh.messages.helpers.LOCK_SCREEN_NOTHING
import com.afsh.messages.helpers.LOCK_SCREEN_SENDER
import com.afsh.messages.helpers.LOCK_SCREEN_SENDER_MESSAGE
import com.afsh.messages.helpers.formatDate
import com.afsh.messages.helpers.lockScreenShowsMessage
import com.afsh.messages.helpers.lockScreenShowsSender
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ConfirmationSheet
import com.afsh.messages.ui.components.InfoPanel
import com.afsh.messages.ui.components.ListGroup
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.PickerOption
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SegmentedSetting
import com.afsh.messages.ui.components.SettingsBottomSheetPicker
import com.afsh.messages.ui.components.SwitchSetting
import com.afsh.messages.ui.components.appLocale

private val PreviewLineWidth = 62.dp
private val PreviewLineHeight = 8.dp
private val SwatchHeight = 28.dp
private val LockPreviewIconSize = 20.dp
private val SelectedCardBorderWidth = 1.5.dp
private const val CARD_SELECTION_DURATION_MS = 160

/** Inset of the miniature page drawn inside a theme swatch; swatch geometry, not page spacing. */
private val PreviewPageInset = 6.dp

private const val UNDO_SEND_SHORT = 3
private const val UNDO_SEND_MEDIUM = 5
private const val UNDO_SEND_LONG = 10

private val dateFormats = listOf(
    DATE_FORMAT_ONE, DATE_FORMAT_TWO, DATE_FORMAT_THREE, DATE_FORMAT_FOUR,
    DATE_FORMAT_FIVE, DATE_FORMAT_SIX, DATE_FORMAT_SEVEN, DATE_FORMAT_EIGHT,
)

/** Which bottom sheet picker/confirmation a page has open; saved so it survives rotation. */
private enum class Picker {
    UNDO_SEND, FONT_SIZE, DATE_FORMAT, MMS_LIMIT, EMPTY_BIN, CLEAR_SEARCHES,
}

@Composable
private fun cancel() = stringResource(com.afsh.commons.R.string.cancel)

/** 25 · Settings / appearance. */
@Composable
internal fun AppearancePage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    val today = remember { System.currentTimeMillis() }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = remember(context, configuration) { appLocale(context) }
    SectionHeading(stringResource(R.string.settings_theme))
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        ThemeChoice.entries.forEach { theme ->
            ThemeCard(theme, selected = theme == state.theme, onClick = { onEvent(SettingsEvent.SetTheme(theme)) }, Modifier.weight(1f))
        }
    }
    SectionHeading(stringResource(R.string.settings_app_icon))
    AppIconPicker(state.appIcon, onChoose = { onEvent(SettingsEvent.SetAppIcon(it)) })
    SectionHeading(stringResource(R.string.settings_reading))
    ListGroup {
        NavigationSetting(
            stringResource(R.string.text_size),
            onClick = { picker = Picker.FONT_SIZE },
            value = stringResource(R.string.text_size_value, stringResource(fontSizeLabel(state.fontSize))),
        )
        if (state.languagePicker) {
            NavigationSetting(
                stringResource(com.afsh.commons.R.string.language),
                onClick = { onEvent(SettingsEvent.ChangeLanguage) },
                value = state.language,
            )
        }
        state.useEnglish?.let { useEnglish ->
            SwitchSetting(
                stringResource(com.afsh.commons.R.string.use_english_language),
                checked = useEnglish,
                onCheckedChange = { onEvent(SettingsEvent.SetUseEnglish(it)) },
            )
        }
        SegmentedSetting(
            label = stringResource(R.string.calendar),
            options = CalendarSystem.entries.map { it to stringResource(calendarLabel(it)) },
            selected = state.calendar,
            onSelect = { onEvent(SettingsEvent.SetCalendar(it)) },
        )
        NavigationSetting(
            stringResource(R.string.date_and_time),
            onClick = { picker = Picker.DATE_FORMAT },
            value = formatDate(state.dateFormat, today, state.calendar, locale),
        )
        SwitchSetting(
            stringResource(R.string.use_24_hour_time),
            checked = state.use24Hour,
            onCheckedChange = { onEvent(SettingsEvent.SetUse24Hour(it)) },
        )
        SwitchSetting(
            stringResource(R.string.show_inbox_unread_count),
            checked = state.inboxUnreadCount,
            onCheckedChange = { onEvent(SettingsEvent.SetInboxUnreadCount(it)) },
        )
    }
    when (picker) {
        Picker.FONT_SIZE -> SettingsBottomSheetPicker(
            title = stringResource(R.string.text_size),
            options = listOf(FONT_SIZE_SMALL, FONT_SIZE_MEDIUM, FONT_SIZE_LARGE, FONT_SIZE_EXTRA_LARGE).map { size ->
                PickerOption(
                    value = size,
                    title = stringResource(fontSizeLabel(size)),
                    subtitle = stringResource(fontSizeDescription(size)),
                )
            },
            selected = state.fontSize,
            onSelect = { onEvent(SettingsEvent.SetFontSize(it)) },
            onDismiss = { picker = null },
        )

        Picker.DATE_FORMAT -> SettingsBottomSheetPicker(
            title = stringResource(R.string.date_and_time),
            options = dateFormats.map { format ->
                PickerOption(
                    value = format,
                    title = formatDate(format, today, state.calendar, locale),
                )
            },
            selected = state.dateFormat,
            onSelect = { onEvent(SettingsEvent.SetDateFormat(it)) },
            onDismiss = { picker = null },
        )

        else -> Unit
    }
}

/** A theme card: its name over a line in the colour it leads with. The chosen one is marked as in [AppIconPicker]. */
@Composable
private fun ThemeCard(theme: ThemeChoice, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) colors.secondaryContainer else colors.surface,
        animationSpec = tween(durationMillis = CARD_SELECTION_DURATION_MS),
        label = "theme_card_bg",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.onSecondaryContainer else colors.onSurface,
        animationSpec = tween(durationMillis = CARD_SELECTION_DURATION_MS),
        label = "theme_card_fg",
    )
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
        border = if (selected) BorderStroke(SelectedCardBorderWidth, Afsh.colors.optionSelectedBorder) else null,
    ) {
        Column(
            Modifier.padding(vertical = Afsh.spacing.md, horizontal = Afsh.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(theme.label),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
            ThemeSwatch(theme)
        }
    }
}

/**
 * A small picture of the theme itself: a light page with a primary line, a dark page with its
 * primary line, or the two side by side for System.
 */
@Composable
private fun ThemeSwatch(theme: ThemeChoice) {
    @Composable
    fun Page(dark: Boolean, modifier: Modifier) {
        val preview = Afsh.colors.themePreview.let { if (dark) it.dark else it.light }
        Box(
            modifier
                .fillMaxHeight()
                .background(preview.container)
                .padding(horizontal = PreviewPageInset),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = PreviewLineHeight)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(preview.content),
            )
        }
    }
    Row(
        Modifier
            .width(PreviewLineWidth)
            .height(SwatchHeight)
            .clip(MaterialTheme.shapes.extraSmall)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall),
    ) {
        when (theme) {
            ThemeChoice.LIGHT -> Page(dark = false, Modifier.weight(1f))
            ThemeChoice.DARK -> Page(dark = true, Modifier.weight(1f))
            ThemeChoice.SYSTEM -> {
                Page(dark = false, Modifier.weight(1f))
                Page(dark = true, Modifier.weight(1f))
            }
        }
    }
}

/** 26 · Settings / writing and sending. Binary settings are switches (R5-36). */
@Composable
internal fun WritingPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    val waits = mapOf(
        0 to stringResource(R.string.setting_off),
        UNDO_SEND_SHORT to pluralStringResource(R.plurals.seconds, UNDO_SEND_SHORT, UNDO_SEND_SHORT),
        UNDO_SEND_MEDIUM to pluralStringResource(R.plurals.seconds, UNDO_SEND_MEDIUM, UNDO_SEND_MEDIUM),
        UNDO_SEND_LONG to pluralStringResource(R.plurals.seconds, UNDO_SEND_LONG, UNDO_SEND_LONG),
    )
    SectionHeading(stringResource(R.string.settings_composer))
    ListGroup {
        SwitchSetting(
            stringResource(R.string.send_on_enter),
            state.sendOnEnter,
            { onEvent(SettingsEvent.SetSendOnEnter(it)) },
        )
        SwitchSetting(
            stringResource(R.string.show_character_counter),
            state.characterCounter,
            { onEvent(SettingsEvent.SetCharacterCounter(it)) },
        )
        SwitchSetting(
            stringResource(R.string.use_simple_characters),
            state.simpleCharacters,
            { onEvent(SettingsEvent.SetSimpleCharacters(it)) },
        )
        NavigationSetting(
            stringResource(R.string.undo_send),
            onClick = { picker = Picker.UNDO_SEND },
            value = waits[state.undoSendSeconds],
        )
        NavigationSetting(
            stringResource(R.string.quick_replies),
            onClick = { onEvent(SettingsEvent.EditQuickReplies) },
            value = stringResource(R.string.quick_replies_text),
        )
    }
    if (picker == Picker.UNDO_SEND) {
        SettingsBottomSheetPicker(
            title = stringResource(R.string.undo_send),
            options = waits.map { (seconds, label) ->
                PickerOption(
                    value = seconds,
                    title = label,
                    subtitle = stringResource(
                        if (seconds == 0) R.string.undo_send_off_desc else R.string.undo_send_delay_desc,
                    ),
                )
            },
            selected = state.undoSendSeconds,
            onSelect = { onEvent(SettingsEvent.SetUndoSend(it)) },
            onDismiss = { picker = null },
        )
    }
    val limits = listOf(
        FILE_SIZE_NONE to R.string.mms_file_size_limit_none,
        FILE_SIZE_2_MB to R.string.mms_file_size_limit_2mb,
        FILE_SIZE_1_MB to R.string.mms_file_size_limit_1mb,
        FILE_SIZE_600_KB to R.string.mms_file_size_limit_600kb,
        FILE_SIZE_300_KB to R.string.mms_file_size_limit_300kb,
        FILE_SIZE_200_KB to R.string.mms_file_size_limit_200kb,
        FILE_SIZE_100_KB to R.string.mms_file_size_limit_100kb,
    )
    SectionHeading(stringResource(R.string.settings_delivery))
    ListGroup {
        SwitchSetting(
            stringResource(R.string.enable_delivery_reports),
            state.deliveryReports,
            { onEvent(SettingsEvent.SetDeliveryReports(it)) },
        )
        SwitchSetting(
            stringResource(R.string.send_long_message_mms),
            state.longAsMms,
            { onEvent(SettingsEvent.SetLongAsMms(it)) },
        )
        SwitchSetting(
            stringResource(R.string.group_message_mms),
            state.groupAsMms,
            { onEvent(SettingsEvent.SetGroupAsMms(it)) },
        )
        NavigationSetting(
            stringResource(R.string.mms_file_size_limit),
            onClick = { picker = Picker.MMS_LIMIT },
            value = stringResource(limits.firstOrNull { it.first == state.mmsLimit }?.second ?: R.string.mms_file_size_limit_none),
        )
    }
    if (picker == Picker.MMS_LIMIT) {
        SettingsBottomSheetPicker(
            title = stringResource(R.string.mms_file_size_limit),
            options = limits.map { (bytes, labelRes) ->
                PickerOption(
                    value = bytes,
                    title = stringResource(labelRes),
                    subtitle = stringResource(
                        if (bytes == FILE_SIZE_NONE) R.string.mms_limit_none_desc else R.string.mms_limit_resize_desc,
                    ),
                )
            },
            selected = state.mmsLimit,
            onSelect = { onEvent(SettingsEvent.SetMmsLimit(it)) },
            onDismiss = { picker = null },
        )
    }
}

/** 27 · Settings / notifications. Alerts, sound and vibration live in Android's notification settings. */
@Composable
internal fun NotificationsPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    val lockOptions = listOf(
        LOCK_SCREEN_SENDER_MESSAGE to stringResource(R.string.sender_and_message),
        LOCK_SCREEN_SENDER to stringResource(R.string.sender_only),
        LOCK_SCREEN_NOTHING to stringResource(com.afsh.commons.R.string.nothing),
    )
    SectionHeading(stringResource(R.string.settings_alerts))
    ListGroup {
        NavigationSetting(
            stringResource(R.string.new_message_alerts),
            onClick = { onEvent(SettingsEvent.OpenAlertSettings) },
            value = stringResource(if (state.alertsEnabled) R.string.setting_on else R.string.setting_off),
        )
        NavigationSetting(
            stringResource(R.string.sound_and_vibration),
            onClick = { onEvent(SettingsEvent.OpenSoundSettings) },
            value = stringResource(R.string.sound_and_vibration_value),
        )
    }
    SectionHeading(stringResource(R.string.settings_lock_screen))
    LockScreenPreview(state.lockScreen)
    ListGroup {
        SegmentedSetting(
            label = stringResource(R.string.lock_screen_visibility),
            options = lockOptions,
            selected = state.lockScreen,
            onSelect = { onEvent(SettingsEvent.SetLockScreen(it)) },
        )
    }
    InfoPanel(
        title = stringResource(R.string.per_conversation_alerts),
        body = stringResource(R.string.per_conversation_alerts_value),
        modifier = Modifier.padding(top = Afsh.spacing.md),
    )
}

/** What a locked phone shows for a new message with the current choice. */
@Composable
private fun LockScreenPreview(visibility: Int) {
    val colors = MaterialTheme.colorScheme
    val sender = stringResource(if (lockScreenShowsSender(visibility)) R.string.lock_preview_sender else R.string.lock_preview_app)
    val body = stringResource(
        if (lockScreenShowsMessage(visibility)) R.string.lock_preview_message else R.string.new_message,
    )
    Card(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Afsh.spacing.xs),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        Row(
            Modifier.padding(Afsh.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            Icon(
                AfshIcon.Chat.painter(),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(LockPreviewIconSize),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
                Text(sender, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = colors.onSurface)
                Text(body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** 28 · Settings / privacy and lock. */
@Composable
internal fun PrivacyPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    SectionHeading(stringResource(R.string.settings_app_access))
    ListGroup {
        SwitchSetting(
            stringResource(R.string.app_lock),
            checked = state.appLock,
            onCheckedChange = { onEvent(SettingsEvent.ToggleAppLock) },
            value = stringResource(if (state.appLock) R.string.app_lock_on else R.string.app_lock_off),
        )
        NavigationSetting(
            stringResource(R.string.locked_chats),
            onClick = { onEvent(SettingsEvent.OpenLockedChats) },
            value = stringResource(R.string.locked_chats_setting),
        )
    }
    SectionHeading(stringResource(R.string.settings_data))
    ListGroup {
        SwitchSetting(
            stringResource(com.afsh.commons.R.string.move_items_into_recycle_bin),
            checked = state.useRecycleBin,
            onCheckedChange = { onEvent(SettingsEvent.SetUseRecycleBin(it)) },
            value = stringResource(R.string.recycle_bin_setting_value),
        )
        if (state.useRecycleBin) {
            NavigationSetting(
                stringResource(com.afsh.commons.R.string.empty_recycle_bin),
                onClick = { if (state.recycleBinMessages > 0) picker = Picker.EMPTY_BIN },
                value = pluralStringResource(R.plurals.delete_messages, state.recycleBinMessages, state.recycleBinMessages),
                disclosure = false,
                destructive = state.recycleBinMessages > 0,
                enabled = state.recycleBinMessages > 0,
            )
        }
        SwitchSetting(
            stringResource(R.string.delete_old_codes),
            checked = state.deleteOldCodes,
            onCheckedChange = { onEvent(SettingsEvent.SetDeleteOldCodes(it)) },
            value = stringResource(R.string.delete_old_codes_text),
        )
        NavigationSetting(
            stringResource(R.string.clear_recent_searches),
            onClick = { if (state.recentSearches > 0) picker = Picker.CLEAR_SEARCHES },
            value = pluralStringResource(R.plurals.recent_search_count, state.recentSearches, state.recentSearches),
            disclosure = false,
            enabled = state.recentSearches > 0,
        )
    }
    InfoPanel(
        title = stringResource(R.string.no_account_required),
        body = stringResource(R.string.no_account_required_text),
        modifier = Modifier.padding(top = Afsh.spacing.md),
        prominent = true,
    )
    if (state.oldCodes > 0) {
        ConfirmationSheet(
            title = stringResource(R.string.delete_old_codes),
            explanation = pluralStringResource(
                if (state.useRecycleBin) R.plurals.old_codes_to_bin else R.plurals.old_codes_forever,
                state.oldCodes,
                state.oldCodes,
            ),
            confirmLabel = stringResource(R.string.turn_on),
            dismissLabel = cancel(),
            onConfirm = { onEvent(SettingsEvent.ConfirmDeleteOldCodes) },
            onDismiss = { onEvent(SettingsEvent.KeepOldCodes) },
        )
    }
    when (picker) {
        Picker.EMPTY_BIN -> ConfirmationSheet(
            title = stringResource(R.string.empty_bin_title),
            explanation = stringResource(R.string.empty_recycle_bin_messages_confirmation),
            confirmLabel = stringResource(R.string.recycle_bin_empty),
            dismissLabel = cancel(),
            onConfirm = { onEvent(SettingsEvent.EmptyRecycleBin) },
            onDismiss = { picker = null },
            destructive = true,
        )

        Picker.CLEAR_SEARCHES -> ConfirmationSheet(
            title = stringResource(R.string.clear_recent_searches_title),
            explanation = stringResource(R.string.clear_recent_searches_text),
            confirmLabel = stringResource(R.string.clear_recent_searches),
            dismissLabel = cancel(),
            onConfirm = { onEvent(SettingsEvent.ClearRecentSearches) },
            onDismiss = { picker = null },
        )

        else -> Unit
    }
}

package com.afsh.messages.ui.settings

import com.afsh.messages.helpers.CalendarSystem
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.afsh.commons.helpers.FONT_SIZE_EXTRA_LARGE
import com.afsh.commons.helpers.FONT_SIZE_LARGE
import com.afsh.commons.helpers.FONT_SIZE_SMALL
import com.afsh.messages.R
import com.afsh.messages.helpers.AppIcon
import com.afsh.messages.helpers.LOCK_SCREEN_SENDER
import com.afsh.messages.helpers.LOCK_SCREEN_SENDER_MESSAGE
import com.afsh.messages.helpers.SwipeAction

/** The Settings pages, each reached from the overview (24) by a row of the same name (R5-35). */
enum class SettingsPage(@StringRes val title: Int, @StringRes val subtitle: Int?) {
    OVERVIEW(com.afsh.commons.R.string.settings, null),
    APPEARANCE(R.string.settings_appearance, null),
    WRITING(R.string.settings_writing, null),
    NOTIFICATIONS(com.afsh.commons.R.string.notifications, null),
    INTERACTIONS(R.string.settings_interactions, null),
    // Hosted by SettingsController through BlockRulesController, not by SettingsScreen.
    FILTER_RULES(R.string.spam_rules, null),
    BLOCK_PHRASES(R.string.blocked_phrases, null),
    PRIVACY(R.string.settings_privacy, null),
    BACKUP(R.string.settings_backup, null),
    EXPORT(R.string.export_messages, R.string.export_subtitle),
    IMPORT_REVIEW(R.string.restore_backup, R.string.restore_backup_subtitle),
    ABOUT(R.string.about_app, null),
}

/** 25's theme cards. */
enum class ThemeChoice(@StringRes val label: Int) {
    SYSTEM(R.string.theme_system),
    DARK(R.string.theme_dark),
    LIGHT(R.string.theme_light),
}

@StringRes
internal fun fontSizeLabel(size: Int) = when (size) {
    FONT_SIZE_SMALL -> com.afsh.commons.R.string.small
    FONT_SIZE_LARGE -> com.afsh.commons.R.string.large
    FONT_SIZE_EXTRA_LARGE -> com.afsh.commons.R.string.extra_large
    else -> com.afsh.commons.R.string.medium
}

@StringRes
internal fun fontSizeDescription(size: Int) = when (size) {
    FONT_SIZE_SMALL -> R.string.text_size_small_desc
    FONT_SIZE_LARGE -> R.string.text_size_large_desc
    FONT_SIZE_EXTRA_LARGE -> R.string.text_size_extra_large_desc
    else -> R.string.text_size_medium_desc
}

@StringRes
internal fun lockScreenLabel(visibility: Int) = when (visibility) {
    LOCK_SCREEN_SENDER_MESSAGE -> R.string.sender_and_message
    LOCK_SCREEN_SENDER -> R.string.sender_only
    else -> com.afsh.commons.R.string.nothing
}

@StringRes
internal fun calendarLabel(calendar: CalendarSystem) = when (calendar) {
    CalendarSystem.GREGORIAN -> R.string.calendar_gregorian
    CalendarSystem.PERSIAN -> R.string.calendar_persian
}

/** A backup opened for 31, before anything is written. */
@Immutable
data class ImportReview(
    val fileName: String,
    val conversations: Int,
    val sms: Int,
    val mms: Int,
    val restoreSms: Boolean,
    val restoreMms: Boolean,
) {
    val messages get() = sms + mms
}

/** Everything the Settings pages show. [useEnglish] is null where the toggle does not apply. */
@Immutable
data class SettingsUiState(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val appIcon: AppIcon = AppIcon.DEFAULT,
    val fontSize: Int = FONT_SIZE_SMALL,
    val language: String = "",
    val languagePicker: Boolean = false,
    val useEnglish: Boolean? = null,
    val dateFormat: String = "",
    val calendar: CalendarSystem = CalendarSystem.GREGORIAN,
    val use24Hour: Boolean = false,
    val inboxUnreadCount: Boolean = false,
    val sendOnEnter: Boolean = false,
    val characterCounter: Boolean = false,
    val simpleCharacters: Boolean = false,
    val deliveryReports: Boolean = false,
    val longAsMms: Boolean = false,
    val groupAsMms: Boolean = false,
    val mmsLimit: Long = 0,
    val alertsEnabled: Boolean = true,
    val lockScreen: Int = 0,
    val swipeLeft: SwipeAction = SwipeAction.NONE,
    val swipeRight: SwipeAction = SwipeAction.NONE,
    val archiveAvailable: Boolean = true,
    val keepArchived: Boolean = false,
    val appLock: Boolean = false,
    val useRecycleBin: Boolean = false,
    val recycleBinMessages: Int = 0,
    val recentSearches: Int = 0,
    val exportSms: Boolean = true,
    val exportMms: Boolean = true,
    val exportName: String = "",
    val review: ImportReview? = null,
    val busy: Boolean = false,
    val version: String = "",
    val undoSendSeconds: Int = 0,
    val quickReplies: Int = 0,
    val deleteOldCodes: Boolean = false,
    /** Set while turning that on would clear codes at once: how many, for the person to agree to. */
    val oldCodes: Int = 0,
    val weeklyBackup: Boolean = false,
    /** When the last weekly backup was written, already worded; empty before the first. */
    val lastBackup: String = "",
)

/** Everything the Settings pages can ask their activity to do. */
sealed interface SettingsEvent {
    data class Open(val page: SettingsPage) : SettingsEvent
    data class SetTheme(val theme: ThemeChoice) : SettingsEvent
    data class SetAppIcon(val icon: AppIcon) : SettingsEvent
    data class SetFontSize(val size: Int) : SettingsEvent
    data object ChangeLanguage : SettingsEvent
    data class SetUseEnglish(val enabled: Boolean) : SettingsEvent
    data class SetDateFormat(val format: String) : SettingsEvent
    data class SetCalendar(val calendar: CalendarSystem) : SettingsEvent
    data class SetUse24Hour(val enabled: Boolean) : SettingsEvent
    data class SetInboxUnreadCount(val enabled: Boolean) : SettingsEvent
    data class SetSendOnEnter(val enabled: Boolean) : SettingsEvent
    data class SetCharacterCounter(val enabled: Boolean) : SettingsEvent
    data class SetSimpleCharacters(val enabled: Boolean) : SettingsEvent
    data class SetDeliveryReports(val enabled: Boolean) : SettingsEvent
    data class SetLongAsMms(val enabled: Boolean) : SettingsEvent
    data class SetGroupAsMms(val enabled: Boolean) : SettingsEvent
    data class SetMmsLimit(val bytes: Long) : SettingsEvent
    data object OpenAlertSettings : SettingsEvent
    data object OpenSoundSettings : SettingsEvent
    data class SetLockScreen(val visibility: Int) : SettingsEvent
    data class SetSwipe(val towardsRight: Boolean, val action: SwipeAction) : SettingsEvent
    data class SetKeepArchived(val enabled: Boolean) : SettingsEvent
    data object ToggleAppLock : SettingsEvent
    data class SetUseRecycleBin(val enabled: Boolean) : SettingsEvent
    data object EmptyRecycleBin : SettingsEvent
    data object ClearRecentSearches : SettingsEvent
    data class SetExportSms(val enabled: Boolean) : SettingsEvent
    data class SetExportMms(val enabled: Boolean) : SettingsEvent
    data class SetExportName(val name: String) : SettingsEvent
    data object CreateBackup : SettingsEvent
    data class SetUndoSend(val seconds: Int) : SettingsEvent
    data object EditQuickReplies : SettingsEvent
    /** Asks first when there are old codes to clear. */
    data class SetDeleteOldCodes(val enabled: Boolean) : SettingsEvent
    data object ConfirmDeleteOldCodes : SettingsEvent
    data object KeepOldCodes : SettingsEvent
    data object OpenLockedChats : SettingsEvent
    data class SetWeeklyBackup(val enabled: Boolean) : SettingsEvent
    data object ChooseBackup : SettingsEvent
    data class SetRestoreSms(val enabled: Boolean) : SettingsEvent
    data class SetRestoreMms(val enabled: Boolean) : SettingsEvent
    data object Restore : SettingsEvent
    data object OpenHelp : SettingsEvent
    data object CheckForUpdates : SettingsEvent
}

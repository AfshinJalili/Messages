package com.afsh.messages.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.DestinationCard
import com.afsh.messages.ui.components.InfoPanel
import com.afsh.messages.ui.components.ListGroup
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SwitchSetting
import com.afsh.messages.ui.components.TextFieldSlab

/** 29 · Settings / backup and restore. */
@Composable
internal fun BackupPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md), modifier = Modifier.padding(top = Afsh.spacing.xs)) {
        DestinationCard(
            icon = AfshIcon.Download,
            label = stringResource(R.string.export_messages),
            description = stringResource(R.string.export_messages_detail),
            onClick = { if (!state.busy) onEvent(SettingsEvent.Open(SettingsPage.EXPORT)) },
        )
        DestinationCard(
            icon = AfshIcon.Upload,
            label = stringResource(R.string.import_messages),
            description = stringResource(R.string.import_messages_detail),
            onClick = { if (!state.busy) onEvent(SettingsEvent.ChooseBackup) },
        )
        ListGroup {
            SwitchSetting(
                stringResource(R.string.weekly_backup),
                checked = state.weeklyBackup,
                onCheckedChange = { onEvent(SettingsEvent.SetWeeklyBackup(it)) },
                value = if (state.weeklyBackup && state.lastBackup.isNotEmpty()) {
                    stringResource(R.string.last_backup, state.lastBackup)
                } else {
                    stringResource(R.string.weekly_backup_text)
                },
                enabled = !state.busy,
            )
        }
        InfoPanel(
            title = stringResource(R.string.keep_backup_private),
            body = stringResource(R.string.keep_backup_private_text),
            prominent = true,
        )
    }
}

/** 30 · Export / options: what goes into the file, its name, then the system's save dialog. */
@Composable
internal fun ExportPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    ListGroup {
        SwitchSetting(
            stringResource(R.string.export_sms),
            checked = state.exportSms,
            onCheckedChange = { onEvent(SettingsEvent.SetExportSms(it)) },
            enabled = !state.busy,
        )
        SwitchSetting(
            stringResource(R.string.export_mms),
            checked = state.exportMms,
            onCheckedChange = { onEvent(SettingsEvent.SetExportMms(it)) },
            value = stringResource(R.string.export_mms_detail),
            enabled = !state.busy,
        )
    }
    SectionHeading(stringResource(R.string.file_name))
    TextFieldSlab(
        value = state.exportName,
        onValueChange = { if (!state.busy) onEvent(SettingsEvent.SetExportName(it)) },
        accessibilityLabel = stringResource(R.string.file_name),
    )
    Text(
        stringResource(R.string.export_destination),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = Afsh.spacing.sm),
    )
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = Afsh.spacing.sm))
    AfshButton(
        stringResource(R.string.create_backup),
        onClick = { onEvent(SettingsEvent.CreateBackup) },
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.busy && (state.exportSms || state.exportMms) && state.exportName.isNotBlank(),
    )
}

/** 31 · Import / review backup: what the file holds, what to restore, then restore. */
@Composable
internal fun ImportReviewPage(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit) {
    val review = state.review ?: return
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = Afsh.spacing.xs, bottom = Afsh.spacing.sm)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainer)
            .padding(Afsh.spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
    ) {
        ContentText(review.fileName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = colors.onSurface)
        Text(
            stringResource(
                R.string.detail_pair,
                pluralStringResource(R.plurals.backup_conversations, review.conversations, String.format(locale, "%,d", review.conversations)),
                pluralStringResource(R.plurals.backup_messages, review.messages, String.format(locale, "%,d", review.messages)),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
    SectionHeading(stringResource(R.string.settings_review))
    ListGroup {
        SwitchSetting(
            stringResource(R.string.import_sms),
            checked = review.restoreSms,
            onCheckedChange = { onEvent(SettingsEvent.SetRestoreSms(it)) },
            value = pluralStringResource(R.plurals.backup_messages, review.sms, String.format(locale, "%,d", review.sms)),
            enabled = !state.busy && review.sms > 0,
        )
        SwitchSetting(
            stringResource(R.string.import_mms),
            checked = review.restoreMms,
            onCheckedChange = { onEvent(SettingsEvent.SetRestoreMms(it)) },
            value = pluralStringResource(R.plurals.backup_messages, review.mms, String.format(locale, "%,d", review.mms)),
            enabled = !state.busy && review.mms > 0,
        )
    }
    InfoPanel(
        title = stringResource(R.string.nothing_is_removed),
        body = stringResource(R.string.nothing_is_removed_text),
        modifier = Modifier.padding(vertical = Afsh.spacing.md),
        prominent = true,
    )
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = Afsh.spacing.md))
    AfshButton(
        stringResource(R.string.restore_messages),
        onClick = { onEvent(SettingsEvent.Restore) },
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.busy && (review.restoreSms || review.restoreMms),
    )
}

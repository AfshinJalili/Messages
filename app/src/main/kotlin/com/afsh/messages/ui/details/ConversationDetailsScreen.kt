package com.afsh.messages.ui.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.SenderStanding
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.Avatar
import com.afsh.messages.ui.components.ActionPill
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.Choice
import com.afsh.messages.ui.components.ChoiceDialog
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.GroupPosition
import com.afsh.messages.ui.components.GroupedItem
import com.afsh.messages.ui.components.ListGroup
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.PageCanvas
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.RadioSetting
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SwitchSetting
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.spam.label
import com.afsh.messages.ui.thread.NumberOption
import com.afsh.messages.ui.withLabelDirection

private val MemberAvatarSize = 40.dp
private val IdentityAvatarSize = 72.dp

/** One person in the conversation. */
@Immutable
data class Member(val name: String, val number: String, val photoUri: String)

/** A SIM to send from; [subscriptionId] 0 is "use the phone's default". */
@Immutable
data class SimChoice(val subscriptionId: Int, val label: String)

@Immutable
data class ConversationDetailsUiState(
    val title: String = "",
    val photoUri: String = "",
    val members: List<Member> = emptyList(),
    val isGroup: Boolean = false,
    val canDial: Boolean = false,
    /** People can be added: never to a letter short code, which cannot receive replies. */
    val canAddPeople: Boolean = false,
    val muted: Boolean = false,
    val customNotifications: Boolean = false,
    val sims: List<SimChoice> = emptyList(),
    val sim: Int = 0,
    /** The contact's numbers when it has more than one, and which of them a new message goes to (null asks). */
    val numbers: List<NumberOption> = emptyList(),
    val defaultNumber: String? = null,
    /** Where the sender's messages go and whether Android blocks them; null until read. */
    val spam: SenderStanding? = null,
    val loading: Boolean = true,
)

sealed interface DetailsEvent {
    data object Back : DetailsEvent
    data object Call : DetailsEvent
    data object Search : DetailsEvent
    data object ToggleMute : DetailsEvent
    data class OpenContact(val member: Member) : DetailsEvent
    data object Rename : DetailsEvent
    data class SetCustomNotifications(val enabled: Boolean) : DetailsEvent
    data object OpenNotificationSettings : DetailsEvent
    data class SetSim(val subscriptionId: Int) : DetailsEvent
    data object SpamAndBlocking : DetailsEvent
    /** The number new messages to this contact go to; null asks every time. */
    data class SetDefaultNumber(val number: String?) : DetailsEvent
    /** Opens the conversation with Manage people, the one place people are added. */
    data object AddPeople : DetailsEvent
}

/**
 * 09 · Conversation / details, an action hub on the grouped canvas: who it is, a row of quick actions (pills with
 * their labels below), then this conversation's settings and the sender's spam and blocking, each group a stack of
 * cards. The app bar is [PageScaffold]'s stock Material 3 top app bar (pinned scroll).
 */
@Composable
fun ConversationDetailsScreen(
    state: ConversationDetailsUiState,
    onEvent: (DetailsEvent) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState? = null,
) {
    var choosingSim by rememberSaveable { mutableStateOf(false) }
    PageScaffold(
        title = stringResource(R.string.conversation_details),
        snackbarHostState = snackbarHostState,
        onBack = { onEvent(DetailsEvent.Back) },
        canvas = PageCanvas.GROUPED,
        modifier = modifier,
    ) {
        if (state.loading) return@PageScaffold
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.lg),
        ) {
            val single = state.members.singleOrNull()
            Identity(state, single, onOpenContact = { onEvent(DetailsEvent.OpenContact(it)) })
            QuickActions(state, single, onEvent)
            ListGroup {
                NavigationSetting(
                    stringResource(R.string.conversation_name),
                    onClick = { onEvent(DetailsEvent.Rename) },
                    value = state.title,
                )
                SwitchSetting(
                    stringResource(R.string.custom_notifications),
                    checked = state.customNotifications,
                    onCheckedChange = { onEvent(DetailsEvent.SetCustomNotifications(it)) },
                    value = stringResource(if (state.customNotifications) R.string.custom_notifications_on else R.string.custom_notifications_off),
                )
                if (state.customNotifications) {
                    NavigationSetting(
                        stringResource(R.string.sound_and_vibration),
                        onClick = { onEvent(DetailsEvent.OpenNotificationSettings) },
                        value = stringResource(R.string.sound_and_vibration_value),
                    )
                }
                if (state.sims.size > 1) {
                    NavigationSetting(
                        stringResource(R.string.sim),
                        onClick = { choosingSim = true },
                        value = state.sims.firstOrNull { it.subscriptionId == state.sim }?.label
                            ?: stringResource(R.string.sim_default),
                    )
                }
                if (state.canAddPeople) {
                    NavigationSetting(
                        stringResource(R.string.add_people),
                        onClick = { onEvent(DetailsEvent.AddPeople) },
                        value = stringResource(R.string.add_people_detail),
                    )
                }
            }
            if (state.numbers.size > 1) DefaultNumber(state, onEvent)
            state.spam?.let { spam ->
                // The sheet owns the sender's rules; this row only says where they stand, in words and, when Android
                // blocks the sender, in the error colour too.
                val filter = spam.filter?.let { stringResource(it.label) }
                val blocked = stringResource(R.string.sender_blocked_on_phone).takeIf { spam.blockedOnPhone }
                ListGroup {
                    NavigationSetting(
                        stringResource(R.string.filter_rules),
                        onClick = { onEvent(DetailsEvent.SpamAndBlocking) },
                        value = listOfNotNull(filter, blocked).joinToString(" · ").ifEmpty { null },
                        destructive = spam.blockedOnPhone,
                    )
                }
            }
            if (state.isGroup) {
                Column {
                    SectionHeading(stringResource(R.string.people))
                    state.members.forEachIndexed { index, member ->
                        GroupedItem(GroupPosition.of(index, state.members.size)) {
                            MemberRow(member) { onEvent(DetailsEvent.OpenContact(member)) }
                        }
                    }
                }
            }
        }
    }
    if (choosingSim) {
        ChoiceDialog(
            title = stringResource(R.string.sim),
            choices = listOf(Choice(0, stringResource(R.string.sim_default))) + state.sims.map { Choice(it.subscriptionId, it.label) },
            selected = state.sim,
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            onChoose = {
                choosingSim = false
                onEvent(DetailsEvent.SetSim(it))
            },
            onDismiss = { choosingSim = false },
        )
    }
}

/** Every number of the contact, and the one a new message goes to. This conversation stays on its own number. */
@Composable
private fun DefaultNumber(state: ConversationDetailsUiState, onEvent: (DetailsEvent) -> Unit) {
    Column {
        SectionHeading(stringResource(R.string.default_number))
        ListGroup(Modifier.selectableGroup()) {
            RadioSetting(
                stringResource(R.string.no_default_number),
                selected = state.defaultNumber == null,
                onClick = { onEvent(DetailsEvent.SetDefaultNumber(null)) },
            )
            state.numbers.forEach { option ->
                RadioSetting(
                    option.label,
                    selected = option.number == state.defaultNumber,
                    onClick = { onEvent(DetailsEvent.SetDefaultNumber(option.number)) },
                    value = ltr(option.number),
                )
            }
        }
        Text(
            stringResource(R.string.default_number_text),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(Afsh.spacing.xs),
        )
    }
}

/** Who the conversation is with, centred on the canvas: the photo or initials, the name, and its number or size. */
@Composable
private fun Identity(state: ConversationDetailsUiState, single: Member?, onOpenContact: (Member) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val detail = when {
        state.isGroup -> pluralStringResource(R.plurals.people_count, state.members.size, state.members.size)
        single != null && single.number != state.title -> ltr(single.number)
        else -> ""
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (single != null) {
                    Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.open_contact)) { onOpenContact(single) }
                } else {
                    Modifier
                },
            )
            .padding(vertical = Afsh.spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
    ) {
        Avatar(state.title, state.photoUri, state.isGroup, size = IdentityAvatarSize)
        ContentText(
            state.title,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodyMedium.withLabelDirection(detail, LocalLayoutDirection.current), color = colors.onSurfaceVariant)
        }
    }
}

/** Call when the number takes calls, Contact for one person, Search, and Mute or Unmute: three or four pills. */
@Composable
private fun QuickActions(state: ConversationDetailsUiState, single: Member?, onEvent: (DetailsEvent) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
        val pill = Modifier.weight(1f)
        if (state.canDial) {
            ActionPill(AfshIcon.Call, stringResource(com.afsh.commons.R.string.call), { onEvent(DetailsEvent.Call) }, pill)
        }
        if (single != null) {
            ActionPill(AfshIcon.Person, stringResource(R.string.contact), { onEvent(DetailsEvent.OpenContact(single)) }, pill)
        }
        ActionPill(AfshIcon.Search, stringResource(com.afsh.commons.R.string.search), { onEvent(DetailsEvent.Search) }, pill)
        ActionPill(
            if (state.muted) AfshIcon.Notifications else AfshIcon.NotificationsOff,
            stringResource(if (state.muted) R.string.unmute else R.string.mute),
            { onEvent(DetailsEvent.ToggleMute) },
            pill,
        )
    }
}

@Composable
private fun MemberRow(member: Member, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) {
        Avatar(member.name, member.photoUri, isGroup = false, size = MemberAvatarSize)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xxs)) {
            ContentText(member.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (member.number != member.name) {
                Text(ltr(member.number), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

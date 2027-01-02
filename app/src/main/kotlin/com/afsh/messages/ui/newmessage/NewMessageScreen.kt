package com.afsh.messages.ui.newmessage

import android.telephony.PhoneNumberUtils
import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.afsh.commons.extensions.isSameNumber
import com.afsh.messages.helpers.SearchQuery
import com.afsh.messages.R
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.Avatar
import com.afsh.messages.ui.isolate
import com.afsh.messages.ui.ltr
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.AttentionNotice
import com.afsh.messages.ui.components.ContentText
import com.afsh.messages.ui.components.CountBadge
import com.afsh.messages.ui.components.DisabledComposer
import com.afsh.messages.ui.components.GroupPosition
import com.afsh.messages.ui.components.GroupedItem
import com.afsh.messages.ui.components.InfoPanel
import com.afsh.messages.ui.components.ListRowTokens
import com.afsh.messages.ui.components.PageCanvas
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.PickerOption
import com.afsh.messages.ui.components.ScreenStack
import com.afsh.messages.ui.components.SearchField
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.SettingsBottomSheetPicker
import com.afsh.messages.ui.components.TextFieldSlab
import com.afsh.messages.ui.components.UpAction
import com.afsh.messages.ui.components.fadingScrollEdges

private val RowAvatarSize = 44.dp
private val ChipRemoveSize = 15.dp
private val ChipMinHeight = 48.dp
private const val MIN_TYPED_LENGTH = 3
private const val NUMBER_SEPARATORS = "+-(). "

/** The index heading of contacts whose name starts with no letter. */
private const val NO_LETTER = "#"

/** One of a person's numbers: "+98 912 555 0100" labelled "Mobile". */
@Immutable
data class PhoneChoice(val number: String, val label: String)

@Immutable
data class Person(
    val name: String,
    val photoUri: String,
    val phones: List<PhoneChoice>,
    /** The one of [phones] chosen as the contact's default, which is written to without asking. */
    val defaultNumber: String? = null,
)

/** [contacts] is null while they load; [canReadContacts] is false until the permission is granted. */
@Immutable
data class NewMessageUiState(
    val suggested: List<Person> = emptyList(),
    val contacts: List<Person>? = null,
    val canReadContacts: Boolean = true,
)

/** Someone to write to: the number the thread uses and the name it shows. */
@Immutable
data class Recipient(val number: String, val name: String)

sealed interface NewMessageEvent {
    data object Close : NewMessageEvent
    data class Write(val recipients: List<Recipient>) : NewMessageEvent
    data object AllowContacts : NewMessageEvent
}

private enum class Mode { PICK, GROUP, INVALID }

/**
 * 05 · New message / recipients, 16 · New group / people and 42 · Recipient / invalid number, as
 * one flow: pick a person or type a number; Start a group collects people first; a number that
 * cannot take an SMS stops at 42 instead of opening an empty thread.
 */
@Composable
fun NewMessageScreen(state: NewMessageUiState, onEvent: (NewMessageEvent) -> Unit, modifier: Modifier = Modifier) {
    var mode by rememberSaveable { mutableStateOf(Mode.PICK) }
    // Where Edit number on 42 goes back to.
    var typedFrom by rememberSaveable { mutableStateOf(Mode.PICK) }
    var query by rememberSaveable { mutableStateOf("") }
    val chosen = rememberSaveable(saver = recipientListSaver()) { mutableStateListOf() }
    var choosingNumber by remember { mutableStateOf<Person?>(null) }

    fun pick(recipient: Recipient) {
        if (mode == Mode.GROUP) {
            if (chosen.none { it.number.isSameNumber(recipient.number) }) chosen += recipient
            query = ""
        } else {
            onEvent(NewMessageEvent.Write(listOf(recipient)))
        }
    }

    fun pick(person: Person) {
        val number = person.phones.singleOrNull()?.number ?: person.defaultNumber
        if (number != null) {
            pick(Recipient(number, person.name))
        } else if (person.phones.isNotEmpty()) {
            choosingNumber = person
        }
    }

    fun submitTyped() {
        val number = query.trim()
        // A name being searched for is not a recipient to check.
        if (!number.looksLikeAddress()) return
        if (isWritableAddress(number)) {
            pick(Recipient(number, number))
        } else {
            typedFrom = mode
            mode = Mode.INVALID
        }
    }

    val depth = when (mode) {
        Mode.PICK -> 1
        Mode.GROUP -> 2
        Mode.INVALID -> if (typedFrom == Mode.GROUP) 3 else 2
    }
    val previous = when (mode) {
        Mode.PICK -> null
        Mode.GROUP -> Mode.PICK
        Mode.INVALID -> typedFrom
    }
    ScreenStack(
        screen = mode,
        depth = depth,
        previous = previous,
        onPop = when (mode) {
            Mode.PICK -> null
            Mode.GROUP -> ({ mode = Mode.PICK })
            Mode.INVALID -> ({ mode = typedFrom })
        },
        modifier = modifier,
    ) { current ->
        when (current) {
            Mode.PICK -> PickPage(state, query, { query = it }, ::pick, ::submitTyped, onStartGroup = { mode = Mode.GROUP }, onEvent, Modifier)
            Mode.GROUP -> GroupPage(
                state = state,
                query = query,
                onQuery = { query = it },
                chosen = chosen,
                onPick = ::pick,
                onSubmitTyped = ::submitTyped,
                onBack = { mode = Mode.PICK },
                onContinue = { onEvent(NewMessageEvent.Write(chosen.toList())) },
                modifier = Modifier,
            )
            Mode.INVALID -> InvalidNumberPage(query, { query = it }, onEdit = { mode = typedFrom }, Modifier)
        }
    }
    choosingNumber?.let { person ->
        SettingsBottomSheetPicker(
            title = person.name,
            options = person.phones.map { PickerOption(it.number, it.number, it.label) },
            selected = null,
            onSelect = { number -> pick(Recipient(number, person.name)) },
            onDismiss = { choosingNumber = null },
        )
    }
}

@Composable
private fun PickPage(
    state: NewMessageUiState,
    query: String,
    onQuery: (String) -> Unit,
    onPick: (Person) -> Unit,
    onSubmitTyped: () -> Unit,
    onStartGroup: () -> Unit,
    onEvent: (NewMessageEvent) -> Unit,
    modifier: Modifier,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val filteredContacts = rememberFilteredContacts(state.contacts, query, emptyList())
    PageScaffold(
        title = stringResource(R.string.new_message),
        subtitle = stringResource(R.string.new_message_subtitle),
        onBack = { onEvent(NewMessageEvent.Close) },
        upAction = UpAction.CLOSE,
        canvas = PageCanvas.GROUPED,
        bottomBar = { WaitingComposer() },
        modifier = modifier,
    ) {
        LazyColumn(contentPadding = PageContentPadding) {
            item(key = "search") {
                SearchField(
                    query = query,
                    onQuery = onQuery,
                    hint = stringResource(R.string.name_or_phone_number),
                    modifier = Modifier
                        .padding(bottom = Afsh.spacing.xs)
                        .focusRequester(focus),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onSubmitTyped() }),
                )
            }
            typedNumberRow(query, R.string.write_to, onSubmitTyped)
            if (query.isBlank()) {
                if (state.suggested.isNotEmpty()) {
                    item(key = "suggested") { SectionHeading(stringResource(R.string.suggested)) }
                    groupedPeople(state.suggested, keyPrefix = "s", onPick = onPick)
                }
                item(key = "group") {
                    GroupedItem(GroupPosition.ONLY, Modifier.padding(top = Afsh.spacing.md)) { StartGroupRow(onStartGroup) }
                }
            }
            contactRows(state, query, filteredContacts, onPick = onPick, onEvent = onEvent)
        }
    }
}

@Composable
private fun GroupPage(
    state: NewMessageUiState,
    query: String,
    onQuery: (String) -> Unit,
    chosen: SnapshotStateList<Recipient>,
    onPick: (Person) -> Unit,
    onSubmitTyped: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier,
) {
    PageScaffold(
        title = stringResource(R.string.new_group),
        subtitle = stringResource(R.string.new_group_subtitle),
        onBack = onBack,
        canvas = PageCanvas.GROUPED,
        bottomBar = {
            Box(
                Modifier
                    .background(PageCanvas.GROUPED.color)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = Afsh.spacing.xl, vertical = Afsh.spacing.md),
            ) {
                AfshButton(
                    pluralStringResource(R.plurals.continue_with_people, chosen.size, chosen.size),
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = chosen.size >= 2,
                )
            }
        },
        modifier = modifier,
    ) {
        PeoplePicker(
            state = state,
            query = query,
            onQuery = onQuery,
            chosen = chosen,
            onRemove = { chosen.remove(it) },
            onPick = onPick,
            onSubmitTyped = onSubmitTyped,
        )
    }
}

/**
 * Picking people for a conversation: a chip for each one chosen, the search field, "Add 0912…" once the query is a
 * number, and the matching contacts. 16 · New group and the conversation's Manage people both draw it, so the two
 * never drift. [canRemove] keeps a chip without its remove button.
 */
@Composable
fun PeoplePicker(
    state: NewMessageUiState,
    query: String,
    onQuery: (String) -> Unit,
    chosen: List<Recipient>,
    onRemove: (Recipient) -> Unit,
    onPick: (Person) -> Unit,
    onSubmitTyped: () -> Unit,
    modifier: Modifier = Modifier,
    canRemove: (Recipient) -> Boolean = { true },
    onAllowContacts: () -> Unit = {},
    fieldModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PageContentPadding,
) {
    val filteredContacts = rememberFilteredContacts(state.contacts, query, chosen)
    LazyColumn(modifier, contentPadding = contentPadding) {
        if (chosen.isNotEmpty()) {
            item(key = "chosen") {
                val railScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Afsh.spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                ) {
                    CountBadge(chosen.size)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fadingScrollEdges(railScroll)
                            .horizontalScroll(railScroll),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
                    ) {
                        chosen.forEach { recipient ->
                            ChosenChip(recipient, if (canRemove(recipient)) ({ onRemove(recipient) }) else null)
                        }
                    }
                }
            }
        }
        item(key = "search") {
            SearchField(
                query = query,
                onQuery = onQuery,
                hint = stringResource(R.string.add_someone_else),
                modifier = fieldModifier.padding(bottom = Afsh.spacing.xs),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmitTyped() }),
            )
        }
        typedNumberRow(query, R.string.add_number, onSubmitTyped)
        contactRows(
            state,
            query,
            filteredContacts,
            onPick = onPick,
            onEvent = { if (it == NewMessageEvent.AllowContacts) onAllowContacts() },
        )
    }
}

@Composable
private fun InvalidNumberPage(number: String, onNumber: (String) -> Unit, onEdit: () -> Unit, modifier: Modifier) {
    PageScaffold(
        title = stringResource(R.string.check_the_number),
        subtitle = stringResource(R.string.check_the_number_subtitle),
        onBack = onEdit,
        canvas = PageCanvas.GROUPED,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            AttentionNotice(
                title = stringResource(R.string.enter_a_valid_number),
                detail = stringResource(R.string.enter_a_valid_number_text),
                icon = AfshIcon.Warning,
            )
            TextFieldSlab(
                value = number,
                onValueChange = onNumber,
                label = stringResource(R.string.phone_number),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                isError = true,
            )
            AfshButton(stringResource(R.string.edit_number), onClick = onEdit, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** "Write to 0912…" once the query could be a number. */
private fun LazyListScope.typedNumberRow(query: String, label: Int, onSubmit: () -> Unit) {
    val typed = query.trim()
    if (!typed.looksLikeAddress()) return
    item(key = "typed") {
        val colors = MaterialTheme.colorScheme
        GroupedItem(GroupPosition.ONLY, Modifier.padding(vertical = Afsh.spacing.xs)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ListRowTokens.MinHeight)
                    .clickable(role = Role.Button, onClick = onSubmit)
                    .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
            ) {
                Icon(AfshIcon.Send.painter(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(ListRowTokens.IconSize))
                Text(stringResource(label, ltr(typed)), style = MaterialTheme.typography.titleMedium, color = colors.primary)
            }
        }
    }
}

@Composable
private fun rememberFilteredContacts(
    contacts: List<Person>?,
    query: String,
    excluded: List<Recipient>,
): List<Person> = remember(contacts, query, excluded) {
    if (contacts == null) {
        emptyList()
    } else {
        val wanted = SearchQuery(query)
        contacts.filter { person ->
            val notExcluded = person.phones.none { phone -> excluded.any { it.number.isSameNumber(phone.number) } }
            notExcluded && person.matches(wanted)
        }.sortedBy { wanted.ranges(it.name).firstOrNull()?.first != 0 }
    }
}

/** All contacts, or those matching [query]; with no permission, the way to grant it. */
private fun LazyListScope.contactRows(
    state: NewMessageUiState,
    query: String,
    shown: List<Person>,
    onPick: (Person) -> Unit,
    onEvent: (NewMessageEvent) -> Unit,
) {
    if (!state.canReadContacts) {
        item(key = "permission") {
            Column(Modifier.padding(top = Afsh.spacing.md), verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md)) {
                InfoPanel(
                    title = stringResource(R.string.contacts_access_title),
                    body = stringResource(R.string.contacts_access_text),
                )
                AfshButton(
                    stringResource(R.string.allow_contacts),
                    onClick = { onEvent(NewMessageEvent.AllowContacts) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        return
    }
    if (state.contacts == null) {
        item(key = "loading") {
            Box(Modifier.fillMaxWidth().padding(Afsh.spacing.xxl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        return
    }
    if (shown.isEmpty() && query.isNotBlank() && query.none { it.isDigit() }) {
        item(key = "none") {
            Text(
                stringResource(R.string.no_contacts_match),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Afsh.spacing.xs, vertical = Afsh.spacing.lg),
            )
        }
    }
    if (query.isBlank()) {
        // The whole address book reads as an index: a letter heading above each run of cards.
        contactSections(shown).forEach { section ->
            item(key = "letter-" + section.letter, contentType = "letter") { SectionHeading(section.letter) }
            groupedPeople(section.people, keyPrefix = "c", onPick = onPick)
        }
    } else {
        // Matches keep their best-first order, so they stay one group.
        if (shown.isNotEmpty()) item(key = "matches-gap") { Spacer(Modifier.height(Afsh.spacing.sm)) }
        groupedPeople(shown, keyPrefix = "c", onPick = onPick)
    }
}

/** [people] as one group of cards, each row tapping through to [onPick]. */
private fun LazyListScope.groupedPeople(people: List<Person>, keyPrefix: String, onPick: (Person) -> Unit) {
    itemsIndexed(
        people,
        key = { index, person -> "$keyPrefix$index:${person.key}" },
        contentType = { _, _ -> "person" },
    ) { index, person ->
        GroupedItem(GroupPosition.of(index, people.size)) { PersonRow(person) { onPick(person) } }
    }
}

/** A run of contacts under one index letter. */
@Immutable
internal data class ContactSection(val letter: String, val people: List<Person>)

/**
 * The index of 05's contact list: contacts under the first letter of their name, in any script (A, B, … or آ, ب, …),
 * and names that start with no letter under "#". Sections follow the order the contacts arrive in, which is the
 * address book's own sort, so a letter never appears twice.
 */
internal fun contactSections(people: List<Person>): List<ContactSection> =
    people.groupBy { person -> person.name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercaseChar()?.toString() ?: NO_LETTER }
        .map { (letter, members) -> ContactSection(letter, members) }

@Composable
private fun PersonRow(person: Person, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val detail = when (person.phones.size) {
        0 -> ""
        1 -> person.phones.first().let { if (it.label.isEmpty()) ltr(it.number) else stringResource(R.string.detail_pair, isolate(it.label), ltr(it.number)) }
        else -> pluralStringResource(R.plurals.phone_numbers_count, person.phones.size, person.phones.size)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) {
        Avatar(person.name, person.photoUri, isGroup = false, size = RowAvatarSize)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs)) {
            ContentText(person.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun StartGroupRow(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ListRowTokens.MinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) {
        Icon(AfshIcon.People.painter(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(ListRowTokens.IconSize))
        Text(stringResource(R.string.start_a_group), style = MaterialTheme.typography.titleMedium, color = colors.primary)
    }
}

@Composable
private fun ChosenChip(recipient: Recipient, onRemove: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    val remove = stringResource(R.string.remove_person, recipient.name)
    Row(
        Modifier
            .clip(CircleShape)
            .background(colors.secondaryContainer)
            .heightIn(min = ChipMinHeight)
            .padding(start = Afsh.spacing.md, end = if (onRemove == null) Afsh.spacing.md else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContentText(
            recipient.name,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSecondaryContainer,
            maxLines = 1,
        )
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.semantics { contentDescription = remove }) {
                Icon(AfshIcon.Close.painter(), contentDescription = null, tint = colors.primary, modifier = Modifier.size(ChipRemoveSize))
            }
        }
    }
}

/** 05's composer before there is anyone to write to: there, but switched off. */
@Composable
private fun WaitingComposer() = DisabledComposer(
    stringResource(R.string.choose_recipient_first),
    Modifier
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
)

/** Typed text meant as an address rather than a name: it has digits or is an email. */
private fun String.looksLikeAddress() = length >= MIN_TYPED_LENGTH && (any { it.isDigit() } || contains('@'))

/**
 * Whether a typed address can take a message: an email (sent as MMS), or a dialable number of
 * digits and the usual separators with at least [MIN_TYPED_LENGTH] digits, so short codes pass and
 * letters, # and * stop at 42.
 */
internal fun isWritableAddress(address: String): Boolean {
    if (Patterns.EMAIL_ADDRESS.matcher(address).matches()) return true
    return address.all { it.isDigit() || it in NUMBER_SEPARATORS } &&
        address.count { it.isDigit() } >= MIN_TYPED_LENGTH &&
        PhoneNumberUtils.isWellFormedSmsAddress(address)
}

private val Person.key get() = name + phones.joinToString { it.number }

internal fun Person.matches(query: SearchQuery): Boolean =
    query.isBlank || query.matches(name) || phones.any { query.matchesNumber(it.number) }

private fun recipientListSaver() = listSaver<SnapshotStateList<Recipient>, String>(
    save = { list -> list.flatMap { listOf(it.number, it.name) } },
    restore = { saved -> mutableStateListOf(*saved.chunked(2).map { Recipient(it[0], it[1]) }.toTypedArray()) },
)

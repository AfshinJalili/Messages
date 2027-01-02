package com.afsh.messages.ui.schedule

import androidx.compose.foundation.layout.PaddingValues
import com.afsh.messages.helpers.ScheduleRepeat
import com.afsh.messages.ui.components.dateText
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.components.AfshIcon
import com.afsh.messages.ui.components.ContentDirection
import com.afsh.messages.ui.components.ContentText
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afsh.commons.extensions.getTimeFormat
import com.afsh.messages.R
import com.afsh.messages.ui.components.AfshButton
import com.afsh.messages.ui.components.AfshDatePicker
import com.afsh.messages.ui.components.AfshDatePickerDialog
import com.afsh.messages.ui.components.AfshDialog
import com.afsh.messages.ui.components.CalendarDateSaver
import com.afsh.messages.ui.components.DialogConfirm
import com.afsh.messages.ui.components.NavigationSetting
import com.afsh.messages.ui.components.PageContentPadding
import com.afsh.messages.ui.components.PageScaffold
import com.afsh.messages.ui.components.SectionHeading
import com.afsh.messages.ui.components.TextFieldSlab
import com.afsh.messages.ui.components.appCalendar
import com.afsh.messages.ui.components.appCalendarDate
import com.afsh.messages.ui.components.upcomingDayAndTime
import com.afsh.messages.ui.components.withAppCalendarDate
import java.util.Calendar

private val DateChipWidth = 74.dp
private val DateChipHeight = 48.dp
private const val CHOSEN_DAYS = 14
private const val SCHEDULE_FUTURE_YEARS = 10
private const val MILLIS_PER_MINUTE = 60_000L

/** Who it goes to, and on which SIM when the phone has two: "To Mina Farahani · SIM 1". */
data class ScheduleTarget(val text: String, val recipient: String)

/** The first full hour at least an hour from [now]: a sensible default send time. */
fun defaultSendTime(now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
    timeInMillis = now
    add(Calendar.HOUR_OF_DAY, 2)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/**
 * 12 · Schedule / send later: the message, then the date and time it goes. With no [target] text
 * (the composer was empty) the page only picks the time.
 */
@Composable
fun SendLaterScreen(
    target: ScheduleTarget,
    initial: Long,
    onBack: () -> Unit,
    onSchedule: (Long) -> Unit,
    modifier: Modifier = Modifier,
    now: () -> Long = System::currentTimeMillis,
    /** How often it goes again, or null to not ask. */
    repeat: ScheduleRepeat? = null,
    onRepeat: (ScheduleRepeat) -> Unit = {},
) {
    var millis by rememberSaveable { mutableLongStateOf(initial) }
    val future = millis > now()
    PageScaffold(
        title = stringResource(R.string.send_later),
        subtitle = stringResource(R.string.send_later_subtitle),
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            if (target.text.isNotEmpty()) {
                SectionHeading(stringResource(R.string.message_label))
                MessagePreview(target)
            }
            SectionHeading(stringResource(R.string.date_label))
            DateChoice(millis, now = now(), onChange = { millis = it })
            SectionHeading(stringResource(R.string.time_label))
            TimeChoice(millis, onChange = { millis = it })
            if (repeat != null) {
                SectionHeading(stringResource(R.string.repeat_label))
                RepeatChoice(repeat, onRepeat)
            }
            if (!future) {
                Text(
                    stringResource(R.string.must_pick_time_in_the_future),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            AfshButton(
                stringResource(if (target.text.isNotEmpty()) R.string.schedule_message else R.string.use_this_time),
                onClick = { onSchedule(millis) },
                modifier = Modifier.fillMaxWidth(),
                enabled = future,
            )
        }
    }
}

@Composable
private fun MessagePreview(target: ScheduleTarget) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        Column(
            Modifier.padding(Afsh.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            ContentText(target.text, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, direction = ContentDirection.Text)
            ContentText(target.recipient, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

/** The month, then the next two weeks as chips; Other date opens the calendar for anything later. */
@Composable
private fun DateChoice(millis: Long, now: Long, onChange: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    val days = remember(now / MILLIS_PER_MINUTE) {
        (0 until CHOSEN_DAYS).map { offset ->
            Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, offset)
            }
        }
    }
    val selectedIndex = days.indexOfFirst { it.sameDay(millis) }
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        Column(
            Modifier.padding(Afsh.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            Text(
                dateText(context, "LLLL yyyy", millis),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0))
            LazyRow(Modifier.selectableGroup(), state = listState, horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm)) {
                items(days, key = { it.timeInMillis / MILLIS_PER_MINUTE }) { day ->
                    DateChip(dateText(context, "EEE d", day.timeInMillis), selected = day.sameDay(millis)) {
                        onChange(withAppCalendarDate(context, millis, appCalendarDate(context, day.timeInMillis)))
                    }
                }
                item(key = "other") {
                    val other = selectedIndex < 0
                    DateChip(
                        if (other) dateText(context, "d MMM", millis) else stringResource(R.string.other_date),
                        selected = other,
                    ) { calendarOpen = true }
                }
            }
        }
    }
    if (calendarOpen) {
        val calendar = appCalendar(context)
        val today = remember(now / MILLIS_PER_MINUTE, calendar) { appCalendarDate(context, now) }
        val initialDate = remember(millis, calendar) { appCalendarDate(context, millis) }
        val yearRange = remember(today.year, initialDate.year) {
            today.year..(maxOf(today.year, initialDate.year) + SCHEDULE_FUTURE_YEARS)
        }
        var selected by rememberSaveable(stateSaver = CalendarDateSaver) {
            mutableStateOf(initialDate.takeIf { it >= today })
        }
        val canConfirm = selected?.let { it >= today } == true
        val otherDate = stringResource(R.string.other_date)
        AfshDatePickerDialog(
            otherDate,
            onDismiss = { calendarOpen = false },
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            confirm = DialogConfirm(
                stringResource(com.afsh.commons.R.string.ok),
                {
                    selected?.takeIf { it >= today }?.let { picked ->
                        calendarOpen = false
                        onChange(withAppCalendarDate(context, millis, picked))
                    }
                },
                enabled = canConfirm,
            ),
        ) {
            AfshDatePicker(
                title = otherDate,
                calendar = calendar,
                selected = selected,
                today = today,
                yearRange = yearRange,
                onSelect = { selected = it },
                minDate = today,
            )
        }
    }
}

@Composable
private fun DateChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .widthIn(min = DateChipWidth)
            .heightIn(min = DateChipHeight)
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) Afsh.colors.accent else colors.surface)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Afsh.spacing.sm, vertical = Afsh.spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Afsh.colors.onAccent else colors.onSurface,
        )
    }
}

/** Once, every day, every week or every month, as chips. */
@Composable
private fun RepeatChoice(repeat: ScheduleRepeat, onRepeat: (ScheduleRepeat) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        LazyRow(
            Modifier.selectableGroup(),
            contentPadding = PaddingValues(Afsh.spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        ) {
            items(ScheduleRepeat.entries, key = { it.name }) { option ->
                DateChip(stringResource(option.label), selected = option == repeat) { onRepeat(option) }
            }
        }
    }
}

/** The time in display type; a tap opens the clock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeChoice(millis: Long, onChange: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var clockOpen by rememberSaveable { mutableStateOf(false) }
    val is24Hour = remember(context) { context.getTimeFormat().contains('H') }
    val changeTime = stringResource(R.string.change_time)
    Card(
        onClick = { clockOpen = true },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { onClick(label = changeTime, action = null) },
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer, contentColor = colors.onSurface),
    ) {
        Text(
            DateFormat.format(context.getTimeFormat(), millis).toString(),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.onSurface,
            modifier = Modifier.padding(Afsh.spacing.lg),
        )
    }
    if (clockOpen) {
        val calendar = Calendar.getInstance().apply { timeInMillis = millis }
        val pickerState = rememberTimePickerState(
            initialHour = calendar.get(Calendar.HOUR_OF_DAY),
            initialMinute = calendar.get(Calendar.MINUTE),
            is24Hour = is24Hour,
        )
        AfshDialog(
            changeTime,
            onDismiss = { clockOpen = false },
            dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
            confirm = DialogConfirm(stringResource(com.afsh.commons.R.string.ok), {
                clockOpen = false
                onChange(
                    calendar.apply {
                        set(Calendar.HOUR_OF_DAY, pickerState.hour)
                        set(Calendar.MINUTE, pickerState.minute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }.timeInMillis,
                )
            }),
        ) {
            TimePicker(pickerState, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** What 47 can ask its thread to do. */
sealed interface ScheduledEvent {
    data object Back : ScheduledEvent
    data object ChangeTime : ScheduledEvent
    data class Save(val text: String) : ScheduledEvent
    data object SendNow : ScheduledEvent
    data object Cancel : ScheduledEvent
}

/**
 * 47 · Scheduled / edit: when it goes (tap to change), the text, Save changes, then Send now and
 * Cancel scheduled message. Save needs text and a change: a new time or new words.
 */
@Composable
fun ScheduledMessageScreen(
    target: ScheduleTarget,
    millis: Long,
    timeChanged: Boolean,
    onEvent: (ScheduledEvent) -> Unit,
    modifier: Modifier = Modifier,
    repeat: ScheduleRepeat = ScheduleRepeat.NEVER,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf(target.text) }
    PageScaffold(
        title = stringResource(R.string.scheduled_message),
        subtitle = stringResource(R.string.scheduled_message_subtitle),
        onBack = { onEvent(ScheduledEvent.Back) },
        modifier = modifier,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(PageContentPadding),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
        ) {
            val changeTime = stringResource(R.string.change_time)
            Card(
                onClick = { onEvent(ScheduledEvent.ChangeTime) },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { onClick(label = changeTime, action = null) },
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                ),
            ) {
                Column(
                    Modifier.padding(horizontal = Afsh.spacing.lg, vertical = Afsh.spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
                ) {
                    val configuration = LocalConfiguration.current
                    val calendar = appCalendar(context)
                    Text(
                        remember(millis, calendar, configuration) { upcomingDayAndTime(context, millis) },
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.onSecondaryContainer,
                    )
                    if (repeat != ScheduleRepeat.NEVER) {
                        Text(
                            stringResource(repeat.label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSecondaryContainer,
                        )
                    }
                    ContentText(target.recipient, style = MaterialTheme.typography.bodySmall, color = Afsh.colors.onSecondaryContainerVariant)
                }
            }
            TextFieldSlab(
                value = text,
                onValueChange = { text = it },
                label = stringResource(R.string.message_label),
                singleLine = false,
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            AfshButton(
                stringResource(R.string.save_changes),
                onClick = { onEvent(ScheduledEvent.Save(text.trim())) },
                modifier = Modifier.fillMaxWidth(),
                enabled = text.isNotBlank() && (timeChanged || text.trim() != target.text),
            )
            NavigationSetting(
                stringResource(R.string.send_now),
                onClick = { onEvent(ScheduledEvent.SendNow) },
                icon = AfshIcon.Send,
                disclosure = false,
            )
            NavigationSetting(
                stringResource(R.string.cancel_scheduled_message),
                onClick = { onEvent(ScheduledEvent.Cancel) },
                icon = AfshIcon.Close,
                disclosure = false,
                destructive = true,
            )
        }
    }
}

private fun Calendar.sameDay(millis: Long): Boolean {
    val other = Calendar.getInstance().apply { timeInMillis = millis }
    return get(Calendar.YEAR) == other.get(Calendar.YEAR) && get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
}

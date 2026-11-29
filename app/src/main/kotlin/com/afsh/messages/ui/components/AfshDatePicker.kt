package com.afsh.messages.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afsh.messages.R
import com.afsh.messages.helpers.CalendarDate
import com.afsh.messages.helpers.CalendarDayCell
import com.afsh.messages.helpers.CalendarMonth
import com.afsh.messages.helpers.CalendarMonthGrid
import com.afsh.messages.helpers.CalendarSystem
import com.afsh.messages.helpers.CalendarWeekday
import com.afsh.messages.helpers.DAYS_PER_WEEK
import com.afsh.messages.helpers.MONTHS_PER_YEAR
import com.afsh.messages.helpers.calendarMonthGrid
import com.afsh.messages.helpers.calendarWeekdays
import com.afsh.messages.helpers.formatCalendarHeadline
import com.afsh.messages.helpers.formatCalendarMonthTitle
import com.afsh.messages.helpers.formatCalendarNumber
import com.afsh.messages.ui.Afsh
import com.afsh.messages.ui.tabular
import com.afsh.messages.ui.withLabelDirection
import kotlinx.coroutines.launch
import java.util.Locale

private const val WEEKS_IN_GRID = 6
private const val YEAR_GRID_COLUMNS = 3
private val YearToggleIconSize = 20.dp
private val WeekdayRowHeight = 40.dp
private val DayRowHeight = 48.dp
private val DayCellSize = 44.dp
private val YearCellHeight = 48.dp
private val CalendarBodyHeight = WeekdayRowHeight + DayRowHeight * WEEKS_IN_GRID

/** Saves a nullable [CalendarDate] across configuration changes. */
val CalendarDateSaver: Saver<CalendarDate?, Any> = listSaver(
    save = { date -> if (date == null) emptyList() else listOf(date.year, date.month, date.day) },
    restore = { list -> if (list.size == 3) CalendarDate(list[0], list[1], list[2]) else null },
)

/**
 * Unified calendar-aware Material 3 date picker supporting both Gregorian and Jalali
 * ([CalendarSystem]) in any UI language, hosted inside [AfshDatePickerDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AfshDatePicker(
    title: String,
    calendar: CalendarSystem,
    selected: CalendarDate?,
    today: CalendarDate,
    yearRange: IntRange,
    onSelect: (CalendarDate) -> Unit,
    modifier: Modifier = Modifier,
    minDate: CalendarDate? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val locale = remember(context, configuration) { appLocale(context) }
    val layoutDirection = LocalLayoutDirection.current
    val pickerColors = DatePickerDefaults.colors()
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val minMonth = remember(minDate, yearRange) {
        val rangeStart = CalendarMonth(yearRange.first, 0)
        minDate?.calendarMonth?.let { maxOf(it, rangeStart) } ?: rangeStart
    }
    val maxMonth = remember(yearRange, minMonth) {
        maxOf(minMonth, CalendarMonth(yearRange.last, MONTHS_PER_YEAR - 1))
    }
    val selectableYears = remember(minMonth, maxMonth) { minMonth.year..maxMonth.year }
    val totalMonths = remember(minMonth, maxMonth) { (minMonth.monthsUntil(maxMonth) + 1).coerceAtLeast(1) }
    val initialMonth = remember(selected, today, minMonth, maxMonth) {
        (selected ?: today).calendarMonth.coerceIn(minMonth, maxMonth)
    }
    val pagerState = key(calendar, minMonth, maxMonth) {
        rememberPagerState(
            initialPage = minMonth.monthsUntil(initialMonth).coerceIn(0, totalMonths - 1),
            pageCount = { totalMonths },
        )
    }
    var showingYears by rememberSaveable { mutableStateOf(false) }

    val displayedMonth = remember(minMonth, pagerState.currentPage) { minMonth.plusMonths(pagerState.currentPage) }
    val displayedTitle = remember(displayedMonth, calendar, locale) {
        formatCalendarMonthTitle(displayedMonth, calendar, locale)
    }
    val weekdays = remember(calendar, locale) { calendarWeekdays(calendar, locale) }
    val selectDatePlaceholder = stringResource(R.string.date_picker_select_date)
    val headline = remember(selected, today, calendar, locale, selectDatePlaceholder) {
        selected?.let { formatCalendarHeadline(it, today, calendar, locale) } ?: selectDatePlaceholder
    }

    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(
                    start = Afsh.spacing.xxl,
                    end = Afsh.spacing.xxl,
                    top = Afsh.spacing.lg,
                    bottom = Afsh.spacing.md,
                ),
            verticalArrangement = Arrangement.spacedBy(Afsh.spacing.xs),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = pickerColors.titleContentColor,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                headline,
                style = MaterialTheme.typography.headlineSmall.tabular().withLabelDirection(headline, layoutDirection),
                color = if (selected != null) colors.onSurface else pickerColors.headlineContentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = pickerColors.dividerColor)

        MonthNavigationBar(
            monthTitle = displayedTitle,
            showingYears = showingYears,
            canGoPrevious = pagerState.currentPage > 0,
            canGoNext = pagerState.currentPage < totalMonths - 1,
            pickerColors = pickerColors,
            onToggleYears = { showingYears = !showingYears },
            onPreviousMonth = {
                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
            },
            onNextMonth = {
                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(totalMonths - 1)) }
            },
        )

        if (showingYears) {
            YearGrid(
                years = selectableYears,
                displayedYear = displayedMonth.year,
                currentYear = today.year,
                calendar = calendar,
                locale = locale,
                pickerColors = pickerColors,
                onSelectYear = { pickedYear ->
                    val target = CalendarMonth(pickedYear, displayedMonth.month).coerceIn(minMonth, maxMonth)
                    val targetPage = minMonth.monthsUntil(target).coerceIn(0, totalMonths - 1)
                    showingYears = false
                    scope.launch { pagerState.scrollToPage(targetPage) }
                },
            )
        } else {
            WeekdayHeaderRow(weekdays, pickerColors)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                key = { page -> minMonth.plusMonths(page).monthKey },
            ) { page ->
                val pageMonth = remember(minMonth, page) { minMonth.plusMonths(page) }
                val grid = remember(pageMonth, calendar, locale) { calendarMonthGrid(pageMonth, calendar, locale) }
                MonthDaysGrid(
                    grid = grid,
                    selected = selected,
                    today = today,
                    minDate = minDate,
                    pickerColors = pickerColors,
                    onSelect = onSelect,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthNavigationBar(
    monthTitle: String,
    showingYears: Boolean,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    pickerColors: DatePickerColors,
    onToggleYears: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val toggleLabel = stringResource(
        if (showingYears) R.string.date_picker_back_to_calendar else R.string.date_picker_select_year,
    )
    val chevronRotation by animateFloatAsState(if (showingYears) 0f else 180f, label = "year toggle chevron")

    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = Afsh.spacing.md,
                end = Afsh.spacing.sm,
                top = Afsh.spacing.xs,
                bottom = Afsh.spacing.xs,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onToggleYears,
            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
            modifier = Modifier.semantics { onClick(label = toggleLabel, action = null) },
        ) {
            Text(
                monthTitle,
                style = MaterialTheme.typography.labelLarge.tabular().withLabelDirection(monthTitle, layoutDirection),
                maxLines = 1,
            )
            Spacer(Modifier.width(Afsh.spacing.xs))
            Icon(
                AfshIcon.ChevronUp.painter(),
                contentDescription = null,
                modifier = Modifier
                    .size(YearToggleIconSize)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }
        Spacer(Modifier.weight(1f))
        if (!showingYears) {
            IconButton(onClick = onPreviousMonth, enabled = canGoPrevious) {
                Icon(
                    AfshIcon.ChevronBack.painter(),
                    contentDescription = stringResource(R.string.date_picker_previous_month),
                    tint = if (canGoPrevious) colors.onSurfaceVariant else pickerColors.disabledDayContentColor,
                )
            }
            IconButton(onClick = onNextMonth, enabled = canGoNext) {
                Icon(
                    AfshIcon.ChevronForward.painter(),
                    contentDescription = stringResource(R.string.date_picker_next_month),
                    tint = if (canGoNext) colors.onSurfaceVariant else pickerColors.disabledDayContentColor,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeekdayHeaderRow(weekdays: List<CalendarWeekday>, pickerColors: DatePickerColors) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = WeekdayRowHeight)
            .padding(horizontal = Afsh.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        weekdays.forEach { weekday ->
            Box(
                Modifier
                    .weight(1f)
                    .semantics { contentDescription = weekday.full },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    weekday.narrow,
                    style = MaterialTheme.typography.bodySmall,
                    color = pickerColors.weekdayContentColor,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthDaysGrid(
    grid: CalendarMonthGrid,
    selected: CalendarDate?,
    today: CalendarDate,
    minDate: CalendarDate?,
    pickerColors: DatePickerColors,
    onSelect: (CalendarDate) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Afsh.spacing.md),
    ) {
        repeat(WEEKS_IN_GRID) { week ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = DayRowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(DAYS_PER_WEEK) { column ->
                    val dayIndex = week * DAYS_PER_WEEK + column - grid.leadingEmptyCells
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = DayRowHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (dayIndex in grid.days.indices) {
                            val cell = grid.days[dayIndex]
                            val enabled = minDate == null || cell.date >= minDate
                            DayCell(
                                cell = cell,
                                selected = cell.date == selected,
                                today = cell.date == today,
                                enabled = enabled,
                                pickerColors = pickerColors,
                                onClick = { onSelect(cell.date) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayCell(
    cell: CalendarDayCell,
    selected: Boolean,
    today: Boolean,
    enabled: Boolean,
    pickerColors: DatePickerColors,
    onClick: () -> Unit,
) {
    val containerColor = if (selected) pickerColors.selectedDayContainerColor else Color.Transparent
    val contentColor = when {
        selected -> pickerColors.selectedDayContentColor
        !enabled -> pickerColors.disabledDayContentColor
        today -> pickerColors.todayContentColor
        else -> pickerColors.dayContentColor
    }
    val border = if (today && !selected) BorderStroke(1.dp, pickerColors.todayDateBorderColor) else null
    val style = if (selected || today) {
        MaterialTheme.typography.labelMedium.tabular()
    } else {
        MaterialTheme.typography.bodySmall.tabular()
    }
    val description = if (today) {
        stringResource(R.string.date_picker_today_description, cell.description)
    } else {
        cell.description
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = Modifier
            .defaultMinSize(minWidth = DayCellSize, minHeight = DayCellSize)
            .semantics {
                contentDescription = description
                this.selected = selected
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                cell.label,
                style = style,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YearGrid(
    years: IntRange,
    displayedYear: Int,
    currentYear: Int,
    calendar: CalendarSystem,
    locale: Locale,
    pickerColors: DatePickerColors,
    onSelectYear: (Int) -> Unit,
) {
    val selectedIndex = (displayedYear - years.first).coerceIn(0, (years.last - years.first).coerceAtLeast(0))
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = (selectedIndex - YEAR_GRID_COLUMNS).coerceAtLeast(0),
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(YEAR_GRID_COLUMNS),
        state = gridState,
        modifier = Modifier
            .fillMaxWidth()
            .height(CalendarBodyHeight)
            .padding(horizontal = Afsh.spacing.md),
        contentPadding = PaddingValues(vertical = Afsh.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Afsh.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Afsh.spacing.md),
    ) {
        items(years.count(), key = { years.first + it }) { index ->
            val year = years.first + index
            val selected = year == displayedYear
            val isCurrent = year == currentYear
            val label = remember(year, calendar, locale) { formatCalendarNumber(year, calendar, locale) }
            val description = if (isCurrent) {
                stringResource(R.string.date_picker_current_year_description, label)
            } else {
                label
            }
            val containerColor = if (selected) pickerColors.selectedYearContainerColor else Color.Transparent
            val contentColor = when {
                selected -> pickerColors.selectedYearContentColor
                isCurrent -> pickerColors.currentYearContentColor
                else -> pickerColors.yearContentColor
            }
            val border = if (isCurrent && !selected) BorderStroke(1.dp, pickerColors.todayDateBorderColor) else null
            Surface(
                onClick = { onSelectYear(year) },
                shape = CircleShape,
                color = containerColor,
                contentColor = contentColor,
                border = border,
                modifier = Modifier
                    .heightIn(min = YearCellHeight)
                    .semantics {
                        contentDescription = description
                        this.selected = selected
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = if (selected || isCurrent) {
                            MaterialTheme.typography.labelLarge.tabular()
                        } else {
                            MaterialTheme.typography.bodyMedium.tabular()
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

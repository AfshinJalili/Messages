package com.afsh.messages

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.afsh.messages.helpers.CalendarDate
import com.afsh.messages.helpers.CalendarSystem.GREGORIAN
import com.afsh.messages.helpers.CalendarSystem.PERSIAN
import com.afsh.messages.helpers.calendarDate
import com.afsh.messages.helpers.calendarMonthGrid
import com.afsh.messages.ui.components.AfshDatePicker
import com.afsh.messages.ui.components.AfshDatePickerDialog
import com.afsh.messages.ui.components.DialogConfirm
import com.afsh.messages.ui.components.appCalendar
import com.afsh.messages.ui.schedule.ScheduleTarget
import com.afsh.messages.ui.schedule.SendLaterScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class DatePickerChecks {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = compose.activity.getString(id)
    private fun text(id: Int, arg: String) = compose.activity.getString(id, arg)

    @Test
    fun jalaliPickerEnforcesMinDateAndNavigatesMonthsAndYears() {
        val today = CalendarDate(1405, 8, 8) // 8 Azar 1405
        var selected by mutableStateOf<CalendarDate?>(CalendarDate(1405, 8, 9))
        compose.setContent {
            DesignVariantContent(DesignVariant.LIGHT) {
                AfshDatePicker(
                    title = text(R.string.other_date),
                    calendar = PERSIAN,
                    selected = selected,
                    today = today,
                    yearRange = today.year..(today.year + 10),
                    onSelect = { selected = it },
                    minDate = today,
                )
            }
        }

        val azar = calendarMonthGrid(today.calendarMonth, PERSIAN, Locale.US)
        compose.onNodeWithText(azar.title).assertExists()
        // Previous month is disabled on minDate's month; past days are disabled; today announces "today".
        compose.onNodeWithContentDescription(text(R.string.date_picker_previous_month)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(azar.days[6].description).assertIsNotEnabled() // 7 Azar
        compose.onNodeWithContentDescription(
            text(R.string.date_picker_today_description, azar.days[7].description),
        ).assertIsEnabled() // 8 Azar (today)

        // Advance to Dey 1405 and pick 15 Dey 1405.
        compose.onNodeWithContentDescription(text(R.string.date_picker_next_month)).performClick()
        val dey = calendarMonthGrid(today.calendarMonth.plusMonths(1), PERSIAN, Locale.US)
        compose.onNodeWithText(dey.title).assertExists()
        compose.onNodeWithContentDescription(text(R.string.date_picker_previous_month)).assertIsEnabled()
        compose.onNodeWithContentDescription(dey.days[14].description).performClick()
        assertEquals(CalendarDate(1405, 9, 15), selected)

        // Open year grid: current year announces "current year"; jump to 1406 and select a cross-year day.
        compose.onNodeWithText(dey.title).performClick()
        compose.onNodeWithContentDescription(text(R.string.date_picker_current_year_description, "1405")).assertExists()
        compose.onNodeWithText("1406").performClick()
        val dey1406 = calendarMonthGrid(today.calendarMonth.plusMonths(13), PERSIAN, Locale.US)
        compose.onNodeWithText(dey1406.title).assertExists()
        // Selecting a day in another year must keep the picker on Dey 1406 (no pager reset or year drift).
        compose.onNodeWithContentDescription(dey1406.days[19].description).performClick()
        assertEquals(CalendarDate(1406, 9, 20), selected)
        compose.onNodeWithText(dey1406.title).assertExists()
    }

    @Test
    fun jalaliPickerRendersPersianNumeralsAndRtl() {
        val today = CalendarDate(1405, 8, 8) // ۸ آذر ۱۴۰۵
        var selected by mutableStateOf<CalendarDate?>(today)
        compose.setContent {
            DesignVariantContent(DesignVariant.PERSIAN) {
                val title = stringResource(R.string.other_date)
                AfshDatePickerDialog(
                    title = title,
                    onDismiss = {},
                    dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
                    confirm = DialogConfirm(stringResource(com.afsh.commons.R.string.ok), {}),
                ) {
                    AfshDatePicker(
                        title = title,
                        calendar = PERSIAN,
                        selected = selected,
                        today = today,
                        yearRange = today.year..(today.year + 10),
                        onSelect = { selected = it },
                        minDate = today,
                    )
                }
            }
        }

        val persian = Locale.forLanguageTag("fa-IR")
        val azar = calendarMonthGrid(today.calendarMonth, PERSIAN, persian)
        compose.onNodeWithText(azar.title).assertExists()
        compose.onNodeWithContentDescription(azar.days[19].description).performClick() // ۲۰ آذر ۱۴۰۵
        assertEquals(CalendarDate(1405, 8, 20), selected)

        // Switch to year picker and select ۱۴۰۶.
        compose.onNodeWithText(azar.title).performClick()
        compose.onNodeWithText("۱۴۰۶").performClick()
        val azar1406 = calendarMonthGrid(today.calendarMonth.plusMonths(12), PERSIAN, persian)
        compose.onNodeWithText(azar1406.title).assertExists()
    }

    @Test
    fun gregorianPickerSelectsFutureDateAndDisablesPast() {
        val today = CalendarDate(2026, Calendar.NOVEMBER, 29)
        var selected by mutableStateOf<CalendarDate?>(today)
        var confirmed: CalendarDate? = null
        compose.setContent {
            DesignVariantContent(DesignVariant.LIGHT) {
                AfshDatePickerDialog(
                    title = text(R.string.other_date),
                    onDismiss = {},
                    dismissLabel = text(com.afsh.commons.R.string.cancel),
                    confirm = DialogConfirm(text(com.afsh.commons.R.string.ok), { confirmed = selected }, enabled = selected != null),
                ) {
                    AfshDatePicker(
                        title = text(R.string.other_date),
                        calendar = GREGORIAN,
                        selected = selected,
                        today = today,
                        yearRange = today.year..(today.year + 10),
                        onSelect = { selected = it },
                        minDate = today,
                    )
                }
            }
        }

        val nov = calendarMonthGrid(today.calendarMonth, GREGORIAN, Locale.US)
        compose.onNodeWithText(nov.title).assertExists()
        compose.onNodeWithContentDescription(nov.days[27].description).assertIsNotEnabled() // Nov 28
        compose.onNodeWithContentDescription(nov.days[29].description).performClick() // Nov 30
        compose.onNodeWithText(text(com.afsh.commons.R.string.ok)).performClick()
        assertEquals(CalendarDate(2026, Calendar.NOVEMBER, 30), confirmed)
    }

    @Test
    fun sendLaterOtherDateDialogAppliesPickedDayAndPreservesTime() {
        val now = GregorianCalendar(2026, Calendar.NOVEMBER, 21, 9, 0).timeInMillis
        val initial = GregorianCalendar(2026, Calendar.NOVEMBER, 22, 14, 30).timeInMillis
        val calendar = appCalendar(compose.activity)
        val nextMonth = calendarDate(initial, calendar).calendarMonth.plusMonths(1)
        val nextMonthGrid = calendarMonthGrid(nextMonth, calendar, Locale.getDefault())
        val targetCell = nextMonthGrid.days[14] // 15th of the next month
        var scheduled: Long? = null

        compose.setContent {
            DesignVariantContent(DesignVariant.LIGHT) {
                SendLaterScreen(
                    target = ScheduleTarget("See you next month", "To Mina"),
                    initial = initial,
                    onBack = {},
                    onSchedule = { scheduled = it },
                    now = { now },
                )
            }
        }

        compose.onNode(hasScrollToKeyAction()).performScrollToKey("other")
        compose.onNodeWithText(text(R.string.other_date)).performClick()
        compose.onNodeWithContentDescription(text(R.string.date_picker_next_month)).performClick()
        compose.onNodeWithContentDescription(targetCell.description).performClick()
        compose.onNodeWithText(text(com.afsh.commons.R.string.ok)).performClick()
        compose.onNodeWithText(text(R.string.schedule_message)).performScrollTo().performClick()

        val result = checkNotNull(scheduled)
        assertEquals(targetCell.date, calendarDate(result, calendar))
        val time = Calendar.getInstance().apply { timeInMillis = result }
        assertEquals(14, time.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, time.get(Calendar.MINUTE))
    }

    @Test
    fun datePickerDialogRendersInEveryVariant() {
        val capture = VariantCapture(compose)
        val jalaliToday = CalendarDate(1405, 8, 8)
        val jalaliSelected = CalendarDate(1405, 8, 12)
        val gregorianToday = CalendarDate(2026, Calendar.NOVEMBER, 29)
        val gregorianSelected = CalendarDate(2026, Calendar.DECEMBER, 4)
        capture.show { page ->
            val calendar = if (page == 0) PERSIAN else GREGORIAN
            val today = if (page == 0) jalaliToday else gregorianToday
            val selected = if (page == 0) jalaliSelected else gregorianSelected
            val title = stringResource(R.string.other_date)
            AfshDatePickerDialog(
                title = title,
                onDismiss = {},
                dismissLabel = stringResource(com.afsh.commons.R.string.cancel),
                confirm = DialogConfirm(stringResource(com.afsh.commons.R.string.ok), {}),
            ) {
                AfshDatePicker(
                    title = title,
                    calendar = calendar,
                    selected = selected,
                    today = today,
                    yearRange = today.year..(today.year + 10),
                    onSelect = {},
                    minDate = today,
                )
            }
        }
        capture.capture("date-picker-jalali")
        capture.page = 1
        capture.capture("date-picker-gregorian", listOf(DesignVariant.LIGHT, DesignVariant.DARK))
    }
}

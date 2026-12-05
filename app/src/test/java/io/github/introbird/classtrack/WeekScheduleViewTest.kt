package io.github.introbird.classtrack

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.SubjectShortNames
import io.github.introbird.classtrack.domain.timetable.TimeSlotRow
import io.github.introbird.classtrack.domain.timetable.WeekGridCalculator
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.schedule.WeekLayoutMode
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class WeekScheduleViewTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun prepareCleanApp(initialLayout: String = WeekLayoutMode.GRID.name): Pair<Application, AppDatabase> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .putString("batch", "H1")
            .putString("week_layout", initialLayout)
            .commit()
        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
        }
        return app to db
    }

    private fun waitForComposeCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25)
        }
        composeRule.waitForIdle()
        assertTrue("Compose condition timed out after ${timeoutMs}ms", condition())
    }

    @Test
    fun shortNameFunctionMapsBuiltInSubjectsPostingsAndFallback() {
        assertEquals("MICRO", SubjectShortNames.shortName("Microbiology"))
        assertEquals("MICRO", SubjectShortNames.shortName("  microbiology "))
        assertEquals("PATHO", SubjectShortNames.shortName("Pathology"))
        assertEquals("PHARMA", SubjectShortNames.shortName("Pharmacology"))
        assertEquals("FORENSIC", SubjectShortNames.shortName("Forensic Medicine"))
        assertEquals("COM MED", SubjectShortNames.shortName("Community Medicine"))
        assertEquals("MEDICINE", SubjectShortNames.shortName("General Medicine"))
        assertEquals("SURGERY", SubjectShortNames.shortName("General Surgery"))
        assertEquals("OBG", SubjectShortNames.shortName("Obstetrics & Gynaecology"))
        assertEquals("AETCOM", SubjectShortNames.shortName("AETCOM"))

        assertEquals("ENT", SubjectShortNames.shortName("ENT Posting"))
        assertEquals("OPHTH", SubjectShortNames.shortName("Ophthalmology Posting"))
        assertEquals("PAED", SubjectShortNames.shortName("Paediatrics Posting"))
        assertEquals("MED-1", SubjectShortNames.shortName("Medicine-1 Posting"))
        assertEquals("MED-2", SubjectShortNames.shortName("Medicine-2 Posting"))
        assertEquals("SURG-1", SubjectShortNames.shortName("Surgery-1 Posting"))
        assertEquals("SURG-2", SubjectShortNames.shortName("Surgery-2 Posting"))
        assertEquals("OBG-1", SubjectShortNames.shortName("OBG-1 Posting"))
        assertEquals("OBG-2", SubjectShortNames.shortName("OBG-2 Posting"))
        assertEquals("COM MED", SubjectShortNames.shortName("Community Medicine Posting"))

        // Unknown subject -> first word, uppercased, capped to 7 characters
        assertEquals("BIOCHEM", SubjectShortNames.shortName("Biochemistry Seminar"))
        assertEquals("CARDIOL", SubjectShortNames.shortName("Cardiology"))
        assertEquals("ANATOMY", SubjectShortNames.shortName("Anatomy Lab"))
        assertEquals("LAB", SubjectShortNames.shortName("lab"))
    }

    @Test
    fun rowBuilderCreatesFourRowsForStandardWeekAndExtraRowsForOddTimes() {
        val slots = listOf(
            "08:00" to "09:00",
            "09:15" to "11:45",
            "12:00" to "13:00",
            "14:00" to "16:00"
        )
        val mon = LocalDate.of(2026, 11, 9)
        val h1Events = (0..5).flatMap { dayOffset ->
            val dateStr = mon.plusDays(dayOffset.toLong()).toString()
            slots.mapIndexed { slotIdx, (start, end) ->
                TimetableEvent(
                    id = "wk-$dayOffset-$slotIdx",
                    date = dateStr,
                    startTime = start,
                    endTime = end,
                    subject = if (slotIdx == 1) "Medicine-1 Posting" else "Pathology",
                    eventType = if (slotIdx == 1) EventType.PRACTICAL else EventType.LECTURE
                )
            }
        }
        val selectedDate = LocalDate.of(2026, 11, 11) // Wed inside 9 - 14 Nov 2026

        val builtInModel = WeekGridCalculator.buildWeekGridModel(
            selectedDate = selectedDate,
            allEvents = h1Events,
            holidays = emptyList()
        )

        // Built-in week has Mon..Sat (no Sunday) and 4 standard rows
        assertEquals(6, builtInModel.days.size)
        assertEquals(LocalDate.of(2026, 11, 9), builtInModel.days.first())
        assertEquals(LocalDate.of(2026, 11, 14), builtInModel.days.last())
        assertEquals("9 - 14 Nov 2026", WeekGridCalculator.formatWeekRangeSubtitle(builtInModel.days))
        assertEquals(
            listOf(
                TimeSlotRow("08:00", "09:00"),
                TimeSlotRow("09:15", "11:45"),
                TimeSlotRow("12:00", "13:00"),
                TimeSlotRow("14:00", "16:00")
            ),
            builtInModel.slots
        )

        // Adding odd-time events and a Sunday event adds extra sorted rows and expands to Sunday
        val oddMorning = TimetableEvent(
            id = "odd-1",
            date = "2026-11-09",
            startTime = "07:15",
            endTime = "07:45",
            subject = "Anatomy"
        )
        val sundayEvening = TimetableEvent(
            id = "odd-sun",
            date = "2026-11-15",
            startTime = "16:30",
            endTime = "17:30",
            subject = "Quiz Prep",
            eventType = EventType.SEMINAR
        )
        val expandedModel = WeekGridCalculator.buildWeekGridModel(
            selectedDate = selectedDate,
            allEvents = h1Events + oddMorning + sundayEvening,
            holidays = emptyList()
        )
        assertEquals(7, expandedModel.days.size)
        assertEquals(LocalDate.of(2026, 11, 15), expandedModel.days.last())
        assertEquals(6, expandedModel.slots.size)
        assertEquals(
            listOf("07:15", "08:00", "09:15", "12:00", "14:00", "16:30"),
            expandedModel.slots.map { it.startTime }
        )

        // Filter hides Seminar Sunday -> reverts to 6 days & excludes 16:30 row
        val lectureOnlyModel = WeekGridCalculator.buildWeekGridModel(
            selectedDate = selectedDate,
            allEvents = h1Events + oddMorning + sundayEvening,
            holidays = emptyList(),
            selectedEventTypeFilter = EventType.LECTURE
        )
        assertEquals(6, lectureOnlyModel.days.size)
        assertTrue(lectureOnlyModel.slots.none { it.startTime == "16:30" })
    }

    @Test
    fun uiWeekSwitchingPersistedListToggleHolidayDotAndDayJump() {
        val (app, db) = prepareCleanApp()
        val week1Mon = TimetableEvent(
            id = "w1-mon",
            date = "2026-11-09",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            venue = "LG 1/2"
        )
        val week2Mon = TimetableEvent(
            id = "w2-mon",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pharmacology",
            venue = "LG 1/2"
        )
        val wedHoliday = AcademicHoliday(
            id = "hol-nov-11",
            date = "2026-11-11",
            holidayName = "Foundation Day",
            holidayType = HolidayType.NATIONAL
        )
        runBlocking {
            db.timetableEventDao().insertEvents(listOf(week1Mon, week2Mon))
            db.academicHolidayDao().insertHolidays(listOf(wedHoliday))
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(LocalDate.of(2026, 11, 9))
        vm.setViewMode(CalendarViewMode.DAY)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        // Open Week View via shared calendar menu from Day View
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("button_calendar_menu").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("button_calendar_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Week View").performClick()

        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_schedule_view").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("week_cell_2026-11-09_08:00").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("week_col_holiday_dot_2026-11-11", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Subtitle shows date range, holiday dot appears on 2026-11-11
        composeRule.onNodeWithTag("week_range_subtitle").assertTextContains("9 - 14 Nov 2026")
        composeRule.onNodeWithTag("week_nav_range_label").assertTextContains("9 - 14 Nov 2026")
        composeRule.onNodeWithTag("week_col_holiday_dot_2026-11-11", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("week_cell_2026-11-09_08:00").assertTextContains("MICRO")

        // Switch to next week and back
        composeRule.onNodeWithTag("button_next_week").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_cell_2026-11-16_08:00").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("week_range_subtitle").assertTextContains("16 - 21 Nov 2026")
        composeRule.onNodeWithTag("week_cell_2026-11-16_08:00").assertTextContains("PHARMA")

        composeRule.onNodeWithTag("button_prev_week").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_cell_2026-11-09_08:00").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("week_range_subtitle").assertTextContains("9 - 14 Nov 2026")

        // Toggle to List layout -> persisted in SharedPreferences, hides empty non-holiday days, keeps holiday day
        composeRule.onNodeWithTag("toggle_week_layout_list").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_list_view").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("week_list_day_header_2026-11-09").assertIsDisplayed()
        composeRule.onNodeWithTag("week_list_day_header_2026-11-11").assertIsDisplayed()
        composeRule.onNodeWithTag("week_list_day_header_2026-11-10").assertDoesNotExist()
        val savedLayout = app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .getString("week_layout", null)
        assertEquals(WeekLayoutMode.LIST.name, savedLayout)
        assertEquals(WeekLayoutMode.LIST, ScheduleViewModel(app).uiState.value.weekLayoutMode)

        // Switch back to Grid and tap Tuesday column header -> switches to Day View on 2026-11-10
        composeRule.onNodeWithTag("toggle_week_layout_grid").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_col_header_2026-11-10").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("week_col_header_2026-11-10").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("day_schedule_title").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(CalendarViewMode.DAY, vm.uiState.value.viewMode)
        assertEquals(LocalDate.of(2026, 11, 10), vm.uiState.value.selectedDate)
    }

    @Test
    fun uiOverlappingCellShowsExtraCountBadgeAndOpensOverflowToClassDetail() {
        val (app, db) = prepareCleanApp()
        val first = TimetableEvent(
            id = "ov-1",
            date = "2026-11-09",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            venue = "LG 1/2",
            createdAt = 100L
        )
        val second = TimetableEvent(
            id = "ov-2",
            date = "2026-11-09",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            venue = "LG 3/4",
            createdAt = 200L
        )
        runBlocking {
            db.timetableEventDao().insertEvents(listOf(first, second))
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(LocalDate.of(2026, 11, 9))
        vm.setViewMode(CalendarViewMode.WEEK)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        waitForComposeCondition {
            composeRule.onAllNodesWithTag("week_cell_overflow_badge_2026-11-09_08:00", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        composeRule.onNodeWithTag("week_cell_2026-11-09_08:00").assertTextContains("MICRO")
        composeRule.onNodeWithTag("week_cell_2026-11-09_08:00").assertTextContains("+1")
        composeRule.onNodeWithTag("week_cell_overflow_badge_2026-11-09_08:00", useUnmergedTree = true)
            .assertIsDisplayed()

        // Tap cell -> opens overflow sheet listing both events
        composeRule.onNodeWithTag("week_cell_2026-11-09_08:00").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("slot_overflow_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("slot_overflow_item_ov-1").assertIsDisplayed()
        composeRule.onNodeWithTag("slot_overflow_item_ov-2").assertIsDisplayed()

        // Tap second event -> overflow sheet closes and ClassDetailSheet opens for Pathology
        composeRule.onNodeWithTag("slot_overflow_item_ov-2").performClick()
        waitForComposeCondition {
            composeRule.onAllNodesWithTag("slot_overflow_sheet").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_subject_title").assertTextContains("Pathology")
    }
}

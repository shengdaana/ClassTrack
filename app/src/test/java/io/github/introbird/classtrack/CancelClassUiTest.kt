package io.github.introbird.classtrack

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class CancelClassUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cancelAndRestoreClassFromEditSheetReturnsToLiveClassDetailAndRemainsVisibleOnDayScreen() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .commit()

        val db = io.github.introbird.classtrack.data.db.AppDatabase.getInstance(app)
        val today = LocalDate.of(2026, 11, 15)
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val eventId = "cancel-test-event-1"
        val testEvent = TimetableEvent(
            id = eventId,
            date = todayIso,
            startTime = "10:00",
            endTime = "11:00",
            subject = "Pathology",
            topic = "Inflammation",
            faculty = "Dr. Sen",
            venue = "Lecture Gallery 1/2",
            eventType = EventType.LECTURE,
            isCancelled = false
        )

        runBlocking {
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
            db.timetableEventDao().insertEvent(testEvent)
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(today)
        vm.setViewMode(CalendarViewMode.DAY)
        assertTrue(vm.uiState.value.showCancelledEvents)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        // Wait for Day screen card
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("event_card_$eventId").fetchSemanticsNodes().isNotEmpty()
        }

        // 1. Tap card -> ClassDetailSheet opens without Cancelled badge
        composeRule.onNodeWithTag("event_card_$eventId").performClick()
        composeRule.waitForIdle()
        assertTrue(
            "Expected isClassDetailSheetOpen=true, selectedId=${vm.uiState.value.selectedClassIdForDetail}, detail=${vm.selectedClassForDetail.value}",
            vm.uiState.value.isClassDetailSheetOpen && vm.selectedClassForDetail.value != null
        )
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("detail_edit_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_cancelled_label").assertDoesNotExist()

        // 2. Tap pencil -> AddEditEventSheet opens with "Cancel session"
        composeRule.onNodeWithTag("detail_edit_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_edit_event_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sheet_button_toggle_cancel").assertTextContains("Cancel session")

        // 3. Tap "Cancel session" -> closes Edit sheet, returns to ClassDetailSheet with "Cancelled" badge
        composeRule.onNodeWithTag("sheet_button_toggle_cancel").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_edit_event_sheet").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("detail_cancelled_label").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("class_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_cancelled_label").assertIsDisplayed()

        // 4. Close ClassDetailSheet -> Day screen stays open and cancelled card remains visible & tappable
        composeRule.onNodeWithTag("detail_close_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("day_schedule_title").assertIsDisplayed()
        composeRule.onNodeWithTag("event_card_$eventId").assertIsDisplayed()

        // 5. Tap cancelled card again -> Restore session removes Cancelled badge
        composeRule.onNodeWithTag("event_card_$eventId").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("detail_cancelled_label").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("detail_edit_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_edit_event_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sheet_button_toggle_cancel").assertTextContains("Restore session")
        composeRule.onNodeWithTag("sheet_button_toggle_cancel").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_edit_event_sheet").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("detail_cancelled_label").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("class_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_cancelled_label").assertDoesNotExist()
    }
}

package io.github.introbird.classtrack

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FeedCache
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class HyperOverhaulUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun waitForCondition(timeoutMs: Long = 6_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            if (condition()) return
            Thread.sleep(25)
        }
        composeRule.waitForIdle()
        assertTrue("Condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun freshInstallShowsOnboardingAndMapsRollNumberToBatch() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val feedCache = FeedCache(app)
        feedCache.clearAll()

        val db = AppDatabase.getInstance(app)
        runBlocking<Unit> {
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
            db.assignmentDao().getAllAssignments().first().forEach {
                db.assignmentDao().deleteAssignment(it)
            }
        }

        val initialVm = ScheduleViewModel(app)
        var switchVm: ((ScheduleViewModel) -> Unit)? = null
        var activeVmRef = initialVm
        composeRule.setContent {
            var activeVm by remember { mutableStateOf(initialVm) }
            switchVm = { next ->
                activeVm = next
                activeVmRef = next
            }
            ClassTrackTheme {
                ScheduleScreen(viewModel = activeVm)
            }
        }

        // Step 1 on fresh install: manifest link, offline CSV, setup guide, skip
        waitForCondition {
            composeRule.onAllNodesWithTag("onboarding_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("onboarding_title").assertIsDisplayed()
        composeRule.onNodeWithTag("input_onboarding_manifest_url").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_verify_manifest_url").assertIsDisplayed()
        composeRule.onNodeWithTag("card_use_own_csv").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_onboarding_setup_guide").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_onboarding_skip").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_continue_cached_programs").assertDoesNotExist()

        composeRule.onNodeWithTag("input_onboarding_manifest_url")
            .performTextReplacement("https://docs.google.com/spreadsheets/d/demo123/edit")
        waitForCondition {
            composeRule.onAllNodesWithTag("badge_onboarding_host_confirm").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("badge_onboarding_host_confirm").assertIsDisplayed()

        // Seed manifest catalog with classes + batch roll ranges, then re-open onboarding VM
        feedCache.saveManifest(
            """
            type,col1,col2,col3,col4,col5
            program,cs-2026-27,B.Sc. CS Semester 4,available
            program,cs-upcoming,B.Sc. CS Semester 2,coming_soon
            batch,cs-2026-27,A1,A,1,10
            batch,cs-2026-27,A2,A,11,20
            """.trimIndent()
        )
        composeRule.runOnUiThread {
            switchVm?.invoke(ScheduleViewModel(app))
        }

        waitForCondition {
            composeRule.onAllNodesWithTag("btn_continue_cached_programs").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("btn_continue_cached_programs").performClick()

        // Step 2: choose class -> verifies available/coming-soon + offline CSV card
        waitForCondition {
            composeRule.onAllNodesWithTag("step_choose_year").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("step_choose_year").assertIsDisplayed()
        composeRule.onNodeWithTag("program_coming_soon_cs-upcoming").assertIsDisplayed()
        composeRule.onNodeWithTag("card_use_own_csv").assertIsDisplayed()

        // Select class -> Step 3 (roll number & batches)
        composeRule.onNodeWithTag("program_card_cs-2026-27").performClick()
        waitForCondition {
            composeRule.onAllNodesWithTag("input_roll_number").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("input_roll_number").performTextReplacement("15")
        composeRule.waitForIdle()
        assertEquals("A2", activeVmRef.uiState.value.selectedBuiltInBatch)
        composeRule.onNodeWithTag("roll_number_feedback").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_onboarding_skip").performClick()
        waitForCondition {
            composeRule.onAllNodesWithTag("onboarding_screen").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("day_schedule_title").assertIsDisplayed()
    }

    @Test
    fun pendingAssignmentMarkerAndLongPressQuickActionMenuWithScopeWorkOnDayCard() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("onboarding_done", true)
            .commit()

        val db = AppDatabase.getInstance(app)
        val day1 = LocalDate.of(2026, 11, 9)
        val day2 = LocalDate.of(2026, 11, 16)
        val day1Iso = day1.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val day2Iso = day2.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val ev1 = TimetableEvent(
            id = "longpress-ev-1",
            date = day1Iso,
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            seriesId = "patho-mon-08",
            eventType = EventType.LECTURE
        )
        val ev2 = TimetableEvent(
            id = "longpress-ev-2",
            date = day2Iso,
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            seriesId = "patho-mon-08",
            eventType = EventType.LECTURE
        )

        runBlocking<Unit> {
            db.timetableEventDao().deleteAllEvents()
            db.assignmentDao().getAllAssignments().first().forEach {
                db.assignmentDao().deleteAssignment(it)
            }
            db.timetableEventDao().insertEvents(listOf(ev1, ev2))
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "assign-pending",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = day1Iso,
                    text = "Read slides",
                    isDone = false
                )
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "assign-done",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = day1Iso,
                    text = "Done slides",
                    isDone = true
                )
            )
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(day1)
        vm.setViewMode(CalendarViewMode.DAY)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        waitForCondition {
            composeRule.onAllNodesWithTag("event_pending_badge_longpress-ev-1", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Badge displays pending count "1" (excluding completed task)
        composeRule.onNodeWithTag("event_pending_badge_longpress-ev-1", useUnmergedTree = true).assertIsDisplayed()

        // Long press event card -> quick action menu appears
        composeRule.onNodeWithTag("event_card_longpress-ev-1").performTouchInput { longClick() }
        waitForCondition {
            composeRule.onAllNodesWithTag("quick_action_toggle_cancel").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick_action_open").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_edit").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_action_delete").assertIsDisplayed()

        // Tap "Cancel session" -> opens EditScopeSheet -> choose "Only this class"
        composeRule.onNodeWithTag("quick_action_toggle_cancel").performClick()
        waitForCondition {
            composeRule.onAllNodesWithTag("scope_option_only_this").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("scope_option_only_this").performClick()

        waitForCondition {
            val all = runBlocking { db.timetableEventDao().getAllEvents().first() }
            all.find { it.id == "longpress-ev-1" }?.isCancelled == true &&
                all.find { it.id == "longpress-ev-2" }?.isCancelled == false
        }

        // Long press cancelled card again -> verify "Restore session" option
        composeRule.onNodeWithTag("event_card_longpress-ev-1").performTouchInput { longClick() }
        waitForCondition {
            composeRule.onAllNodesWithTag("quick_action_toggle_cancel").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Restore session").assertIsDisplayed()
    }
}

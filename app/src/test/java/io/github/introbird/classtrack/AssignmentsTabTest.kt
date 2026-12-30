package io.github.introbird.classtrack

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.assignments.DeadlineUrgency
import io.github.introbird.classtrack.ui.assignments.formatAssignmentDateHeader
import io.github.introbird.classtrack.ui.assignments.resolveDeadlineUrgency
import io.github.introbird.classtrack.ui.schedule.AssignmentFilter
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class AssignmentsTabTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun onEditableField(tag: String) =
        composeRule.onNode(
            hasSetTextAction() and (hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag)))
        )

    private fun waitForCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun deadlineUrgencyAndDateFormattingRules() {
        val today = LocalDate.of(2026, 11, 15)
        assertEquals("Mon, 2 Nov 2026", formatAssignmentDateHeader("2026-11-02"))

        assertEquals(DeadlineUrgency.OVERDUE, resolveDeadlineUrgency("2026-11-14", isDone = false, today = today))
        assertEquals(DeadlineUrgency.DUE_SOON, resolveDeadlineUrgency("2026-11-15", isDone = false, today = today))
        assertEquals(DeadlineUrgency.DUE_SOON, resolveDeadlineUrgency("2026-11-17", isDone = false, today = today))
        assertEquals(DeadlineUrgency.NORMAL, resolveDeadlineUrgency("2026-11-18", isDone = false, today = today))
        assertEquals(DeadlineUrgency.NORMAL, resolveDeadlineUrgency("2026-11-14", isDone = true, today = today))
    }

    @Test
    fun assignmentsTabEmptyStateAndSubjectSorting() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .commit()

        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
            db.assignmentDao().getAllAssignments().first().forEach {
                db.assignmentDao().deleteAssignment(it)
            }
        }

        val vm = ScheduleViewModel(app)
        vm.setViewMode(CalendarViewMode.ASSIGNMENTS)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("empty_assignments_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("No assignments yet.").assertIsDisplayed()
        composeRule.onNodeWithText("Tap a class on your schedule to add one.").assertIsDisplayed()

        // Add assignments across 3 subjects: Zoology (0 pending, 1 done), Anatomy (1 pending), Biochemistry (2 pending)
        runBlocking {
            db.assignmentDao().insertAssignment(
                AssignmentItem(subjectKey = "zoology", subject = "Zoology", date = "2026-11-01", text = "Z1", isDone = true)
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(subjectKey = "anatomy", subject = "Anatomy", date = "2026-11-02", text = "A1", isDone = false)
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(subjectKey = "biochemistry", subject = "Biochemistry", date = "2026-11-03", text = "B1", isDone = false)
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(subjectKey = "biochemistry", subject = "Biochemistry", date = "2026-11-04", text = "B2", isDone = false)
            )
        }

        waitForCondition { vm.assignmentSubjects.value.size == 3 }
        assertEquals(
            listOf("biochemistry", "anatomy", "zoology"),
            vm.assignmentSubjects.value.map { it.subjectKey }
        )
    }

    @Test
    fun assignmentsTabEndToEndGroupingFilteringTeacherPrefillAndGoToClassDay() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .commit()

        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.timetableEventDao().deleteAllEvents()
            db.academicHolidayDao().deleteAllHolidays()
            db.assignmentDao().getAllAssignments().first().forEach {
                db.assignmentDao().deleteAssignment(it)
            }

            // Seed one class with faculty and one pre-existing assignment with teacher = null
            db.timetableEventDao().insertEvent(
                TimetableEvent(
                    id = "anat-class-1",
                    date = "2026-11-02",
                    startTime = "08:00",
                    endTime = "09:00",
                    subject = "Gross Anatomy",
                    faculty = "Prof. R. Sengupta",
                    venue = "Lecture Hall 1",
                    eventType = EventType.LECTURE
                )
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "legacy-no-teacher",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = "2026-11-01",
                    text = "Old assignment without teacher",
                    isDone = false,
                    teacher = null,
                    deadline = "2026-11-10"
                )
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "path-done-1",
                    subjectKey = "pathology",
                    subject = " Pathology ",
                    date = "2026-11-03",
                    text = "Done slide review",
                    isDone = true,
                    teacher = "Dr. Sen"
                )
            )
        }

        val vm = ScheduleViewModel(app)
        vm.setDate(LocalDate.of(2026, 11, 2))
        vm.setViewMode(CalendarViewMode.DAY)

        composeRule.setContent {
            ClassTrackTheme {
                ScheduleScreen(viewModel = vm)
            }
        }

        // 1. Tap Gross Anatomy card -> add assignment -> verify faculty prefilled as teacher
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("event_card_anat-class-1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("event_card_anat-class-1").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        onEditableField("input_add_assignment").performScrollTo().performTextInput("Draw brachial plexus")
        composeRule.onNodeWithTag("button_add_assignment").performScrollTo().performClick()
        waitForCondition { vm.allAssignments.value.any { it.text == "Draw brachial plexus" } }
        val created = vm.allAssignments.value.first { it.text == "Draw brachial plexus" }
        assertEquals("Prof. R. Sengupta", created.teacher)
        val legacy = vm.allAssignments.value.first { it.id == "legacy-no-teacher" }
        assertNull(legacy.teacher)

        composeRule.onNodeWithTag("detail_close_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("class_detail_sheet").fetchSemanticsNodes().isEmpty()
        }

        // 2. Switch to Assignments tab via FloatingNavBar -> universal "+" stays available on Subject list
        composeRule.onNodeWithTag("nav_item_assignments").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("assignments_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fab_add_session").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("subject_card_gross anatomy").assertIsDisplayed()
        composeRule.onNodeWithTag("subject_card_pathology").assertIsDisplayed()

        // 3. Open Pathology subject -> "+" visible, default filter is Pending, newest date first
        composeRule.onNodeWithTag("subject_card_pathology").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("subject_screen_title").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(AssignmentFilter.PENDING, vm.uiState.value.assignmentFilter)
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_add_session").assertIsDisplayed()
        if (composeRule.onAllNodesWithTag("toggle_previous_assignments").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("toggle_previous_assignments").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("subject_assignment_card_legacy-no-teacher").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subject_assignment_card_path-done-1").assertDoesNotExist()

        // Tap "+" inside Subject screen -> open universal menu -> Add assignment (subject locked)
        composeRule.onNodeWithTag("fab_add_session").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("fab_menu_add_assignment").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("fab_menu_add_assignment").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("add_subject_assignment_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        onEditableField("input_new_assignment_text").performScrollTo().performTextInput("Stain hematology smear")
        composeRule.onNodeWithTag("button_save_new_assignment").performScrollTo().performClick()
        waitForCondition { vm.allAssignments.value.any { it.text == "Stain hematology smear" } }
        val manualCreated = vm.allAssignments.value.first { it.text == "Stain hematology smear" }
        assertNull(manualCreated.teacher)
        assertEquals("pathology", manualCreated.subjectKey)

        // Switch filter to All -> both pending and done appear with date headers
        composeRule.onNodeWithTag("filter_chip_all").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("subject_assignment_card_path-done-1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Tue, 3 Nov 2026").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sun, 1 Nov 2026").performScrollTo().assertIsDisplayed()

        // 4. Tap legacy assignment -> opens View mode -> tap Edit pencil -> edit text & teacher, clear deadline, Save
        composeRule.onNodeWithTag("subject_assignment_card_legacy-no-teacher").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("assignment_floating_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("button_edit_assignment").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("button_save_assignment").fetchSemanticsNodes().isNotEmpty()
        }
        onEditableField("input_assignment_text").performTextClearance()
        onEditableField("input_assignment_text").performTextInput("Updated pathology task")
        onEditableField("input_assignment_teacher").performTextInput("Dr. D. Sen")
        composeRule.onNodeWithTag("button_clear_deadline").performScrollTo().performClick()
        composeRule.onNodeWithTag("button_save_assignment").performClick()

        waitForCondition {
            val item = vm.allAssignments.value.find { it.id == "legacy-no-teacher" }
            item != null && item.text == "Updated pathology task" && item.teacher == "Dr. D. Sen" && item.deadline == null
        }

        composeRule.onNodeWithTag("button_edit_assignment").assertIsDisplayed()
        composeRule.runOnUiThread { vm.closeAssignmentDetail() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("assignment_floating_card").fetchSemanticsNodes().isEmpty()
        }

        // Delete the manually created assignment via edit mode + confirmation dialog
        composeRule.onNodeWithTag("subject_assignment_card_${manualCreated.id}").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("assignment_floating_card").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("button_edit_assignment").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("button_delete_assignment").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("button_delete_assignment").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("dialog_confirm_delete_assignment").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("dialog_confirm_delete_assignment").performClick()
        waitForCondition { vm.allAssignments.value.none { it.id == manualCreated.id } }

        // 5. Re-open legacy detail sheet and tap "Go to class day" -> switches to Schedule Day view on 2026-11-01
        composeRule.onNodeWithTag("subject_assignment_card_legacy-no-teacher").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("button_go_to_class_day").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("button_go_to_class_day").performScrollTo().performClick()

        waitForCondition {
            vm.uiState.value.viewMode == CalendarViewMode.DAY &&
                vm.uiState.value.selectedDate == LocalDate.of(2026, 11, 1)
        }
        assertFalse(vm.uiState.value.selectedAssignmentIdForDetail != null)
        composeRule.onNodeWithTag("day_schedule_title").assertIsDisplayed()
    }
}

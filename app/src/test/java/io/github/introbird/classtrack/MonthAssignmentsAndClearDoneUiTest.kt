package io.github.introbird.classtrack

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.data.repository.EventRepository
import io.github.introbird.classtrack.data.repository.HolidayRepository
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.ui.assignments.SubjectAssignmentsView
import io.github.introbird.classtrack.ui.schedule.AssignmentDateGroup
import io.github.introbird.classtrack.ui.schedule.AssignmentFilter
import io.github.introbird.classtrack.ui.schedule.MonthCalendarView
import io.github.introbird.classtrack.ui.schedule.PlannerTabMode
import io.github.introbird.classtrack.ui.schedule.PlannerView
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.schedule.components.HolidayBanner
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MonthAssignmentsAndClearDoneUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun waitForCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        assertTrue("Condition not met within ${timeoutMs}ms", condition())
    }

    @Test
    fun conflictDetectorIgnoresFaEventsForOverlapAndHolidayChecks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val eventRepo = EventRepository(db.timetableEventDao(), db.academicHolidayDao())
            val holidayRepo = HolidayRepository(db.academicHolidayDao())
            val detector = ConflictDetector(eventRepo, holidayRepo)

            val dateIso = "2026-11-23"
            holidayRepo.insertHoliday(
                AcademicHoliday(
                    id = "hol-u",
                    date = dateIso,
                    holidayName = "Break",
                    holidayType = HolidayType.UNIVERSITY
                )
            )
            val faExisting = TimetableEvent(
                id = "fa-1",
                date = dateIso,
                startTime = "09:00",
                endTime = "10:00",
                subject = "Pathology",
                eventType = EventType.EXAM,
                originSource = FaTopicCodec.ORIGIN_FA_FEED
            )
            val lecture = TimetableEvent(
                id = "lec-1",
                date = dateIso,
                startTime = "09:00",
                endTime = "10:00",
                subject = "Pharmacology",
                eventType = EventType.LECTURE
            )
            eventRepo.insertEvents(listOf(faExisting, lecture))

            // FA event is completely exempt from overlap and holiday warnings
            val faIncoming = faExisting.copy(id = "fa-2")
            assertTrue(detector.checkSingleEvent(faIncoming, excludeEventId = faIncoming.id).isEmpty())
            assertTrue(detector.detectConflicts(listOf(faIncoming)).isEmpty())

            // Lecture overlapping FA does NOT report TIME_OVERLAP against the FA event
            val newLecture = TimetableEvent(
                id = "lec-2",
                date = dateIso,
                startTime = "09:30",
                endTime = "10:30",
                subject = "Microbiology",
                eventType = EventType.LECTURE
            )
            val lecConflicts = detector.checkSingleEvent(newLecture, excludeEventId = newLecture.id)
            assertTrue(lecConflicts.any { it.type == ConflictDetector.ConflictType.EVENT_ON_HOLIDAY })
            assertTrue(lecConflicts.any { it.type == ConflictDetector.ConflictType.TIME_OVERLAP && it.existingEvent?.id == "lec-1" })
            assertFalse(lecConflicts.any { it.existingEvent?.id == "fa-1" })
        } finally {
            db.close()
        }
    }

    @Test
    fun scheduleViewModelClearDoneAssignmentsDeletesOnlyCompletedInSubject() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sample_seeded", true)
            .commit()

        val db = AppDatabase.getInstance(app)
        runBlocking {
            db.assignmentDao().getAllAssignments().first().forEach {
                db.assignmentDao().deleteAssignment(it)
            }
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "p-done-1",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = "2026-11-18",
                    text = "Done 1",
                    isDone = true
                )
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "p-pend-1",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = "2026-11-18",
                    text = "Pending 1",
                    isDone = false
                )
            )
            db.assignmentDao().insertAssignment(
                AssignmentItem(
                    id = "a-done-1",
                    subjectKey = "anatomy",
                    subject = "Anatomy",
                    date = "2026-11-18",
                    text = "Other subject done",
                    isDone = true
                )
            )
        }

        val vm = ScheduleViewModel(app)
        composeRule.waitForIdle()

        vm.clearDoneAssignmentsForSubject("pathology")
        waitForCondition {
            runBlocking {
                db.assignmentDao().getAllAssignments().first().none { it.id == "p-done-1" }
            }
        }

        val remainingIds = runBlocking {
            db.assignmentDao().getAllAssignments().first().map { it.id }.toSet()
        }
        assertEquals(setOf("p-pend-1", "a-done-1"), remainingIds)
    }

    @Test
    fun subjectAssignmentsViewClearDoneButtonHiddenWhenZero() {
        composeRule.setContent {
            ClassTrackTheme {
                SubjectAssignmentsView(
                    subjectName = "Pathology",
                    selectedFilter = AssignmentFilter.PENDING,
                    dateGroups = listOf(
                        AssignmentDateGroup(
                            date = "2026-11-18",
                            items = listOf(
                                AssignmentItem(
                                    id = "item-1",
                                    subjectKey = "pathology",
                                    subject = "Pathology",
                                    date = "2026-11-18",
                                    text = "Complete slide worksheet",
                                    isDone = false
                                )
                            )
                        )
                    ),
                    onBack = {},
                    onSelectFilter = {},
                    onToggleDone = {},
                    onAssignmentClick = {},
                    doneCount = 0,
                    onClearDone = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_clear_done_assignments").assertDoesNotExist()
    }

    @Test
    fun subjectAssignmentsViewClearDoneDialogInvokesCallbackOnConfirm() {
        var cleared = false

        composeRule.setContent {
            ClassTrackTheme {
                SubjectAssignmentsView(
                    subjectName = "Pathology",
                    selectedFilter = AssignmentFilter.ALL,
                    dateGroups = listOf(
                        AssignmentDateGroup(
                            date = "2026-11-18",
                            items = listOf(
                                AssignmentItem(
                                    id = "item-1",
                                    subjectKey = "pathology",
                                    subject = "Pathology",
                                    date = "2026-11-18",
                                    text = "Complete slide worksheet",
                                    isDone = true
                                )
                            )
                        )
                    ),
                    onBack = {},
                    onSelectFilter = {},
                    onToggleDone = {},
                    onAssignmentClick = {},
                    doneCount = 2,
                    onClearDone = { cleared = true }
                )
            }
        }

        composeRule.onNodeWithTag("btn_clear_done_assignments").assertIsDisplayed().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("confirm_clear_done_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Clear 2 completed assignments?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_done_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)
    }

    @Test
    fun monthCalendarViewDisplaysPendingDotAndDueAndGivenAssignmentsWithCheckbox() {
        val selectedDate = LocalDate.of(2026, 11, 20)
        var toggledId: String? = null

        val duePending = AssignmentItem(
            id = "due-1",
            subjectKey = "pathology",
            subject = "Pathology",
            date = "2026-11-18",
            text = "Finish hematology diagrams",
            isDone = false,
            deadline = "2026-11-20"
        )
        val givenDone = AssignmentItem(
            id = "given-done-1",
            subjectKey = "microbiology",
            subject = "Microbiology",
            date = "2026-11-20",
            text = "Gram stain record",
            isDone = true,
            deadline = null
        )
        val doneOnlyOtherDate = AssignmentItem(
            id = "done-other",
            subjectKey = "anatomy",
            subject = "Anatomy",
            date = "2026-11-25",
            text = "Old task",
            isDone = true,
            deadline = "2026-11-25"
        )

        composeRule.setContent {
            ClassTrackTheme {
                MonthCalendarView(
                    selectedDate = selectedDate,
                    allEvents = emptyList(),
                    holidays = emptyList(),
                    showCancelledEvents = false,
                    selectedEventTypeFilter = null,
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onSelectEventTypeFilter = {},
                    onSelectDate = {},
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onGoToToday = {},
                    onSwitchViewMode = {},
                    onClassClick = {},
                    onOpenSettings = {},
                    allAssignments = listOf(duePending, givenDone, doneOnlyOtherDate),
                    onToggleAssignmentDone = { toggledId = it.id },
                    onAssignmentClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Dot shown for 2026-11-18 and 2026-11-20 (pending deadline), hidden for 2026-11-25 (completed only)
        composeRule.onNodeWithTag("month_assignment_dot_2026-11-20", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("month_assignment_dot_2026-11-25", useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("month_content_list")
            .performScrollToNode(hasTestTag("month_due_assignment_due-1"))
        composeRule.onNodeWithTag("month_due_today_header").assertIsDisplayed()
        composeRule.onNodeWithTag("month_due_assignment_due-1").assertIsDisplayed()

        composeRule.onNodeWithTag("month_content_list")
            .performScrollToNode(hasTestTag("month_given_assignment_given-done-1"))
        composeRule.onNodeWithTag("month_given_today_header").assertIsDisplayed()
        composeRule.onNodeWithTag("month_given_assignment_given-done-1").assertIsDisplayed()

        composeRule.onNodeWithTag("month_assignment_checkbox_given-done-1").performClick()
        composeRule.waitForIdle()
        assertEquals("given-done-1", toggledId)
    }

    @Test
    fun holidayBannerShowsToggleOnlyForUniversityNoClassDay() {
        var toggled = false
        val universityHoliday = AcademicHoliday(
            id = "nc-1",
            date = "2026-11-21",
            holidayName = "College Foundation Day",
            holidayType = HolidayType.UNIVERSITY,
            notes = "Convocation"
        )
        val nationalHoliday = AcademicHoliday(
            id = "nat-1",
            date = "2026-11-22",
            holidayName = "National Day",
            holidayType = HolidayType.NATIONAL
        )

        composeRule.setContent {
            ClassTrackTheme {
                androidx.compose.foundation.layout.Column {
                    HolidayBanner(
                        holiday = universityHoliday,
                        showScheduledOnNoClassDays = false,
                        onToggleShowScheduledClasses = { toggled = true }
                    )
                    HolidayBanner(
                        holiday = nationalHoliday,
                        showScheduledOnNoClassDays = false,
                        onToggleShowScheduledClasses = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("btn_toggle_noclass_classes").let { nodes ->
            assertEquals(1, nodes.fetchSemanticsNodes().size)
        }
        composeRule.onNodeWithText("Show scheduled classes").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_toggle_noclass_classes").performClick()
        composeRule.waitForIdle()
        assertTrue(toggled)
    }

    @Test
    fun plannerViewShowsFaBadgeTitleSyllabusAndCountdownOnAssessmentsTab() {
        val futureDate = LocalDate.now().plusDays(4).toString()
        val faEvent = TimetableEvent(
            id = "fa-ui-1",
            date = futureDate,
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            topic = FaTopicCodec.encode("FA-1 Theory", "Cell Injury & Neoplasia"),
            venue = "Exam Hall A",
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )

        val syllabusEventState = androidx.compose.runtime.mutableStateOf<TimetableEvent?>(null)

        composeRule.setContent {
            ClassTrackTheme {
                PlannerView(
                    events = listOf(faEvent),
                    plannerMode = PlannerTabMode.ASSESSMENTS,
                    onSelectPlannerMode = {},
                    selectedDate = LocalDate.now(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    showCancelledEvents = false,
                    onClassClick = {},
                    onViewSyllabus = { syllabusEventState.value = it },
                    onSelectDate = {},
                    onSwitchViewMode = {},
                    onOpenSettings = {},
                    onEditEvent = {},
                    onToggleCancelEvent = {},
                    onDeleteEvent = {}
                )
                syllabusEventState.value?.let { selected ->
                    io.github.introbird.classtrack.ui.schedule.components.SyllabusDialog(
                        event = selected,
                        onDismiss = { syllabusEventState.value = null }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_fa_badge_fa-ui-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("FA-1 Theory").assertIsDisplayed()
        composeRule.onNodeWithText("Cell Injury & Neoplasia").assertDoesNotExist()
        composeRule.onNodeWithTag("assessment_urgency_block_fa-ui-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("4").assertIsDisplayed()
        composeRule.onNodeWithText("days").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_view_syllabus_fa-ui-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("syllabus_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Cell Injury & Neoplasia").assertIsDisplayed()
    }
}

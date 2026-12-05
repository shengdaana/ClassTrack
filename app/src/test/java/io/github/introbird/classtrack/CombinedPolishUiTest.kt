package io.github.introbird.classtrack

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.ui.assignments.AssignmentCard
import io.github.introbird.classtrack.ui.assignments.AssignmentsSubjectListView
import io.github.introbird.classtrack.ui.assignments.SubjectAssignmentsView
import io.github.introbird.classtrack.ui.common.AssignmentsNavIcon
import io.github.introbird.classtrack.ui.schedule.AssignmentDateGroup
import io.github.introbird.classtrack.ui.schedule.AssignmentFilter
import io.github.introbird.classtrack.ui.schedule.DayAgendaView
import io.github.introbird.classtrack.ui.schedule.PlannerTabMode
import io.github.introbird.classtrack.ui.schedule.PlannerView
import io.github.introbird.classtrack.ui.schedule.SubjectAssignmentSummary
import io.github.introbird.classtrack.ui.schedule.components.AssessmentCard
import io.github.introbird.classtrack.ui.settings.AgendaStyleSettingRow
import io.github.introbird.classtrack.ui.theme.AgendaStyle
import io.github.introbird.classtrack.ui.theme.AgendaStylePreference
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class CombinedPolishUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun onEditableField(tag: String) =
        composeRule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)))

    // GROUP A: AssignmentsNavIcon renders selected and unselected across all themes
    @Test
    fun assignmentsNavIconRendersSelectedAndUnselectedAcrossAllFourThemes() {
        val allThemes = listOf(
            AppThemes.ClassicLight,
            AppThemes.ClassicDark,
            AppThemes.CitrusPop,
            AppThemes.OceanDusk
        )
        composeRule.setContent {
            Column {
                allThemes.forEach { spec ->
                    ClassTrackTheme(themeSpec = spec) {
                        AssignmentsNavIcon(selected = true, tint = spec.navSelectedFg)
                        AssignmentsNavIcon(selected = false, tint = spec.navUnselectedFg)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("assignments_nav_icon").assertCountEquals(8)
        composeRule.onAllNodesWithTag("assignments_nav_icon_badge").assertCountEquals(8)
    }

    // GROUP B: Empty Day, Assignments, and Planner views render inside scrollable pull-to-refresh containers
    @Test
    fun emptyDayAssignmentsAndPlannerRenderInsideScrollableContainers() {
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight) {
                Column {
                    DayAgendaView(
                        selectedDate = LocalDate.of(2026, 11, 20),
                        events = emptyList(),
                        allEvents = emptyList(),
                        holidays = emptyList(),
                        searchQuery = "",
                        onSearchQueryChange = {},
                        selectedEventTypeFilter = null,
                        onSelectEventTypeFilter = {},
                        onSelectDate = {},
                        onSwipeWeek = {},
                        onSwitchViewMode = {},
                        onClassClick = {},
                        onOpenSettings = {},
                        isRefreshing = false,
                        onRefresh = {},
                        modifier = Modifier.weight(1f)
                    )
                    AssignmentsSubjectListView(
                        subjects = emptyList(),
                        onSubjectClick = {},
                        isRefreshing = false,
                        onRefresh = {},
                        modifier = Modifier.weight(1f)
                    )
                    PlannerView(
                        events = emptyList(),
                        plannerMode = PlannerTabMode.ASSESSMENTS,
                        onSelectPlannerMode = {},
                        selectedDate = LocalDate.of(2026, 11, 20),
                        searchQuery = "",
                        onSearchQueryChange = {},
                        showCancelledEvents = false,
                        onClassClick = {},
                        onSelectDate = {},
                        onSwitchViewMode = {},
                        onOpenSettings = {},
                        onEditEvent = {},
                        onToggleCancelEvent = {},
                        onDeleteEvent = {},
                        isRefreshing = false,
                        onRefresh = {},
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_agenda_list").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_agenda_card").assertIsDisplayed()
        composeRule.onNodeWithTag("assignments_subject_list").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_assignments_card").assertIsDisplayed()
        composeRule.onNodeWithTag("planner_lazy_list").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_assessments_card").assertIsDisplayed()
    }

    // GROUP C: AssignmentCard student view/edit/save/discard + read-only feed assignment
    @Test
    fun assignmentCardStudentSupportsViewEditSaveAndDiscard() {
        val today = LocalDate.now()
        val studentItem = AssignmentItem(
            id = "stu-1",
            subjectKey = "pathology",
            subject = "Pathology",
            date = today.toString(),
            text = "Draw blood smear diagrams",
            isDone = false,
            teacher = "Dr. Sen",
            deadline = today.toString()
        )
        var currentItem by mutableStateOf(studentItem)
        var savedText: String? = null
        var toggledCount = 0
        var jumpedDate: String? = null
        var dismissed = false

        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight) {
                AssignmentCard(
                    assignment = currentItem,
                    onDismiss = { dismissed = true },
                    onSave = { text, teacher, deadline, isDone, attachments ->
                        savedText = text
                        currentItem = currentItem.copy(
                            text = text,
                            teacher = teacher,
                            deadline = deadline,
                            isDone = isDone,
                            attachments = attachments
                        )
                    },
                    onToggleDone = { toggledCount++ },
                    onDelete = {},
                    onGoToClassDay = { jumpedDate = it },
                    onShowNotice = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assignment_floating_card").assertIsDisplayed()
        composeRule.onNodeWithTag("assignment_due_chip").assertIsDisplayed()
        composeRule.onNodeWithText("Today").assertIsDisplayed()

        composeRule.onNodeWithTag("button_toggle_done_pill").performClick()
        assertEquals(1, toggledCount)

        composeRule.onNodeWithTag("button_go_to_class_day").performScrollTo().performClick()
        assertEquals(today.toString(), jumpedDate)

        // Enter Edit mode via 36dp pencil button
        composeRule.onNodeWithTag("button_edit_assignment").performClick()
        composeRule.waitForIdle()
        onEditableField("input_assignment_text").performTextClearance()
        onEditableField("input_assignment_text").performTextInput("Updated smear task")

        // Save returns to view mode with updated callback
        composeRule.onNodeWithTag("button_save_assignment").performClick()
        composeRule.waitForIdle()
        assertEquals("Updated smear task", savedText)

        // Re-enter edit mode, dirty text, trigger Back on the Dialog -> "Discard changes?"
        composeRule.onNodeWithTag("button_edit_assignment").performClick()
        composeRule.waitForIdle()
        onEditableField("input_assignment_text").performTextClearance()
        onEditableField("input_assignment_text").performTextInput("Unsaved edit")
        composeRule.runOnUiThread {
            @Suppress("DEPRECATION")
            ShadowDialog.getLatestDialog().onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithTag("dialog_confirm_discard_assignment").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun assignmentCardFeedAssignmentHidesEditAndShowsPostedByNote() {
        val feedItem = AssignmentItem(
            id = "feed|f1",
            subjectKey = "pharmacology",
            subject = "Pharmacology",
            date = "2026-11-20",
            text = "Read autonomic pharmacology table",
            isDone = false
        )
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.OceanDusk) {
                AssignmentCard(
                    assignment = feedItem,
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> },
                    onToggleDone = {},
                    onDelete = {},
                    onGoToClassDay = {},
                    onShowNotice = {},
                    postedBy = "Dr. Nair"
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_edit_assignment").assertDoesNotExist()
        composeRule.onNodeWithTag("assignment_detail_posted_by").assertIsDisplayed()
        composeRule.onNodeWithText("From Dr. Nair").assertIsDisplayed()
        composeRule.onNodeWithTag("feed_assignment_readonly_note").assertIsDisplayed()
        composeRule.onNodeWithText("Posted by Dr. Nair. You can tick it done.").assertIsDisplayed()
    }

    @Test
    fun assignmentCardOffersEditForStudentButNotForFeedAssignment() {
        var selected by mutableStateOf(
            AssignmentItem(
                id = "feed|readonly_1",
                subjectKey = "anatomy",
                subject = "Anatomy",
                date = "2026-11-20",
                text = "Feed assignment stays read-only",
                isDone = false
            )
        )
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.OceanDusk) {
                AssignmentCard(
                    assignment = selected,
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> },
                    onToggleDone = {},
                    onDelete = {},
                    onGoToClassDay = {},
                    onShowNotice = {},
                    postedBy = "Anatomy Dept"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_edit_assignment").assertDoesNotExist()

        selected = AssignmentItem(
            id = "student-editable-1",
            subjectKey = "anatomy",
            subject = "Anatomy",
            date = "2026-11-20",
            text = "Student assignment stays editable",
            isDone = false
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_edit_assignment").assertIsDisplayed()
    }

    // GROUP D: Compact PlannerAssessmentCard ("View syllabus" only when syllabus exists) + AssessmentCard sheet + Remind me toggle
    @Test
    fun plannerAssessmentCardIsCompactAndViewSyllabusOpensSheetWithReminderToggle() {
        val futureDate = LocalDate.now().plusDays(4).toString()
        val faWithSyllabus = TimetableEvent(
            id = "fa-poly",
            date = futureDate,
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pharmacology",
            topic = FaTopicCodec.encode("FA-2 Exam", "Autonomic;Cardiovascular;Renal;Endocrine"),
            venue = "Hall B",
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        val faNoSyllabus = TimetableEvent(
            id = "fa-empty",
            date = futureDate,
            startTime = "14:00",
            endTime = "15:00",
            subject = "Anatomy",
            topic = FaTopicCodec.encode("FA-3 Practical", ""),
            venue = "",
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        var syllabusEvent by mutableStateOf<TimetableEvent?>(null)
        var openedEvent by mutableStateOf<TimetableEvent?>(null)
        var remindEnabled by mutableStateOf(true)
        var openedSettings = false

        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.CitrusPop) {
                PlannerView(
                    events = listOf(faWithSyllabus, faNoSyllabus),
                    plannerMode = PlannerTabMode.ASSESSMENTS,
                    onSelectPlannerMode = {},
                    selectedDate = LocalDate.now(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    showCancelledEvents = false,
                    onClassClick = { openedEvent = it },
                    onViewSyllabus = { syllabusEvent = it },
                    onSelectDate = {},
                    onSwitchViewMode = {},
                    onOpenSettings = {},
                    onEditEvent = {},
                    onToggleCancelEvent = {},
                    onDeleteEvent = {}
                )
                syllabusEvent?.let { selected ->
                    io.github.introbird.classtrack.ui.schedule.components.SyllabusDialog(
                        event = selected,
                        onDismiss = { syllabusEvent = null }
                    )
                }
                openedEvent?.let { selected ->
                    AssessmentCard(
                        event = selected,
                        isReminderEnabled = remindEnabled,
                        isMasterAssessmentsEnabled = true,
                        onToggleReminder = { remindEnabled = it },
                        onDismiss = { openedEvent = null },
                        onOpenNotificationSettings = { openedSettings = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Compact card: syllabus is NOT rendered inline on the card
        composeRule.onNodeWithText("Autonomic").assertDoesNotExist()
        composeRule.onNodeWithText("Cardiovascular").assertDoesNotExist()
        composeRule.onNodeWithText("Endocrine").assertDoesNotExist()

        // "View syllabus" button shown ONLY on card that has a syllabus
        composeRule.onNodeWithTag("btn_view_syllabus_fa-poly").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_view_syllabus_fa-empty").assertDoesNotExist()

        // Tap "View syllabus" -> compact SyllabusDialog opens (NOT AssessmentCard sheet)
        composeRule.onNodeWithTag("btn_view_syllabus_fa-poly").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("syllabus_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("assessment_floating_card").assertDoesNotExist()
        composeRule.onNodeWithText("Autonomic").assertIsDisplayed()
        composeRule.onNodeWithText("Endocrine").assertIsDisplayed()
        composeRule.onNodeWithTag("syllabus_dialog_close_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("syllabus_dialog").assertDoesNotExist()

        // Tap the card itself -> AssessmentCard detail sheet opens
        composeRule.onNodeWithTag("event_card_fa-poly").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("assessment_floating_card").assertIsDisplayed()
        composeRule.onNodeWithTag("assessment_card_tag").assertIsDisplayed()
        composeRule.onNodeWithTag("button_edit_assignment").assertDoesNotExist()

        // Toggle per-FA "Remind me" switch off
        composeRule.onNodeWithTag("assessment_card_remind_switch").assertIsOn().performClick()
        composeRule.waitForIdle()
        assertEquals(false, remindEnabled)
        composeRule.onNodeWithTag("assessment_card_remind_switch").assertIsOff()
    }

    @Test
    fun assessmentCardMutedMasterAlertsShowsTurnOnInSettingsAction() {
        val futureDate = LocalDate.now().plusDays(2).toString()
        val faEvent = TimetableEvent(
            id = "fa-muted",
            date = futureDate,
            startTime = "12:00",
            endTime = "13:00",
            subject = "Chemistry",
            topic = FaTopicCodec.encode("Midterm", "Thermodynamics"),
            venue = "Hall C",
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED,
            examKind = "Midterm"
        )
        var settingsOpened = false
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.OceanDusk) {
                AssessmentCard(
                    event = faEvent,
                    isReminderEnabled = true,
                    isMasterAssessmentsEnabled = false,
                    onToggleReminder = {},
                    onDismiss = {},
                    onOpenNotificationSettings = { settingsOpened = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assessment_card_remind_switch").assertIsOff()
        composeRule.onNodeWithTag("btn_assessment_turn_on_settings").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(settingsOpened)
    }

    // GROUP G: Assignments & Subject detail views render cleanly across all 4 themes
    @Test
    fun assignmentsViewsRenderAlignedCardsAndPillsAcrossAllFourThemes() {
        val sampleSummary = SubjectAssignmentSummary(
            subjectKey = "pathology",
            displaySubject = "Pathology",
            pendingCount = 1,
            doneCount = 1,
            primaryFeedPostedBy = "Pathology Dept"
        )
        val item = AssignmentItem(
            id = "feed|g1",
            subjectKey = "pathology",
            subject = "Pathology",
            date = "2026-11-20",
            text = "Prepare slide notes",
            isDone = false
        )
        var activeTheme by mutableStateOf(AppThemes.ClassicLight)

        composeRule.setContent {
            ClassTrackTheme(themeSpec = activeTheme) {
                Column {
                    AssignmentsSubjectListView(
                        subjects = listOf(sampleSummary),
                        onSubjectClick = {},
                        modifier = Modifier.weight(1f)
                    )
                    SubjectAssignmentsView(
                        subjectName = "Pathology",
                        selectedFilter = AssignmentFilter.PENDING,
                        dateGroups = listOf(AssignmentDateGroup("2026-11-20", listOf(item))),
                        onBack = {},
                        onSelectFilter = {},
                        onToggleDone = {},
                        onAssignmentClick = {},
                        assignmentPostedByMap = mapOf("feed|g1" to "Pathology Dept"),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        listOf(
            AppThemes.ClassicLight,
            AppThemes.ClassicDark,
            AppThemes.CitrusPop,
            AppThemes.OceanDusk
        ).forEach { themeSpec ->
            composeRule.runOnUiThread { activeTheme = themeSpec }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("subject_card_pathology").assertIsDisplayed()
            composeRule.onNodeWithTag("filter_chip_pending").assertIsDisplayed()
            composeRule.onNodeWithTag("subject_assignment_card_feed|g1").assertIsDisplayed()
        }
    }

    @Test
    fun openSourceLicencesScreenRendersLibrariesAndNavigatesBack() {
        var backTapped = false
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight) {
                io.github.introbird.classtrack.ui.settings.OpenSourceLicencesScreen(
                    onNavigateBack = { backTapped = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_open_source_licences").assertIsDisplayed()
        composeRule.onNodeWithTag("card_classtrack_gpl_header").assertIsDisplayed()
        composeRule.onNodeWithTag("licence_card_jetpack_compose_ui").assertIsDisplayed()
        composeRule.onNodeWithTag("licences_back_button").performClick()
        assertTrue(backTapped)
    }

    @Test
    fun dayAgendaViewShowsInlineTimeRangeWithoutUntilOrLeftColumn() {
        val sampleDate = LocalDate.of(2026, 11, 18)
        val timedClass = TimetableEvent(
            id = "day-inline-1",
            date = sampleDate.toString(),
            startTime = "08:00",
            endTime = "09:00",
            subject = "Anatomy",
            topic = "Practical / SGL",
            venue = "LH-1",
            eventType = EventType.PRACTICAL
        )
        val openEndedClass = TimetableEvent(
            id = "day-inline-2",
            date = sampleDate.toString(),
            startTime = "11:00",
            endTime = "",
            subject = "Pathology",
            eventType = EventType.LECTURE
        )
        var use24Hour by mutableStateOf(false)

        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight, use24HourFormat = use24Hour) {
                DayAgendaView(
                    selectedDate = sampleDate,
                    events = listOf(timedClass, openEndedClass),
                    allEvents = listOf(timedClass, openEndedClass),
                    holidays = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    selectedEventTypeFilter = null,
                    onSelectEventTypeFilter = {},
                    onSelectDate = {},
                    onSwipeWeek = {},
                    onSwitchViewMode = {},
                    onClassClick = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("day_agenda_list").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("event_time_range_day-inline-1", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("day_agenda_list")
            .performScrollToNode(hasTestTag("event_item_row_day-inline-1"))
        composeRule.onNodeWithTag("event_time_range_day-inline-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("8:00 – 9:00 AM · LH-1")
        composeRule.onAllNodesWithText("8:00 – 9:00 AM · LH-1", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("8:00 AM", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Until", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Practical / SGL", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("day_agenda_list")
            .performScrollToNode(hasTestTag("event_item_row_day-inline-2"))
        composeRule.onNodeWithTag("event_time_range_day-inline-2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("11:00 AM")
        composeRule.onAllNodesWithText("11:00 AM", useUnmergedTree = true).assertCountEquals(1)

        composeRule.runOnUiThread { use24Hour = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_agenda_list")
            .performScrollToNode(hasTestTag("event_item_row_day-inline-1"))
        composeRule.onNodeWithTag("event_time_range_day-inline-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("08:00 – 09:00 · LH-1")
        composeRule.onAllNodesWithText("08:00 – 09:00 · LH-1", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("08:00", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Until", substring = true, useUnmergedTree = true).assertDoesNotExist()

        composeRule.onNodeWithTag("day_agenda_list")
            .performScrollToNode(hasTestTag("event_item_row_day-inline-2"))
        composeRule.onNodeWithTag("event_time_range_day-inline-2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("11:00")
        composeRule.onAllNodesWithText("11:00", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun lastCheckReportDialogShowsLatestBreakdownAndCheckHistoryList() {
        val now = 1_763_600_000_000L
        val report = io.github.introbird.classtrack.domain.feed.FeedCheckReport(
            checkedAtMillis = now,
            triggerLabel = "App opened",
            summaryLine = "Manifest & 1 feeds checked · Up to date",
            entries = listOf(
                io.github.introbird.classtrack.domain.feed.FeedDiagnosticEntry(
                    feedLabel = "Timetable",
                    feedKind = "timetable",
                    hostOnly = "example.org",
                    httpStatus = 200,
                    bytesDownloaded = 1024,
                    rowsParsed = 12,
                    installedVersion = 3,
                    manifestVersion = 3,
                    outcome = "Up to date (v3)"
                )
            )
        )
        val history = listOf(
            io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry(
                checkedAtMillis = now,
                triggerLabel = "App opened",
                outcomeSummary = "Manifest & 1 feeds checked · Up to date",
                durationMs = 240L
            ),
            io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry(
                checkedAtMillis = now - 3_600_000L,
                triggerLabel = "Background",
                outcomeSummary = "Updated · 1 assignment updated",
                durationMs = 1250L
            )
        )
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight) {
                io.github.introbird.classtrack.ui.settings.LastCheckReportDialog(
                    report = report,
                    history = history,
                    onDismiss = {},
                    onCopied = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_entry_timetable").assertIsDisplayed()
        composeRule.onNodeWithTag("section_recent_check_history").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recent checks (2/30)").assertIsDisplayed()
        composeRule.onNodeWithTag("check_history_row_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("check_history_row_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dayAgendaViewIconTimelineShowsIconsLettersConnectorUntilLastAndPreservesPill() {
        val sampleDate = LocalDate.of(2026, 11, 18)
        val shortPosting = TimetableEvent(
            id = "tl-0",
            date = sampleDate.toString(),
            startTime = "07:00",
            endTime = "07:45",
            subject = "OBG-1 Posting",
            eventType = EventType.PRACTICAL,
            seriesId = "posting|obg0"
        )
        val matchedEvent = TimetableEvent(
            id = "tl-1",
            date = sampleDate.toString(),
            startTime = "08:00",
            endTime = "09:00",
            subject = "Anatomy",
            eventType = EventType.LECTURE
        )
        val unmatchedEvent = TimetableEvent(
            id = "tl-2",
            date = sampleDate.toString(),
            startTime = "09:15",
            endTime = "10:15",
            subject = "Zymology",
            eventType = EventType.SEMINAR
        )
        val longTitlePosting = TimetableEvent(
            id = "tl-3",
            date = sampleDate.toString(),
            startTime = "10:30",
            endTime = "12:00",
            subject = "Obstetrics & Gynaecology",
            eventType = EventType.PRACTICAL,
            seriesId = "posting|obg1"
        )

        composeRule.setContent {
            ClassTrackTheme(
                themeSpec = AppThemes.ClassicLight,
                use24HourFormat = false,
                agendaStyle = AgendaStyle.ICON_TIMELINE
            ) {
                DayAgendaView(
                    selectedDate = sampleDate,
                    events = listOf(shortPosting, matchedEvent, unmatchedEvent, longTitlePosting),
                    allEvents = listOf(shortPosting, matchedEvent, unmatchedEvent, longTitlePosting),
                    holidays = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    selectedEventTypeFilter = null,
                    onSelectEventTypeFilter = {},
                    onSelectDate = {},
                    onSwipeWeek = {},
                    onSwitchViewMode = {},
                    onClassClick = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("day_agenda_list").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_tl-0"))
        val shortPostingBounds = composeRule.onNodeWithTag("event_posting_badge_tl-0", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Posting")
            .getUnclippedBoundsInRoot()

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_tl-1"))
        composeRule.onNodeWithTag("agenda_icon_circle_tl-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_icon_glyph_tl-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_timeline_line_tl-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("event_type_pill_tl-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Lecture")

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_tl-2"))
        composeRule.onNodeWithTag("agenda_icon_letter_tl-2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Z")
        composeRule.onNodeWithTag("agenda_timeline_line_tl-2", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_tl-3"))
        composeRule.onNodeWithTag("agenda_icon_glyph_tl-3", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_timeline_line_tl-3", useUnmergedTree = true).assertDoesNotExist()
        val pillBounds = composeRule.onNodeWithTag("event_posting_badge_tl-3", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Posting")
            .getUnclippedBoundsInRoot()
        val longTitleBounds = composeRule.onNodeWithText("Obstetrics & Gynaecology", useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val shortWidth = shortPostingBounds.right - shortPostingBounds.left
        val longWidth = pillBounds.right - pillBounds.left
        val shortHeight = shortPostingBounds.bottom - shortPostingBounds.top
        val longHeight = pillBounds.bottom - pillBounds.top
        assertTrue("Expected longWidth ($longWidth) > 16.dp", longWidth > 16.dp)
        assertEquals(shortWidth.value, longWidth.value, 0.5f)
        assertEquals(shortHeight.value, longHeight.value, 0.5f)
        assertTrue("Expected non-overlapping bounds: titleRight=${longTitleBounds.right}, pillLeft=${pillBounds.left}", longTitleBounds.right <= pillBounds.left)
    }

    @Test
    fun dayAgendaViewAccentBarHidesIconsAndSupportsLongTitleCancelledAndExamCards() {
        val sampleDate = LocalDate.of(2026, 11, 18)
        val longLecture = TimetableEvent(
            id = "ab-1",
            date = sampleDate.toString(),
            startTime = "08:00",
            endTime = "09:00",
            subject = "Obstetrics & Gynaecology",
            eventType = EventType.LECTURE
        )
        val cancelledLab = TimetableEvent(
            id = "ab-2",
            date = sampleDate.toString(),
            startTime = "10:00",
            endTime = "11:00",
            subject = "Biochemistry",
            eventType = EventType.PRACTICAL,
            isCancelled = true
        )
        val examEvent = TimetableEvent(
            id = "ab-3",
            date = sampleDate.toString(),
            startTime = "14:00",
            endTime = "16:00",
            subject = "Pathology",
            topic = FaTopicCodec.encode("Term Assessment", "Hematology"),
            eventType = EventType.EXAM
        )
        val shortLecture = TimetableEvent(
            id = "ab-4",
            date = sampleDate.toString(),
            startTime = "16:30",
            endTime = "17:30",
            subject = "ENT",
            eventType = EventType.LECTURE
        )

        composeRule.setContent {
            ClassTrackTheme(
                themeSpec = AppThemes.OceanDusk,
                use24HourFormat = true,
                agendaStyle = AgendaStyle.ACCENT_BAR
            ) {
                DayAgendaView(
                    selectedDate = sampleDate,
                    events = listOf(longLecture, cancelledLab, examEvent, shortLecture),
                    allEvents = listOf(longLecture, cancelledLab, examEvent, shortLecture),
                    holidays = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    selectedEventTypeFilter = null,
                    onSelectEventTypeFilter = {},
                    onSelectDate = {},
                    onSwipeWeek = {},
                    onSwitchViewMode = {},
                    onClassClick = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("day_agenda_list").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_ab-4"))
        val shortLecturePillBounds = composeRule.onNodeWithTag("event_type_pill_ab-4", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Lecture")
            .getUnclippedBoundsInRoot()

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_ab-1"))
        composeRule.onNodeWithTag("agenda_accent_bar_ab-1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_icon_rail_ab-1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("agenda_icon_circle_ab-1", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("event_time_range_ab-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("08:00 – 09:00")
        val lecturePillBounds = composeRule.onNodeWithTag("event_type_pill_ab-1", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Lecture")
            .getUnclippedBoundsInRoot()
        val longLectureTitleBounds = composeRule.onNodeWithText("Obstetrics & Gynaecology", useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val shortLectureWidth = shortLecturePillBounds.right - shortLecturePillBounds.left
        val longLectureWidth = lecturePillBounds.right - lecturePillBounds.left
        val shortLectureHeight = shortLecturePillBounds.bottom - shortLecturePillBounds.top
        val longLectureHeight = lecturePillBounds.bottom - lecturePillBounds.top
        assertTrue("Expected longLectureWidth ($longLectureWidth) > 16.dp", longLectureWidth > 16.dp)
        assertEquals(shortLectureWidth.value, longLectureWidth.value, 0.5f)
        assertEquals(shortLectureHeight.value, longLectureHeight.value, 0.5f)
        assertTrue("Expected non-overlapping bounds: titleRight=${longLectureTitleBounds.right}, pillLeft=${lecturePillBounds.left}", longLectureTitleBounds.right <= lecturePillBounds.left)

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_ab-2"))
        composeRule.onNodeWithTag("agenda_accent_bar_ab-2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("event_card_ab-2", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("day_agenda_list").performScrollToNode(hasTestTag("event_item_row_ab-3"))
        composeRule.onNodeWithTag("agenda_accent_bar_ab-3", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("event_fa_badge_ab-3", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_view_syllabus_ab-3", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun agendaStyleSettingRowSwitchesLiveAndLegacyPreferenceMigratesOnce() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_agenda_style_migration", Context.MODE_PRIVATE)
        prefs.edit().clear().putBoolean(AgendaStylePreference.KEY_LEGACY_SHOW_SUBJECT_ICONS, false).commit()

        val migrated = AgendaStylePreference.readAndMigrateOnce(prefs)
        assertEquals(AgendaStyle.ACCENT_BAR, migrated)
        assertEquals(AgendaStyle.ACCENT_BAR.prefValue, prefs.getString(AgendaStylePreference.KEY_AGENDA_STYLE, null))
        assertEquals(false, prefs.contains(AgendaStylePreference.KEY_LEGACY_SHOW_SUBJECT_ICONS))

        var selectedStyle by mutableStateOf(AgendaStyle.ICON_TIMELINE)
        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.ClassicLight, agendaStyle = selectedStyle) {
                AgendaStyleSettingRow(
                    selectedStyle = selectedStyle,
                    onSelectStyle = { selectedStyle = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("agenda_style_option_icon_timeline").assertIsSelected().assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_style_check_icon_timeline", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("agenda_style_option_accent_bar").performClick()
        composeRule.waitForIdle()

        assertEquals(AgendaStyle.ACCENT_BAR, selectedStyle)
        composeRule.onNodeWithTag("agenda_style_option_accent_bar").assertIsSelected()
        composeRule.onNodeWithTag("agenda_style_check_accent_bar", useUnmergedTree = true).assertIsDisplayed()
    }
}

package io.github.introbird.classtrack

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.ui.schedule.PlannerTabMode
import io.github.introbird.classtrack.ui.schedule.PlannerView
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class AssessmentCardCircleBadgeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun plannerAssessmentCards_showCircleBadgesCountdownLabelsExamPillsVenueAndViewSyllabusButton() {
        val today = LocalDate.now()
        val events = listOf(
            TimetableEvent(
                id = "ex-today",
                date = today.toString(),
                startTime = "23:50",
                endTime = "23:59",
                subject = "Anatomy",
                topic = FaTopicCodec.encode("Spotters", "Upper Limb;Thorax"),
                venue = "Dissection Hall",
                eventType = EventType.EXAM,
                examKind = "FA"
            ),
            TimetableEvent(
                id = "ex-1day",
                date = today.plusDays(1).toString(),
                startTime = "09:00",
                endTime = "10:00",
                subject = "Pathology",
                topic = FaTopicCodec.encode("Internal Assessment 1", "Inflammation"),
                venue = "Lecture Hall 2",
                eventType = EventType.EXAM,
                examKind = "Internal"
            ),
            TimetableEvent(
                id = "ex-7days",
                date = today.plusDays(7).toString(),
                startTime = "10:30",
                endTime = "12:30",
                subject = "Pharmacology",
                topic = FaTopicCodec.encode("Model Exam", ""),
                venue = "Main Auditorium",
                eventType = EventType.EXAM,
                examKind = "Model"
            ),
            TimetableEvent(
                id = "ex-past",
                date = today.minusDays(2).toString(),
                startTime = "09:00",
                endTime = "10:00",
                subject = "Microbiology",
                topic = FaTopicCodec.encode("FA-0", ""),
                venue = "Lab 1",
                eventType = EventType.EXAM,
                examKind = "FA"
            )
        )

        var viewedSyllabusId: String? = null

        composeRule.setContent {
            ClassTrackTheme(themeSpec = AppThemes.OceanDusk) {
                PlannerView(
                    events = events,
                    plannerMode = PlannerTabMode.ASSESSMENTS,
                    onSelectPlannerMode = {},
                    selectedDate = today,
                    searchQuery = "",
                    onSearchQueryChange = {},
                    showCancelledEvents = false,
                    onClassClick = {},
                    onViewSyllabus = { viewedSyllabusId = it.id },
                    onSelectDate = {},
                    onSwitchViewMode = {},
                    onOpenSettings = {},
                    onEditEvent = {},
                    onToggleCancelEvent = {},
                    onDeleteEvent = {}
                )
            }
        }

        composeRule.waitForIdle()

        // 1-day stacked badge ("1" + "day"), Internal pill, venue, no inline syllabus text
        composeRule.onNodeWithTag("assessment_urgency_block_ex-1day", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("day", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Internal", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Lecture Hall 2", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("Inflammation", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag("btn_view_syllabus_ex-1day").assertIsDisplayed().performClick()
        assertEquals("ex-1day", viewedSyllabusId)

        // 7-day card ("7" + "days", Model pill, no syllabus button when syllabus empty)
        composeRule.onNodeWithTag("planner_lazy_list")
            .performScrollToNode(hasTestTag("event_card_ex-7days"))
        composeRule.onNodeWithText("7", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("days", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Model", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Main Auditorium", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_view_syllabus_ex-7days").assertDoesNotExist()

        // Past exam inside "Show previous" renders neutral "Past" circle badge
        composeRule.onNodeWithTag("planner_lazy_list")
            .performScrollToNode(hasTestTag("toggle_previous_assessments"))
        composeRule.onNodeWithTag("toggle_previous_assessments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_lazy_list")
            .performScrollToNode(hasTestTag("event_card_ex-past"))
        composeRule.onNodeWithTag("assessment_urgency_block_ex-past", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Past", useUnmergedTree = true).assertIsDisplayed()
    }
}

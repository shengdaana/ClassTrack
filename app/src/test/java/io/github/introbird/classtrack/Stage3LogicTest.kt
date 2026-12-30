package io.github.introbird.classtrack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.domain.common.AssessmentUrgencyHelper
import io.github.introbird.classtrack.domain.common.ShowPreviousHelper
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.min

class Stage3LogicTest {

    private fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = fg.luminance()
        val l2 = bg.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }

    @Test
    fun urgencyColors_meetWcagAaContrastAcrossAllFourThemes() {
        val allThemes = listOf(
            AppThemes.ClassicLight,
            AppThemes.ClassicDark,
            AppThemes.CitrusPop,
            AppThemes.OceanDusk
        )
        for (theme in allThemes) {
            val safe = contrastRatio(theme.urgencySafeFg, theme.urgencySafeBg)
            val soon = contrastRatio(theme.urgencySoonFg, theme.urgencySoonBg)
            val urgent = contrastRatio(theme.urgencyUrgentFg, theme.urgencyUrgentBg)
            assertTrue("${theme.id} safe contrast $safe < 4.5", safe >= 4.5f)
            assertTrue("${theme.id} soon contrast $soon < 4.5", soon >= 4.5f)
            assertTrue("${theme.id} urgent contrast $urgent < 4.5", urgent >= 4.5f)
        }
    }

    @Test
    fun urgencyHelper_classifiesRangesAndRunningNowAccurately() {
        val today = LocalDate.of(2026, 12, 29)
        val now = LocalTime.of(9, 30)

        val past = AssessmentUrgencyHelper.classify(today.minusDays(1).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.PAST, past.urgency)
        assertEquals("Past", past.primaryText)

        val runningNow = AssessmentUrgencyHelper.classify(today.toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.URGENT, runningNow.urgency)
        assertTrue(runningNow.isRunningNow)
        assertEquals("Now", runningNow.primaryText)

        val laterToday = AssessmentUrgencyHelper.classify(today.toString(), "11:00", "12:00", today, now)!!
        assertEquals(AssessmentUrgency.URGENT, laterToday.urgency)
        assertFalse(laterToday.isRunningNow)
        assertEquals("Today", laterToday.primaryText)

        val oneDay = AssessmentUrgencyHelper.classify(today.plusDays(1).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.URGENT, oneDay.urgency)
        assertEquals("1", oneDay.primaryText)
        assertEquals("day", oneDay.secondaryText)

        val twoDays = AssessmentUrgencyHelper.classify(today.plusDays(2).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.URGENT, twoDays.urgency)
        assertEquals("2", twoDays.primaryText)

        val threeDays = AssessmentUrgencyHelper.classify(today.plusDays(3).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.SOON, threeDays.urgency)

        val fourDays = AssessmentUrgencyHelper.classify(today.plusDays(4).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.SOON, fourDays.urgency)

        val fiveDays = AssessmentUrgencyHelper.classify(today.plusDays(5).toString(), "09:00", "10:00", today, now)!!
        assertEquals(AssessmentUrgency.SAFE, fiveDays.urgency)
        assertEquals("5", fiveDays.primaryText)
        assertEquals("days", fiveDays.secondaryText)
    }

    @Test
    fun showPrevious_partitionsAssessmentsAfterExamDay() {
        val today = LocalDate.of(2026, 12, 29)
        fun exam(id: String, date: String) = TimetableEvent(
            id = id,
            date = date,
            startTime = "09:00",
            endTime = "10:00",
            subject = "Anatomy",
            eventType = EventType.EXAM
        )
        val result = ShowPreviousHelper.partitionAssessments(
            events = listOf(
                exam("yesterday", today.minusDays(1).toString()),
                exam("today", today.toString()),
                exam("future", today.plusDays(3).toString())
            ),
            today = today
        )
        assertEquals(listOf("today", "future"), result.current.map { it.id })
        assertEquals(listOf("yesterday"), result.previous.map { it.id })
    }

    @Test
    fun showPrevious_partitionsAssignmentsAndKeepsNoDeadlineInCurrent() {
        val today = LocalDate.of(2026, 12, 29)
        fun assignment(id: String, deadline: String?) = AssignmentItem(
            id = id,
            subjectKey = "anatomy",
            subject = "Anatomy",
            date = today.minusDays(10).toString(),
            text = "Task $id",
            deadline = deadline
        )
        val result = ShowPreviousHelper.partitionAssignments(
            assignments = listOf(
                assignment("past-dl", today.minusDays(1).toString()),
                assignment("today-dl", today.toString()),
                assignment("future-dl", today.plusDays(2).toString()),
                assignment("no-dl", null)
            ),
            today = today
        )
        assertEquals(listOf("today-dl", "future-dl", "no-dl"), result.current.map { it.id })
        assertEquals(listOf("past-dl"), result.previous.map { it.id })
    }

    @Test
    fun showPrevious_partitionsRemindersByDateAndTime() {
        val today = LocalDate.of(2026, 12, 29)
        val nowTime = LocalTime.of(14, 0)
        fun rem(id: String, date: String, time: String) = PersonalReminder(
            id = id,
            title = "Rem $id",
            date = date,
            time = time
        )
        val result = ShowPreviousHelper.partitionReminders(
            reminders = listOf(
                rem("yesterday", today.minusDays(1).toString(), "23:00"),
                rem("earlier-today", today.toString(), "13:59"),
                rem("later-today", today.toString(), "15:00"),
                rem("tomorrow", today.plusDays(1).toString(), "08:00")
            ),
            nowDate = today,
            nowTime = nowTime
        )
        assertEquals(listOf("later-today", "tomorrow"), result.current.map { it.id })
        assertEquals(listOf("yesterday", "earlier-today"), result.previous.map { it.id })
    }

    @Test
    fun showPrevious_partitionsAnnouncementsWith30DayArchiveRule() {
        assertEquals(30L, ShowPreviousHelper.ANNOUNCEMENT_READ_ARCHIVE_DAYS)
        val today = LocalDate.of(2026, 12, 29)
        fun ann(id: String, date: String, expires: String? = null) = FeedAnnouncement(
            id = id,
            date = date,
            title = "Ann $id",
            body = "Body",
            postedBy = "CR",
            attachments = emptyList(),
            isPinned = false,
            expires = expires
        )
        val result = ShowPreviousHelper.partitionAnnouncements(
            announcements = listOf(
                ann("expired", today.minusDays(2).toString(), expires = today.minusDays(1).toString()),
                ann("read-old", today.minusDays(31).toString()),
                ann("read-recent", today.minusDays(30).toString()),
                ann("unread-old", today.minusDays(45).toString())
            ),
            readIds = setOf("read-old", "read-recent"),
            today = today
        )
        assertEquals(listOf("read-recent", "unread-old"), result.current.map { it.id })
        assertEquals(listOf("expired", "read-old"), result.previous.map { it.id })
    }
}

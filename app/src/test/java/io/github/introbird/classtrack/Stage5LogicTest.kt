package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.widget.WidgetContentSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Stage5LogicTest {

    @Test
    fun examCountdownWidget_populatesEventIdSubjectAndUrgency() {
        val today = LocalDate.of(2026, 12, 29)
        fun exam(id: String, daysAhead: Long, subject: String) = TimetableEvent(
            id = id,
            date = today.plusDays(daysAhead).toString(),
            startTime = "09:00",
            endTime = "10:00",
            subject = subject,
            eventType = EventType.EXAM
        )

        val urgent = WidgetContentSelector.selectExamCountdownWidget(listOf(exam("e1", 1, "Anatomy")), today)
        assertTrue(urgent.hasAssessment)
        assertEquals("e1", urgent.eventId)
        assertEquals("Anatomy", urgent.subject)
        assertEquals(AssessmentUrgency.URGENT, urgent.urgency)
        assertEquals("Tomorrow", urgent.daysNumberOrWord)

        val soon = WidgetContentSelector.selectExamCountdownWidget(listOf(exam("e2", 4, "Pathology")), today)
        assertEquals(AssessmentUrgency.SOON, soon.urgency)
        assertEquals("4 days", soon.daysNumberOrWord)

        val safe = WidgetContentSelector.selectExamCountdownWidget(listOf(exam("e3", 7, "Surgery")), today)
        assertEquals(AssessmentUrgency.SAFE, safe.urgency)
        assertEquals("7 days", safe.daysNumberOrWord)
    }

    @Test
    fun dueSoonWidget_returnsTopThreePendingOrderedByDeadlineWithSubjects() {
        val today = LocalDate.of(2026, 12, 29)
        fun task(id: String, subject: String, daysAhead: Long?, done: Boolean = false) = AssignmentItem(
            id = id,
            subjectKey = subject.lowercase(),
            subject = subject,
            date = today.toString(),
            text = "Task $id",
            deadline = daysAhead?.let { today.plusDays(it).toString() },
            isDone = done
        )

        val data = WidgetContentSelector.selectDueSoonWidget(
            assignments = listOf(
                task("done", "Anatomy", 0, done = true),
                task("d4", "ENT", 4),
                task("d1", "Pharmacology", 1),
                task("d0", "Pathology", 0),
                task("d2", "Medicine", 2),
                task("no-dl", "OBG", null)
            ),
            today = today
        )

        assertEquals(5, data.pendingCount)
        assertEquals(3, data.items.size)
        assertEquals(listOf("d0", "d1", "d2"), data.items.map { it.assignmentId })
        assertEquals(listOf("Pathology", "Pharmacology", "Medicine"), data.items.map { it.subject })
        assertTrue(data.items[0].isUrgent)
    }
}

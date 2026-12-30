package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class Stage2LogicTest {

    @Test
    fun assignmentTrigger_mutedAssignmentIsSkippedWhileUnmutedIsScheduled() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 29)
        val deadlineIso = today.plusDays(2).toString()
        val nowMillis = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        val muted = AssignmentItem(
            id = "a-muted",
            subjectKey = "anatomy",
            subject = "Anatomy",
            date = today.toString(),
            text = "Read notes",
            deadline = deadlineIso
        )
        val active = AssignmentItem(
            id = "a-active",
            subjectKey = "physiology",
            subject = "Physiology",
            date = today.toString(),
            text = "Submit journal",
            deadline = deadlineIso
        )

        val prefs = NotificationPreferences(
            notifyClasses = false,
            notifyPersonal = false,
            notifyDeadlines = true,
            leadMinutes = 10,
            notifyAssessments = false,
            mutedAssignmentIds = setOf("a-muted")
        )

        val plan = NotificationTriggerCalculator.computePlan(
            events = emptyList(),
            assignments = listOf(muted, active),
            prefs = prefs,
            nowMillis = nowMillis,
            zoneId = zone
        )

        assertTrue(plan.triggers.isNotEmpty())
        assertTrue(plan.triggers.none { it.assignmentId == "a-muted" })
        assertEquals(2, plan.triggers.count { it.assignmentId == "a-active" })
    }
}

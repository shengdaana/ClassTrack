package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.notifications.NotificationDefaults
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class Stage8LogicTest {

    @Test
    fun recommendedDefaults_turnOnExactlyFourOfSixAlerts() {
        assertFalse(NotificationDefaults.DEFAULT_NOTIFY_CLASSES)
        assertFalse(NotificationDefaults.DEFAULT_NOTIFY_PERSONAL)
        assertTrue(NotificationDefaults.DEFAULT_NOTIFY_DEADLINES)
        assertTrue(NotificationDefaults.DEFAULT_NOTIFY_ASSESSMENTS)
        assertTrue(NotificationDefaults.DEFAULT_NOTIFY_ANNOUNCEMENTS)
        assertTrue(NotificationDefaults.DEFAULT_NOTIFY_SCHEDULE_CHANGES)

        val count = NotificationDefaults.recommendedActiveCount()
        assertEquals(4, count)
        assertEquals("4 of 6 alerts on", NotificationDefaults.formatSummary(count))
        assertEquals("All alerts off", NotificationDefaults.formatSummary(0))
    }

    @Test
    fun assessmentWording_omitsSyllabusAndBlankVenueAndLinksEventId() {
        val zone = ZoneId.of("UTC")
        val nowMillis = LocalDate.of(2026, 11, 20).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        val withVenue = TimetableEvent(
            id = "exam_with_venue",
            date = "2026-11-21",
            startTime = "09:00",
            endTime = "10:30",
            subject = "Anatomy",
            eventType = EventType.EXAM,
            topic = FaTopicCodec.encode("Internal 2", "Secret syllabus chapter 1-5"),
            venue = "Hall B"
        )
        val noVenue = TimetableEvent(
            id = "exam_no_venue",
            date = "2026-11-21",
            startTime = "14:00",
            endTime = "15:00",
            subject = "Physiology",
            eventType = EventType.EXAM,
            topic = FaTopicCodec.encode("Quiz", "Should not appear"),
            venue = "   "
        )

        val plan = NotificationTriggerCalculator.computePlan(
            events = listOf(withVenue, noVenue),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 10,
                notifyAssessments = true,
                use24Hour = true
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )

        assertEquals(4, plan.triggers.size)
        assertTrue(plan.triggers.none { it.body.contains("Secret syllabus") || it.body.contains("Should not appear") })

        val anaEve = plan.triggers.first { it.stableKey.startsWith("assess_eve|exam_with_venue|") }
        assertEquals("Anatomy internal tomorrow", anaEve.title)
        assertEquals("09:00–10:30 · Hall B", anaEve.body)
        assertEquals("exam_with_venue", anaEve.eventId)

        val ana1h = plan.triggers.first { it.stableKey.startsWith("assess_1h|exam_with_venue|") }
        assertEquals("Anatomy internal starts at 09:00", ana1h.title)
        assertEquals("Hall B", ana1h.body)
        assertEquals("exam_with_venue", ana1h.eventId)

        val phyEve = plan.triggers.first { it.stableKey.startsWith("assess_eve|exam_no_venue|") }
        assertEquals("Physiology internal tomorrow", phyEve.title)
        assertEquals("14:00–15:00", phyEve.body)

        val phy1h = plan.triggers.first { it.stableKey.startsWith("assess_1h|exam_no_venue|") }
        assertEquals("Physiology internal starts at 14:00", phy1h.title)
        assertEquals("", phy1h.body)
    }
}

package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NowCardSelectorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 11, 18)
    private val todayIso = "2026-11-18"

    private fun event(
        id: String,
        start: String,
        end: String,
        subject: String = "Pathology",
        type: EventType = EventType.LECTURE,
        cancelled: Boolean = false,
        date: String = todayIso
    ) = TimetableEvent(
        id = id,
        date = date,
        startTime = start,
        endTime = end,
        subject = subject,
        eventType = type,
        isCancelled = cancelled
    )

    private fun nowAt(hour: Int, minute: Int): ZonedDateTime =
        ZonedDateTime.of(today, LocalTime.of(hour, minute), zone)

    @Test
    fun hidesWhenSelectedDateIsNotToday() {
        val ev = event("1", "08:00", "09:00")
        val result = NowCardSelector.select(today.plusDays(1), listOf(ev), nowAt(8, 30))
        assertEquals(NowCardState.Hidden, result)
    }

    @Test
    fun hidesWhenDatabaseEmptyOrNoAcademicClassesToday() {
        assertEquals(NowCardState.Hidden, NowCardSelector.select(today, emptyList(), nowAt(10, 0)))

        val nonAcademicOnly = listOf(
            event("h1", "00:00", "23:59", subject = "Founder's Day", type = EventType.HOLIDAY),
            event("p1", "10:00", "11:00", subject = "Gym", type = EventType.PERSONAL),
            event("c1", "08:00", "09:00", subject = "Cancelled Lecture", cancelled = true)
        )
        assertEquals(NowCardState.Hidden, NowCardSelector.select(today, nonAcademicOnly, nowAt(10, 15)))
    }

    @Test
    fun picksMostRecentlyStartedWhenOverlapping() {
        val earlierStart = event("early", "08:00", "11:00", subject = "Posting", type = EventType.PRACTICAL)
        val recentStart = event("recent", "09:00", "10:00", subject = "Pharmacology")
        val holiday = event("hol", "00:00", "23:59", subject = "Holiday", type = EventType.HOLIDAY)
        val personal = event("per", "09:15", "09:45", subject = "Personal Duty", type = EventType.PERSONAL)

        val result = NowCardSelector.select(
            selectedDate = today,
            events = listOf(earlierStart, recentStart, holiday, personal),
            nowDateTime = nowAt(9, 20)
        )

        assertTrue(result is NowCardState.InProgress)
        val inProgress = result as NowCardState.InProgress
        assertEquals("recent", inProgress.event.id)
        assertEquals(40, inProgress.remainingMinutes)
        assertEquals(20f / 60f, inProgress.progress, 0.001f)
    }

    @Test
    fun picksEarliestUpcomingNonCancelledAcademicClass() {
        val finished = event("fin", "08:00", "09:00", subject = "Microbiology")
        val cancelledNext = event("canc", "09:30", "10:30", subject = "Cancelled", cancelled = true)
        val personalNext = event("pers", "09:30", "10:30", subject = "Library", type = EventType.PERSONAL)
        val later = event("later", "12:00", "13:00", subject = "Pathology")
        val soonest = event("next", "10:30", "12:00", subject = "Medicine")

        val result = NowCardSelector.select(
            selectedDate = today,
            events = listOf(finished, cancelledNext, personalNext, later, soonest),
            nowDateTime = nowAt(9, 10)
        )

        assertTrue(result is NowCardState.UpNext)
        val upNext = result as NowCardState.UpNext
        assertEquals("next", upNext.event.id)
        assertEquals(80, upNext.minutesUntilStart)
        assertEquals("1 hr 20 min", NowCardSelector.formatDuration(upNext.minutesUntilStart))
    }

    @Test
    fun returnsDoneForTodayWhenAllAcademicClassesHaveEnded() {
        val morning = event("m1", "08:00", "09:00")
        val afternoon = event("a1", "14:00", "16:00")
        val eveningPersonal = event("p1", "18:00", "19:00", type = EventType.PERSONAL)

        val result = NowCardSelector.select(
            selectedDate = today,
            events = listOf(morning, afternoon, eveningPersonal),
            nowDateTime = nowAt(17, 30)
        )

        assertEquals(NowCardState.DoneForToday, result)
    }

    @Test
    fun formatDurationFormatsMinutesUpTo60AndHoursMinutesAbove60() {
        assertEquals("0 min", NowCardSelector.formatDuration(0))
        assertEquals("45 min", NowCardSelector.formatDuration(45))
        assertEquals("60 min", NowCardSelector.formatDuration(60))
        assertEquals("1 hr 1 min", NowCardSelector.formatDuration(61))
        assertEquals("2 hr", NowCardSelector.formatDuration(120))
        assertEquals("2 hr 15 min", NowCardSelector.formatDuration(135))
    }
}

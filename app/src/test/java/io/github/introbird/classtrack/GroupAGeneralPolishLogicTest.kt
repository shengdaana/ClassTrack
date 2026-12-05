package io.github.introbird.classtrack

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsScore
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.DuplicateFeedEventCleaner
import io.github.introbird.classtrack.domain.timetable.EventTag
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class GroupAGeneralPolishLogicTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 11, 25)
    private val todayIso = "2026-11-25"

    private fun sampleEvent(
        id: String,
        date: String = todayIso,
        start: String = "09:00",
        end: String = "10:00",
        subject: String = "Pathology",
        topic: String? = null,
        type: EventType = EventType.LECTURE,
        originSource: String = "FEED_TIMETABLE",
        cancelled: Boolean = false
    ) = TimetableEvent(
        id = id,
        date = date,
        startTime = start,
        endTime = end,
        subject = subject,
        topic = topic,
        eventType = type,
        originSource = originSource,
        isCancelled = cancelled
    )

    @Test
    fun duplicateCleanerDeletesCancelledNonManualTwinAndPreservesStandaloneOrManual() {
        val activeFeed = sampleEvent(
            id = "feed|row_new",
            start = "09:00",
            subject = "Pharmacology",
            originSource = "FEED_TIMETABLE",
            cancelled = false
        )
        val duplicateCancelled = sampleEvent(
            id = "feed|row_old",
            start = "9:00",
            subject = "pharmacology ",
            originSource = "FEED_TIMETABLE",
            cancelled = true
        )
        val standaloneCancelled = sampleEvent(
            id = "feed|only_cancelled",
            start = "11:00",
            subject = "Forensic Medicine",
            originSource = "FEED_TIMETABLE",
            cancelled = true
        )
        val manualCancelledTwin = sampleEvent(
            id = "manual|1",
            start = "09:00",
            subject = "Pharmacology",
            originSource = "MANUAL",
            cancelled = true
        )

        val toDelete = DuplicateFeedEventCleaner.findDuplicateCancelledFeedEvents(
            listOf(activeFeed, duplicateCancelled, standaloneCancelled, manualCancelledTwin)
        )

        assertEquals(listOf("feed|row_old"), toDelete.map { it.id })
    }

    @Test
    fun nowCardIgnoresSuppressedClassesAndSurfacesTaggedEventsOnNoClassDays() {
        val noClassHoliday = AcademicHoliday(
            id = "hol_1",
            date = todayIso,
            holidayName = "Annual College Fest",
            holidayType = HolidayType.UNIVERSITY
        )
        val suppressedLecture = sampleEvent(
            id = "lec_1",
            start = "10:00",
            end = "11:00",
            subject = "Pathology",
            type = EventType.LECTURE
        )
        val festConcert = sampleEvent(
            id = "fest_1",
            start = "18:00",
            end = "20:00",
            subject = "Acoustic Music Night",
            type = EventType.PERSONAL
        )
        val replacedSlotLecture = sampleEvent(
            id = "lec_replaced",
            start = "09:00",
            end = "10:00",
            subject = "Anatomy",
            type = EventType.LECTURE
        )

        val now = ZonedDateTime.of(today, LocalTime.of(9, 15), zone)

        val resultWithFest = NowCardSelector.select(
            selectedDate = today,
            events = listOf(replacedSlotLecture, suppressedLecture, festConcert),
            nowDateTime = now,
            holidays = listOf(noClassHoliday),
            showScheduledOnNoClassDays = false,
            suppressedEventIds = setOf("lec_replaced")
        )

        assertTrue(resultWithFest is NowCardState.UpNext)
        assertEquals("fest_1", (resultWithFest as NowCardState.UpNext).event.id)

        val resultLectureOnly = NowCardSelector.select(
            selectedDate = today,
            events = listOf(replacedSlotLecture, suppressedLecture),
            nowDateTime = now,
            holidays = listOf(noClassHoliday),
            showScheduledOnNoClassDays = false,
            suppressedEventIds = setOf("lec_replaced")
        )
        assertEquals(NowCardState.Hidden, resultLectureOnly)
    }

    @Test
    fun timeFormatHelperFormats12And24HourAndCompactGrid() {
        assertEquals("09:00", TimeFormatHelper.formatTime("9:00", use24Hour = true))
        assertEquals("14:30", TimeFormatHelper.formatTime("14:30", use24Hour = true))

        assertEquals("9:00 AM", TimeFormatHelper.formatTime("09:00", use24Hour = false))
        assertEquals("12:15 PM", TimeFormatHelper.formatTime("12:15", use24Hour = false))
        assertEquals("2:30 PM", TimeFormatHelper.formatTime("14:30", use24Hour = false))
        assertEquals("12:05 AM", TimeFormatHelper.formatTime("00:05", use24Hour = false))

        assertEquals("9:00\nAM", TimeFormatHelper.formatCompactGridTime("09:00", use24Hour = false))
        assertEquals("9:00 AM - 2:30 PM", TimeFormatHelper.formatTimeRange("09:00", "14:30", use24Hour = false))

        assertEquals("8:00 – 9:00 AM", TimeFormatHelper.formatCompactTimeRange("08:00", "09:00", use24Hour = false))
        assertEquals("1:15 – 2:30 PM", TimeFormatHelper.formatCompactTimeRange("13:15", "14:30", use24Hour = false))
        assertEquals("11:30 AM – 1:00 PM", TimeFormatHelper.formatCompactTimeRange("11:30", "13:00", use24Hour = false))
        assertEquals("08:00 – 09:00", TimeFormatHelper.formatCompactTimeRange("08:00", "09:00", use24Hour = true))
        assertEquals("8:00 AM", TimeFormatHelper.formatCompactTimeRange("08:00", "", use24Hour = false))
        assertEquals("08:00", TimeFormatHelper.formatCompactTimeRange("08:00", null, use24Hour = true))
    }

    @Test
    fun eventTagHelperAndSubjectVisualHelperResolveKeywordsAndIcons() {
        assertEquals(EventTag.FEST, EventTagHelper.parseExplicitTag("fest"))
        assertEquals(EventTag.SPORTS, EventTagHelper.parseExplicitTag(" SPORTS "))
        assertNull(EventTagHelper.parseExplicitTag("unknown"))

        assertEquals(EventTag.MUSIC, EventTagHelper.guessTag("Battle of Bands", "Acoustic Choir"))
        assertEquals(EventTag.SPORTS, EventTagHelper.guessTag("Intercollege Football Finals", null))
        assertNull(EventTagHelper.guessTag("Pharmacology Lecture", "Autonomic drugs"))

        assertEquals(Icons.Filled.Medication, SubjectVisualHelper.iconForSubject("Pharmacology"))
        assertEquals(Icons.Filled.Biotech, SubjectVisualHelper.iconForSubject("Microbiology"))
        assertEquals(Icons.Filled.Computer, SubjectVisualHelper.iconForSubject("Computer Science"))
        assertEquals(Icons.Filled.Calculate, SubjectVisualHelper.iconForSubject("Biostatistics & Math"))
        assertEquals(Icons.Filled.School, SubjectVisualHelper.iconForSubject("General Elective"))
        assertEquals(Icons.Filled.MusicNote, SubjectVisualHelper.iconForSubject("Spring Concert"))
        assertEquals(Icons.Filled.Celebration, SubjectVisualHelper.iconForSubject("College Fest"))
        assertEquals(Icons.Filled.SportsScore, SubjectVisualHelper.iconForSubject("Cricket Tournament"))
        assertFalse(EventTagHelper.isTaggedEvent(sampleEvent("c1", subject = "Music Night", cancelled = true)))
    }
}

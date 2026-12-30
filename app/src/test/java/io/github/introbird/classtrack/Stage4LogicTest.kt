package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.PostingRangeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class Stage4LogicTest {

    private fun posting(
        id: String,
        subject: String,
        date: String,
        isCancelled: Boolean = false,
        originSource: String = "rotation_csv"
    ) = TimetableEvent(
        id = id,
        date = date,
        startTime = "09:00",
        endTime = "12:00",
        subject = subject,
        eventType = EventType.PRACTICAL,
        isCancelled = isCancelled,
        originSource = originSource
    )

    @Test
    fun postingOverlay_groupsConsecutiveDaysAndDetectsChangeDay() {
        val month = YearMonth.of(2026, 12)
        val events = listOf(
            posting("p1", "Surgery Posting", "2026-12-01"),
            posting("p2", "Surgery Posting", "2026-12-02"),
            posting("p3", "Surgery Posting", "2026-12-03"),
            posting("p4", "Medicine Posting", "2026-12-04"),
            posting("p5", "Medicine Posting", "2026-12-05"),
            posting("p6", "Surgery Posting", "2026-12-10")
        )

        val overlay = PostingRangeCalculator.buildMonthOverlay(month, events)
        assertEquals(3, overlay.ranges.size)
        assertEquals(LocalDate.of(2026, 12, 1), overlay.ranges[0].startDate)
        assertEquals(LocalDate.of(2026, 12, 3), overlay.ranges[0].endDate)
        assertEquals("Surgery Posting", overlay.ranges[0].subject)

        assertFalse(overlay.byDate[LocalDate.of(2026, 12, 1)]!!.isChangeDay)
        assertTrue(overlay.byDate[LocalDate.of(2026, 12, 4)]!!.isChangeDay)
        assertEquals("Medicine Posting", overlay.byDate[LocalDate.of(2026, 12, 4)]!!.primary.subject)
        assertEquals(0, overlay.byDate[LocalDate.of(2026, 12, 4)]!!.extraCount)
    }

    @Test
    fun postingOverlay_overlappingPostingsShowFirstMatchingAndExtraCount() {
        val month = YearMonth.of(2026, 12)
        val events = listOf(
            posting("p1", "Pediatrics Posting", "2026-12-07"),
            posting("p2", "ENT Posting", "2026-12-07"),
            posting("p3", "ENT Posting", "2026-12-08")
        )

        val overlay = PostingRangeCalculator.buildMonthOverlay(month, events)
        val overlapDay = overlay.byDate[LocalDate.of(2026, 12, 7)]!!
        assertEquals("ENT Posting", overlapDay.primary.subject)
        assertEquals(1, overlapDay.extraCount)

        val singleDay = overlay.byDate[LocalDate.of(2026, 12, 8)]!!
        assertEquals(0, singleDay.extraCount)
    }

    @Test
    fun postingOverlay_ignoresCancelledAndReportsUnrecognizedRotationRows() {
        val month = YearMonth.of(2026, 12)
        val events = listOf(
            posting("p1", "OBG Posting", "2026-12-10", isCancelled = true),
            posting("r1", "Mystery Rotation Block", "2026-12-11", originSource = "rotation_feed"),
            posting("bad", "Surgery Posting", "not-a-date")
        )

        val overlay = PostingRangeCalculator.buildMonthOverlay(month, events)
        assertTrue(overlay.ranges.isEmpty())
        assertEquals(2, overlay.unrecognizedRows.size)
        assertTrue(overlay.unrecognizedRows.contains("Mystery Rotation Block"))
    }
}

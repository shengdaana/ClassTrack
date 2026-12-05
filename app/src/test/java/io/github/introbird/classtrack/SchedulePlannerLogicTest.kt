package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.csv.CsvExporter
import io.github.introbird.classtrack.domain.csv.CsvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulePlannerLogicTest {

    @Test
    fun testTimesOverlap() {
        // Event 1: 09:00 - 10:30, Event 2: 10:00 - 11:00 -> Overlap!
        assertTrue(ConflictDetector.timesOverlap("09:00", "10:30", "10:00", "11:00"))

        // Event 1: 09:00 - 10:00, Event 2: 10:00 - 11:00 -> Adjacent (no overlap)
        assertFalse(ConflictDetector.timesOverlap("09:00", "10:00", "10:00", "11:00"))

        // Event 1: 14:00 - 16:00, Event 2: 14:30 - 15:00 -> Enclosed overlap
        assertTrue(ConflictDetector.timesOverlap("14:00", "16:00", "14:30", "15:00"))

        // Separate times
        assertFalse(ConflictDetector.timesOverlap("08:00", "09:00", "12:00", "13:00"))
    }

    @Test
    fun testParseMinutes() {
        assertEquals(540, ConflictDetector.parseMinutes("09:00"))
        assertEquals(570, ConflictDetector.parseMinutes("09:30"))
        assertEquals(840, ConflictDetector.parseMinutes("14:00"))
        assertEquals(-1, ConflictDetector.parseMinutes("invalid"))
    }

    @Test
    fun testCsvParserStandard() {
        val parser = CsvParser()
        val csv = """
            date,startTime,endTime,subject,topic,faculty,venue,eventType
            2026-10-05,08:30,09:30,Gross Anatomy,Thorax Pleura,Prof Sengupta,LH 1,LECTURE
            2026-10-05,10:00,12:00,Anatomy Lab,Cadaver Dissection,Dr Varma,Lab B,PRACTICAL
        """.trimIndent()

        val result = parser.parseCSV(csv, "TEST_BATCH")
        assertEquals(0, result.errors.size)
        assertEquals(2, result.events.size)

        val first = result.events[0]
        assertEquals("2026-10-05", first.date)
        assertEquals("08:30", first.startTime)
        assertEquals("09:30", first.endTime)
        assertEquals("Gross Anatomy", first.subject)
        assertEquals(EventType.LECTURE, first.eventType)
        assertEquals("TEST_BATCH", first.packageTag)

        val second = result.events[1]
        assertEquals(EventType.PRACTICAL, second.eventType)
    }

    @Test
    fun testCsvParserPersonalEvent() {
        val parser = CsvParser()
        val csv = """
            date,startTime,endTime,subject,topic,faculty,venue,eventType
            2026-10-06,17:00,18:30,Duty Shift,ICU On-Call,Dr Rao,ICU Block,PERSONAL
        """.trimIndent()

        val result = parser.parseCSV(csv, "PERSONAL_BATCH")
        assertEquals(1, result.events.size)
        assertEquals(EventType.PERSONAL, result.events[0].eventType)
        assertEquals("Duty Shift", result.events[0].subject)
    }

    @Test
    fun testCsvParserMissingHeaders() {
        val parser = CsvParser()
        val csv = "random1,random2,random3\n1,2,3"
        val result = parser.parseCSV(csv)
        assertTrue(result.errors.isNotEmpty())
        assertEquals(0, result.events.size)
    }

    @Test
    fun testCsvExporter() {
        val parser = CsvParser()
        val csv = "date,startTime,endTime,subject,topic,faculty,venue,eventType,seriesId,color\n2026-10-05,09:00,10:00,Physiology,Cardiac,Dr Patel,LH2,LECTURE,SERIES_42,#EF9F27"
        val parsed = parser.parseCSV(csv)

        val exporter = CsvExporter()
        val exported = exporter.exportToCsv(parsed.events)

        assertTrue(exported.contains("Physiology"))
        assertTrue(exported.contains("2026-10-05"))
        assertTrue(exported.contains("LECTURE"))
        assertTrue(exported.contains("SERIES_42"))
        assertTrue(exported.contains("#EF9F27"))
        assertTrue(exported.startsWith("date,startTime,endTime,subject,topic,faculty,venue,eventType,isCancelled,packageTag,seriesId,color"))

        // Verify re-import
        val reimported = parser.parseCSV(exported)
        assertEquals(1, reimported.events.size)
        assertEquals("SERIES_42", reimported.events[0].seriesId)
        assertEquals("#EF9F27", reimported.events[0].color)
    }

    @Test
    fun testCsvParserSeriesIdAndColor() {
        val parser = CsvParser()
        val csv = """
            date,startTime,endTime,subject,series,colour
            2026-10-05,09:00,10:00,Anatomy,ANAT_101,#1A2B3C
            2026-10-06,10:00,11:00,Biochem,,invalid_hex
            2026-10-07,11:00,12:00,Physiology,PHYS_202,#abcdef
        """.trimIndent()

        val result = parser.parseCSV(csv)
        assertEquals(0, result.errors.size)
        assertEquals(3, result.events.size)

        assertEquals("ANAT_101", result.events[0].seriesId)
        assertEquals("#1A2B3C", result.events[0].color)

        assertEquals(null, result.events[1].seriesId)
        assertEquals(null, result.events[1].color) // invalid hex color falls back to null without error

        assertEquals("PHYS_202", result.events[2].seriesId)
        assertEquals("#ABCDEF", result.events[2].color)
    }

    @Test
    fun testCsvParserWithBOMAndCrlf() {
        val parser = CsvParser()
        val csvWithBom = "\uFEFFdate,startTime,endTime,subject\r\n2026-10-05,09:00,10:00,Gross Anatomy\r\n"
        val result = parser.parseCSV(csvWithBom)

        assertEquals(0, result.errors.size)
        assertEquals(1, result.events.size)
        assertEquals("Gross Anatomy", result.events[0].subject)
    }
}

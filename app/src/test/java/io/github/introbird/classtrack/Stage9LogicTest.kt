package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.details.DetailsCsvParser
import io.github.introbird.classtrack.domain.details.DetailsOverlayMatcher
import io.github.introbird.classtrack.domain.details.SubjectNormalizer
import io.github.introbird.classtrack.domain.feed.SetupLinkParseResult
import io.github.introbird.classtrack.domain.feed.SetupLinkParser
import io.github.introbird.classtrack.domain.tips.TipsCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage9LogicTest {

    @Test
    fun setupLinkParser_validatesHttpsAndRejectsInvalidDoubleEncodedAndOversized() {
        val valid = SetupLinkParser.parse(
            "classtrack://setup?manifest=https%3A%2F%2Fexample.org%2Fmanifest.csv"
        )
        assertTrue(valid is SetupLinkParseResult.Valid)
        valid as SetupLinkParseResult.Valid
        assertEquals("https://example.org/manifest.csv", valid.manifestUrl)
        assertEquals("example.org", valid.host)

        assertTrue(SetupLinkParser.parse("classtrack://setup") is SetupLinkParseResult.Invalid)
        assertTrue(
            SetupLinkParser.parse("classtrack://setup?manifest=http%3A%2F%2Fexample.org%2Fm.csv")
                is SetupLinkParseResult.Invalid
        )
        assertTrue(
            SetupLinkParser.parse("classtrack://setup?manifest=https%253A%252F%252Fexample.org%252Fm.csv")
                is SetupLinkParseResult.Invalid
        )
        val huge = "classtrack://setup?manifest=https%3A%2F%2Fexample.org%2F" + "a".repeat(2100)
        assertTrue(SetupLinkParser.parse(huge) is SetupLinkParseResult.Invalid)
    }

    @Test
    fun subjectNormalizer_stripsTrailingPostingAndCollapsesSpaces() {
        assertEquals("surgery", SubjectNormalizer.normalize("  Surgery   Posting "))
        assertEquals("anatomy", SubjectNormalizer.normalize("ANATOMY"))
        assertEquals("community medicine", SubjectNormalizer.normalize("Community  Medicine posting"))
    }

    @Test
    fun detailsCsvParser_andOverlayMatcher_enforceBlankOnlyMasterWinsAndSkipOffDays() {
        val csv = """
            date,subject,topic,faculty,venue
            2026-11-23,Anatomy,"Skull base, Part 1",Dr. Rao,LH-1
            2026-11-23,Physiology,Reflexes,Dr. Sen,LH-2
            2026-11-22,Anatomy,Sunday should skip,Dr. X,LH-9
            2026-11-24,Biochemistry,Holiday should skip,Dr. Y,LH-8
            2026-11-25,Pharmacology,Unmatched row,Dr. Z,LH-7
            bad-date,Anatomy,Invalid row,,
        """.trimIndent()

        val parsed = DetailsCsvParser.parse(csv)
        assertEquals(null, parsed.errorMessage)
        assertEquals(5, parsed.rows.size)
        assertEquals(1, parsed.skippedInvalidRows)

        val anatomyMaster = TimetableEvent(
            id = "e1",
            date = "2026-11-23",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Anatomy",
            topic = "Existing Master Topic",
            faculty = "",
            venue = null,
            eventType = EventType.LECTURE,
            isEdited = false
        )
        val physiologyEdited = TimetableEvent(
            id = "e2",
            date = "2026-11-23",
            startTime = "10:00",
            endTime = "11:00",
            subject = "Physiology",
            topic = "",
            faculty = "",
            venue = "",
            eventType = EventType.LECTURE,
            isEdited = true
        )

        val report = DetailsOverlayMatcher.matchAndBuild(
            parsedRows = parsed.rows,
            masterEvents = listOf(anatomyMaster, physiologyEdited),
            holidayDates = setOf("2026-11-24"),
            skippedInvalidRows = parsed.skippedInvalidRows
        )

        assertEquals(2, report.matchedTopicsAdded)
        assertEquals(2, report.skippedHolidaysOrSundays)
        assertEquals(1, report.unmatchedRows.size)
        assertEquals(1, report.skippedInvalidRows)

        val overlaid = DetailsOverlayMatcher.applyOverlay(
            events = listOf(anatomyMaster, physiologyEdited),
            details = report.savedDetails,
            holidayDates = setOf("2026-11-24")
        )
        // Master topic wins, blank faculty/venue filled
        assertEquals("Existing Master Topic", overlaid[0].topic)
        assertEquals("Dr. Rao", overlaid[0].faculty)
        assertEquals("LH-1", overlaid[0].venue)

        // Hand-edited class completely untouched
        assertEquals("", overlaid[1].topic)
        assertEquals("", overlaid[1].faculty)
        assertEquals("", overlaid[1].venue)
    }

    @Test
    fun tipsCatalog_hasEightTipsAndRotatesCleanly() {
        assertEquals(8, TipsCatalog.allTips.size)
        val day0 = TipsCatalog.tipOfTheDay(0)
        val day8 = TipsCatalog.tipOfTheDay(8)
        assertEquals(day0.id, day8.id)
    }
}

package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.ChangesFeedParser
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.feed.FaFeedParser
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedDownloader
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.FeedTimetableParser
import io.github.introbird.classtrack.domain.feed.FeedValidationLimits
import io.github.introbird.classtrack.domain.feed.ManifestFeedEntry
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.domain.feed.NoClassFeedParser
import io.github.introbird.classtrack.domain.feed.NoClassLevel
import io.github.introbird.classtrack.domain.feed.PatternExpander
import io.github.introbird.classtrack.domain.feed.RotationExpander
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GroupBFeedEngineLogicTest {

    @Test
    fun manifestParserSupportsMultiFeedLabelsAndDeduplicationAndNewKinds() {
        val csv = """
            # Sample manifest
            program,prog_a,Cohort Alpha,available
            batch,prog_a,H1,H,1,25
            batch,prog_a,H2,H,26,50
            pattern,prog_a,2,https://example.org/pattern-main.csv,Core Lectures
            pattern,prog_a,3,https://example.org/pattern-elective.csv,Electives
            rotation,*,1,https://example.org/rotations.csv
            changes,prog_a,4,https://example.org/changes.csv,Week12
            timetable,prog_a,1,https://example.org/dup-label-first.csv,Core Lectures
            pattern,prog_a,99,https://example.org/dup-pattern-ignored.csv,Core Lectures
            fa,*,2,https://example.org/fa.csv
            noclass,*,1,https://example.org/holidays.csv
            announcement,*,5,https://example.org/notices.csv,Dean
            assignment,prog_a,7,https://example.org/tasks.csv,Labs
        """.trimIndent()

        val parsed = ManifestParser.parse(csv)
        assertTrue("Unexpected errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals(1, parsed.programs.size)
        assertEquals(2, parsed.batches.size)
        assertEquals(1, parsed.batches[0].rollFrom)
        assertEquals(25, parsed.batches[0].rollTo)

        val patterns = parsed.feedsFor(FeedKind.PATTERN, "prog_a")
        assertEquals(2, patterns.size)
        assertEquals("pattern|label:core lectures", patterns[0].feedKey)
        assertEquals(2, patterns[0].version) // distinctBy keeps first duplicate label
        assertEquals("pattern|label:electives", patterns[1].feedKey)

        val allRelevant = parsed.allRelevantFeedsFor("prog_a")
        assertTrue(allRelevant.any { it.kind == FeedKind.ROTATION && it.cleanLabel == null })
        assertTrue(allRelevant.any { it.kind == FeedKind.CHANGES && it.cleanLabel == "Week12" })
        assertTrue(allRelevant.any { it.kind == FeedKind.ANNOUNCEMENT && it.cleanLabel == "Dean" })
        assertTrue(allRelevant.any { it.kind == FeedKind.ASSIGNMENT && it.cleanLabel == "Labs" })

        val unlabelledKey = ManifestFeedEntry(
            kind = FeedKind.ROTATION,
            programId = "*",
            version = 1,
            url = "https://example.org/rotations.csv",
            label = null
        ).feedKey
        assertEquals("rotation|url:https://example.org/rotations.csv", unlabelledKey)
    }

    @Test
    fun feedDownloaderDetectsHtmlAndSignInResponses() {
        assertTrue(FeedDownloader.looksLikeHtmlResponse("<!DOCTYPE html><html><body>Sign in</body></html>", null))
        assertTrue(FeedDownloader.looksLikeHtmlResponse("  <html><head><title>Login</title></head></html>", null))
        assertTrue(FeedDownloader.looksLikeHtmlResponse("id,subject\n1,Math", "text/html; charset=utf-8"))
        assertFalse(FeedDownloader.looksLikeHtmlResponse("date,startTime,endTime,subject\n2026-11-16,08:00,09:00,Anatomy", "text/csv"))
    }

    @Test
    fun validationLimitsRejectOver5000EventsAndOver800DaysSpan() {
        val okDates = listOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        assertNull(FeedValidationLimits.validateBounds(okDates, expandedCount = 100))

        val tooManyMsg = FeedValidationLimits.validateBounds(okDates, expandedCount = 5001)
        assertNotNull(tooManyMsg)
        assertTrue(tooManyMsg!!.contains("5000"))

        val tooLongDates = listOf(LocalDate.of(2025, 1, 1), LocalDate.of(2027, 6, 1))
        val spanMsg = FeedValidationLimits.validateBounds(tooLongDates, expandedCount = 10)
        assertNotNull(spanMsg)
        assertTrue(spanMsg!!.contains("800"))

        // Pattern spanning >800 days rejects cleanly with limitError
        val hugePatternCsv = """
            id,weekday,startTime,endTime,subject,startDate,endDate
            pat-huge,MON,09:00,10:00,Physics,2024-01-01,2027-01-01
        """.trimIndent()
        val patternRes = PatternExpander.parse(hugePatternCsv, programId = "p1", batchCode = "H1")
        assertNotNull(patternRes.limitError)
        assertTrue(patternRes.events.isEmpty())
    }

    @Test
    fun patternExpanderHandlesWeekdaysIntervalsSkipDatesBatchAndLabels() {
        val csv = """
            id,weekday,startTime,endTime,subject,topic,startDate,endDate,everyNWeeks,weeksOn,skipDates,batch,tag
            biweekly_lab,MON|WED,09:00,11:00,Pathology,Slide Review,2026-11-02,2026-11-23,2,1,2026-11-16,H1|H2,
            other_batch,FRI,14:00,15:00,Pharmacology,Seminar,2026-11-02,2026-11-23,1,1,,A,
            fest_row,SAT,18:00,20:00,Annual Fest,Music Night,2026-11-07,2026-11-07,,,,,fest
        """.trimIndent()

        // Week 0: 2026-11-02..08 (active) -> Mon Nov 2, Wed Nov 4
        // Week 1: 2026-11-09..15 (off)
        // Week 2: 2026-11-16..22 (active) -> Mon Nov 16 SKIPPED, Wed Nov 18 active
        // Week 3: 2026-11-23 (off)
        val res = PatternExpander.parse(
            csvContent = csv,
            programId = "prog_a",
            batchCode = "H1",
            feedLabel = "Core",
            feedKey = "pattern|label:core"
        )
        assertNull(res.limitError)
        assertTrue("Errors: ${res.errors}", res.errors.isEmpty())

        val labEvents = res.events.filter { it.subject == "Pathology" }
        assertEquals(listOf("2026-11-02", "2026-11-04", "2026-11-18"), labEvents.map { it.date })
        assertEquals("feed|Core|biweekly_lab|2026-11-02", labEvents[0].slotKey)
        assertEquals("pattern|label:core", labEvents[0].feedKey)

        // Batch A filtered out for H1
        assertFalse(res.events.any { it.subject == "Pharmacology" })

        val fest = res.events.first { it.subject == "Annual Fest" }
        assertEquals("fest", fest.tag)
    }

    @Test
    fun rotationExpanderCreatesPostingsWithDefaultsAndBatchFilter() {
        val csv = """
            id,startDate,endDate,batch,department,startTime,endTime,venue,topic
            rot1,2026-11-02,2026-11-08,H,Medicine,09:00,12:00,Ward 3,General OPD
            rot2,2026-11-02,2026-11-08,H1,Surgery Posting,09:00,12:00,,OT Observation
            rot3,2026-11-02,2026-11-08,B,Pediatrics,09:00,12:00,,NICU
        """.trimIndent()

        val res = RotationExpander.parse(
            csvContent = csv,
            programId = "prog_a",
            batchCode = "H1",
            feedLabel = "Rotations",
            feedKey = "rotation|label:rotations"
        )
        assertNull(res.limitError)
        // Nov 2 (Mon) .. Nov 8 (Sun): default days Mon-Sat => 6 days per matching row = 12 events
        val medicine = res.events.filter { it.subject == "Medicine Posting" }
        assertEquals(6, medicine.size)
        assertEquals(EventType.PRACTICAL, medicine[0].eventType)
        assertEquals("posting|Medicine Posting", medicine[0].seriesId)
        assertEquals("feed|Rotations|rot1|2026-11-02", medicine[0].slotKey)
        assertEquals("Ward 3", medicine[0].venue)

        // "Surgery Posting" does not double append "Posting"
        val surgery = res.events.filter { it.subject == "Surgery Posting" }
        assertEquals(6, surgery.size)
        assertEquals("posting|Surgery Posting", surgery[0].seriesId)

        // Batch B excluded for H1
        assertFalse(res.events.any { it.subject.contains("Pediatrics") })
    }

    @Test
    fun changesFeedAndCompositeOverlayHandleCancelReplaceAddAndReplacingFaWithoutMutatingBase() {
        val base1 = TimetableEvent(
            id = "base-1",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Microbiology",
            topic = "Bacteriology",
            faculty = "Dr. Rao",
            venue = "Hall 1",
            eventType = EventType.LECTURE,
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|b1"
        )
        val base2 = TimetableEvent(
            id = "base-2",
            date = "2026-11-16",
            startTime = "10:00",
            endTime = "11:00",
            subject = "Pathology",
            topic = "Hematology",
            faculty = "Dr. Sen",
            venue = "Hall 2",
            eventType = EventType.LECTURE,
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|b2"
        )
        val base3 = TimetableEvent(
            id = "base-3",
            date = "2026-11-16",
            startTime = "14:00",
            endTime = "15:00",
            subject = "Anatomy",
            topic = "Neuro",
            faculty = "Dr. Roy",
            venue = "Hall 3",
            eventType = EventType.LECTURE,
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|b3"
        )
        val personal = TimetableEvent(
            id = "pers-1",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Gym",
            eventType = EventType.PERSONAL,
            originSource = "MANUAL"
        )

        val faCsv = """
            id,date,startTime,endTime,subject,title,replaces,batch
            fa-anat,2026-11-16,14:00,15:00,Anatomy,Unit Test,yes,H
        """.trimIndent()
        val faEvents = FaFeedParser.parse(faCsv, programId = "p1", batchCode = "H1", feedKey = "fa|url:test").events
        assertEquals(1, faEvents.size)
        assertTrue(FaTopicCodec.isReplacingFa(faEvents[0]))

        val changesCsv = """
            id,date,startTime,endTime,action,subject,topic,venue,batch,note
            c-rep,2026-11-16,08:00,09:00,replace,Community Medicine,Guest Lecture,Main Hall,H1,Faculty swap
            c-can,2026-11-16,10:00,11:00,cancel,,,,H,Holiday prep
            c-add,2026-11-16,16:00,17:00,add,Quiz Bowl,Interbatch,Audi,H1,Extra session
            c-other,2026-11-16,10:00,11:00,replace,Should Ignore,,Room 9,B,Batch B only
        """.trimIndent()
        val changesRes = ChangesFeedParser.parse(changesCsv, programId = "p1", feedKey = "changes|url:test")
        assertTrue("Errors: ${changesRes.errors}", changesRes.errors.isEmpty())
        assertEquals(4, changesRes.changes.size)

        val composed = CompositeScheduleEngine.compose(
            baseEvents = listOf(base1, base2, base3, personal) + faEvents,
            changes = changesRes.changes,
            batchCode = "H1"
        )

        // Base1 suppressed by replace, Base3 suppressed by replacing FA
        assertTrue("base-1" in composed.suppressedBaseEventIds)
        assertTrue("base-3" in composed.suppressedBaseEventIds)
        // Personal event at same slot NOT suppressed
        assertTrue(composed.events.any { it.id == "pers-1" && !it.isCancelled })

        // Base2 cancelled in overlay view with note, original base2 untouched
        val base2View = composed.events.first { it.id == "base-2" }
        assertTrue(base2View.isCancelled)
        assertFalse(base2.isCancelled)
        assertEquals("Holiday prep", composed.overlayMetaByEventId["base-2"]?.changeNote)

        // Replacement synthetic event carries replacesSubject + inherited faculty + changeNote
        val replacement = composed.events.first { it.subject == "Community Medicine" }
        assertTrue(CompositeScheduleEngine.isOverlayEvent(replacement))
        assertEquals("Dr. Rao", replacement.faculty) // inherited from primaryTarget
        val repMeta = composed.overlayMetaByEventId[replacement.id]!!
        assertEquals("Microbiology", repMeta.replacesSubject)
        assertEquals("Faculty swap", repMeta.changeNote)

        // Replacing FA shows replaced subject
        val faMeta = composed.overlayMetaByEventId[faEvents[0].id]!!
        assertEquals("Anatomy", faMeta.replacesSubject)

        // Added session appears; batch B replacement did not apply
        assertTrue(composed.events.any { it.subject == "Quiz Bowl" && composed.overlayMetaByEventId[it.id]?.isAddedByChange == true })
        assertFalse(composed.events.any { it.subject == "Should Ignore" })
    }

    @Test
    fun feedMergeEngineDeletesUneditedEventsOfRemovedFeedAndKeepsEditedOnes() {
        val uneditedFromRemoved = TimetableEvent(
            id = "e1",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Old Feed Subject",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|Removed|1",
            feedKey = "pattern|label:removed",
            isEdited = false
        )
        val editedFromRemoved = TimetableEvent(
            id = "e2",
            date = "2026-11-17",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Edited Old Subject",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|Removed|2",
            feedKey = "pattern|label:removed",
            isEdited = true
        )
        val activeFeedEvent = TimetableEvent(
            id = "e3",
            date = "2026-11-18",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Kept Subject",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            slotKey = "feed|Kept|1",
            feedKey = "pattern|label:kept",
            isEdited = false
        )

        val plan = FeedMergeEngine.planMultiFeedTimetableMerge(
            existingEvents = listOf(uneditedFromRemoved, editedFromRemoved, activeFeedEvent),
            incomingEventsByFeedKey = mapOf("pattern|label:kept" to listOf(activeFeedEvent.copy(id = "new-id"))),
            activeFeedKeys = setOf("pattern|label:kept"),
            removedFeedKeys = setOf("pattern|label:removed"),
            programId = "p1",
            migrateBuiltin = false
        )

        assertEquals(listOf("e1"), plan.eventsToDelete.map { it.id })
        assertEquals(1, plan.diff.keptEdited)
        assertTrue(plan.eventsToInsert.isEmpty())

        // Changes merge cleanup on removed feedKey
        val oldChange = TimetableChange(
            id = "changes|label:old|c1",
            changeId = "c1",
            programId = "p1",
            feedKey = "changes|label:old",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            action = TimetableChange.ACTION_CANCEL
        )
        val chgPlan = FeedMergeEngine.planChangesMerge(
            existingChanges = listOf(oldChange),
            incomingByFeedKey = emptyMap(),
            activeChangeFeedKeys = emptySet(),
            removedChangeFeedKeys = setOf("changes|label:old")
        )
        assertTrue("changes|label:old" in chgPlan.feedKeysToDelete)
        assertEquals(1, chgPlan.removed)
    }

    @Test
    fun noClassPrecedencePrefersUniversityOverCollegeOverExam() {
        val feedExam = """
            id,startDate,endDate,title,type
            e1,2026-11-20,2026-11-21,Term Exam Prep,exam
        """.trimIndent()
        val feedCollege = """
            id,startDate,endDate,title,type
            c1,2026-11-21,2026-11-21,College Foundation Day,college
        """.trimIndent()
        val feedUni = """
            id,startDate,endDate,title,type
            u1,2026-11-21,2026-11-21,National Holiday,university
        """.trimIndent()

        val rExam = NoClassFeedParser.parse(feedExam, feedLabel = "Exam")
        val rCollege = NoClassFeedParser.parse(feedCollege, feedLabel = "College")
        val rUni = NoClassFeedParser.parse(feedUni, feedLabel = "Uni")

        assertEquals(NoClassLevel.EXAM, rExam.entries[0].level)
        val merged = NoClassFeedParser.mergeByPrecedence(listOf(rExam, rCollege, rUni))
        val byDate = merged.associateBy { it.date }
        assertEquals("Term Exam Prep", byDate["2026-11-20"]?.holidayName)
        assertEquals("National Holiday", byDate["2026-11-21"]?.holidayName)
    }

    @Test
    fun labelledAnnouncementsAndAssignmentsAvoidIdCollisions() {
        val annCsv = """
            id,date,title,body,postedBy,pinned,batch
            n1,2026-11-15,Dean Notice,Check schedule,Dean,yes,H
            n2,2026-11-15,Batch B Notice,Hidden,Dean,no,B
        """.trimIndent()
        val annDean = AnnouncementFeedParser.parse(annCsv, batchCode = "H1", feedLabel = "Dean")
        assertEquals(1, annDean.announcements.size)
        assertEquals("Dean|n1", annDean.announcements[0].id)

        val asgCsv = """
            id,subject,classDate,text,deadline,batch
            a1,Pathology,2026-11-15,Submit logbook,2026-11-20,H1
        """.trimIndent()
        val asgLabs = AssignmentFeedParser.parse(asgCsv, batchCode = "H1", feedLabel = "Labs")
        assertEquals(1, asgLabs.entries.size)
        assertEquals("feed|Labs|a1", asgLabs.entries[0].itemId)

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = listOf(
                AssignmentItem(
                    id = "feed|Labs|a1",
                    subjectKey = "pathology",
                    subject = "Pathology",
                    date = "2026-11-15",
                    text = "Old text"
                )
            ),
            incomingEntries = asgLabs.entries
        )
        assertEquals(1, plan.itemsToUpdate.size)
        assertEquals("Submit logbook", plan.itemsToUpdate[0].text)
    }
}

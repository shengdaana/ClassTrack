package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaFeedParser
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.FeedTimetableParser
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.domain.feed.NoClassFeedParser
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.domain.timetable.NoClassVisibilityHelper
import io.github.introbird.classtrack.domain.timetable.PendingAssignmentMarkerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class FeedAndNoClassLogicTest {

    @Test
    fun feedConfigVersionComparisonAndHttpsManifestResolution() {
        assertTrue(FeedConfig.isUpdateAvailable(manifestVersion = 3, installedVersion = 2))
        assertFalse(FeedConfig.isUpdateAvailable(manifestVersion = 2, installedVersion = 2))
        assertFalse(FeedConfig.isUpdateAvailable(manifestVersion = 1, installedVersion = 2))

        assertNull(FeedConfig.resolveManifestUrl(null))
        assertNull(FeedConfig.resolveManifestUrl(FeedConfig.MANIFEST_URL))
        assertNull(FeedConfig.resolveManifestUrl("http://example.com/manifest.csv"))
        assertEquals(
            "https://example.com/manifest.csv",
            FeedConfig.resolveManifestUrl("  https://example.com/manifest.csv  ")
        )
    }

    @Test
    fun manifestParserParsesProgramsBatchesFeedsAndGlobalFallback() {
        val csv = """
            # Public class feed manifest
            type,col1,col2,col3,col4,col5
            program,cs_y2,CS Year 2 (2026-27),available
            program,cs_y3,CS Year 3,coming_soon
            batch,cs_y2,H1,H,101,106
            batch,cs_y3,A,,
            timetable,cs_y2,5,https://example.com/y2_timetable.csv
            fa,cs_y2,2,https://example.com/y2_fa.csv
            noclass,*,4,https://example.com/campus_noclass.csv
            timetable,cs_y3,1,http://insecure.example.com/y3.csv
        """.trimIndent()

        val parsed = ManifestParser.parse(csv)
        assertEquals(2, parsed.programs.size)
        assertTrue(parsed.programs[0].isAvailable)
        assertFalse(parsed.programs[1].isAvailable)

        assertEquals(2, parsed.batchesForProgram("cs_y2").size + parsed.batchesForProgram("cs_y3").size)
        val y2Batch = parsed.batchesForProgram("cs_y2").single()
        assertEquals("H1", y2Batch.batchCode)
        assertEquals('H', y2Batch.letter)
        assertEquals(101, y2Batch.rollFrom)
        assertEquals(106, y2Batch.rollTo)

        val y3Batch = parsed.batchesForProgram("cs_y3").single()
        assertNull(y3Batch.rollFrom)
        assertNull(y3Batch.rollTo)

        assertEquals(5, parsed.feedFor(FeedKind.TIMETABLE, "cs_y2")?.version)
        assertEquals(2, parsed.feedFor(FeedKind.FA, "cs_y2")?.version)
        // Global '*' noclass feed resolves for cs_y2
        assertEquals(4, parsed.feedFor(FeedKind.NOCLASS, "cs_y2")?.version)
        // HTTP feed URL was rejected
        assertNull(parsed.feedFor(FeedKind.TIMETABLE, "cs_y3"))
        assertTrue(parsed.errors.any { it.contains("https://") })
    }

    @Test
    fun feedTimetableParserFiltersBatchAndBuildsStableSlotKeys() {
        val csv = """
            id,date,startTime,endTime,subject,topic,faculty,venue,eventType,color,batch
            slot-mon-08,2026-11-16,8:00,9:00,Physics,Mechanics,Dr. Sen,LG 1/2,LECTURE,#EF6C00,
            slot-h-rot,2026-11-16,09:15,11:45,Systems Lab,Session A,,Lab 1,PRACTICAL,,H1
            slot-a-rot,2026-11-16,09:15,11:45,Networks Lab,Session A,,Lab 2,PRACTICAL,,A1
            slot-multi,2026-11-16,14:00,16:00,Chemistry,Lab,,,PRACTICAL,,G;H;I
        """.trimIndent()

        val result = FeedTimetableParser.parse(csv, programId = "cs_y2", batchCode = "H1", now = 5000L)
        assertTrue(result.errors.isEmpty())
        assertEquals(4, result.totalDataRows)
        assertEquals(3, result.events.size)

        val subjects = result.events.map { it.subject }
        assertTrue("Physics" in subjects)
        assertTrue("Systems Lab" in subjects)
        assertTrue("Chemistry" in subjects)
        assertFalse("Networks Lab" in subjects)

        val physEvent = result.events.first { it.subject == "Physics" }
        assertEquals("feed|slot-mon-08", physEvent.slotKey)
        assertEquals("08:00", physEvent.startTime)
        assertEquals("09:00", physEvent.endTime)
        assertEquals(FeedTimetableParser.ORIGIN_FEED_TIMETABLE, physEvent.originSource)
        assertFalse(physEvent.isEdited)
        assertFalse(physEvent.isCancelled)
    }

    @Test
    fun feedMergeEngineMigratesBuiltinProtectsEditedAndFlagsLargeDiffs() {
        val keptBuiltin = TimetableEvent(
            id = "b-edited-lec",
            date = "2026-11-16",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Physics (Edited)",
            seriesId = "physics|MON|08:00",
            slotKey = "feed|slot-1",
            originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
            packageTag = "H1_2026-27",
            isEdited = true
        )
        val uneditedBuiltin = TimetableEvent(
            id = "b-unedited",
            date = "2026-11-16",
            startTime = "12:00",
            endTime = "13:00",
            subject = "Chemistry",
            slotKey = "feed|slot-2",
            originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
            packageTag = "H1_2026-27",
            isEdited = false
        )
        val editedRotation = TimetableEvent(
            id = "b-posting-edited",
            date = "2026-11-16",
            startTime = "09:15",
            endTime = "11:45",
            subject = "Systems Lab",
            seriesId = "posting|sys1",
            slotKey = "posting|2026-11-16",
            originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
            packageTag = "H1_2026-27",
            isEdited = true
        )
        val personalEvent = TimetableEvent(
            id = "pers-1",
            date = "2026-11-16",
            startTime = "18:00",
            endTime = "19:00",
            subject = "Library",
            eventType = EventType.PERSONAL,
            originSource = "MANUAL"
        )

        val incoming = listOf(
            TimetableEvent(
                id = "in-1",
                date = "2026-11-16",
                startTime = "08:00",
                endTime = "09:00",
                subject = "Physics",
                slotKey = "feed|slot-1",
                originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE
            ),
            TimetableEvent(
                id = "in-2",
                date = "2026-11-16",
                startTime = "12:00",
                endTime = "13:00",
                subject = "Chemistry Updated",
                slotKey = "feed|slot-2",
                originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE
            )
        )

        // First load migrates legacy builtin: keeps edited non-rotation, deletes unedited & edited rotation, skips incoming slot-1
        val firstPlan = FeedMergeEngine.planTimetableMerge(
            existingEvents = listOf(keptBuiltin, uneditedBuiltin, editedRotation, personalEvent),
            incomingFeedEvents = incoming,
            programId = "cs_y2",
            migrateBuiltin = true,
            now = 9000L
        )

        assertEquals(setOf("b-unedited", "b-posting-edited"), firstPlan.eventsToDelete.map { it.id }.toSet())
        assertEquals(listOf("b-edited-lec"), firstPlan.eventsToUpdate.map { it.id })
        assertEquals("cs_y2", firstPlan.eventsToUpdate.single().packageTag)
        assertEquals(listOf("in-2"), firstPlan.eventsToInsert.map { it.id })
        assertEquals(1, firstPlan.diff.keptEdited)

        // Subsequent sync on FEED_TIMETABLE events: updates unedited, preserves edited, cancels vanished, flags >40% diff
        val f1Edited = TimetableEvent(
            id = "f-1",
            date = "2026-11-17",
            startTime = "08:00",
            endTime = "09:00",
            subject = "Custom Title",
            slotKey = "feed|f1",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_y2",
            isEdited = true
        )
        val f2Unedited = TimetableEvent(
            id = "f-2",
            date = "2026-11-17",
            startTime = "12:00",
            endTime = "13:00",
            subject = "Algorithms",
            slotKey = "feed|f2",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_y2"
        )
        val f3Vanished = TimetableEvent(
            id = "f-3",
            date = "2026-11-17",
            startTime = "14:00",
            endTime = "16:00",
            subject = "Physics",
            slotKey = "feed|f3",
            originSource = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
            packageTag = "cs_y2"
        )

        val secondPlan = FeedMergeEngine.planTimetableMerge(
            existingEvents = listOf(f1Edited, f2Unedited, f3Vanished, personalEvent),
            incomingFeedEvents = listOf(
                f1Edited.copy(id = "new-1", subject = "Server Title", isEdited = false),
                f2Unedited.copy(id = "new-2", venue = "New Hall", isEdited = false)
            ),
            programId = "cs_y2",
            migrateBuiltin = false,
            now = 9999L
        )

        assertEquals(0, secondPlan.diff.added)
        assertEquals(1, secondPlan.diff.updated)
        assertEquals(1, secondPlan.diff.cancelled)
        assertEquals(1, secondPlan.diff.keptEdited)
        assertTrue(secondPlan.diff.requiresSafetyConfirmation) // 2 / 3 = 66.7% > 40%
        assertTrue(secondPlan.eventsToDelete.isEmpty())
        val updatedF2 = secondPlan.eventsToUpdate.first { it.id == "f-2" }
        assertEquals("New Hall", updatedF2.venue)
        val cancelledF3 = secondPlan.eventsToUpdate.first { it.id == "f-3" }
        assertTrue(cancelledF3.isCancelled)
    }

    @Test
    fun faFeedParserFiltersBatchAndEncodesTitleSyllabus() {
        val csv = """
            id,date,startTime,endTime,subject,title,syllabus,venue,batch
            fa-phys-1,2026-12-05,09:00,10:00,Physics,FA-1 Theory,"Kinematics & Waves",Exam Hall A,ALL
            fa-other,2026-12-06,09:00,10:00,Chemistry,FA-1 Theory,"Thermodynamics",Exam Hall B,A1
        """.trimIndent()

        val result = FaFeedParser.parse(csv, programId = "cs_y2", batchCode = "H1")
        assertTrue(result.errors.isEmpty())
        assertEquals(1, result.events.size)

        val fa = result.events.single()
        assertEquals(EventType.EXAM, fa.eventType)
        assertEquals(FaTopicCodec.ORIGIN_FA_FEED, fa.originSource)
        assertTrue(FaTopicCodec.isFaEvent(fa))
        assertEquals("fa|fa-phys-1", fa.slotKey)

        val (title, syllabus) = FaTopicCodec.decode(fa.topic)
        assertEquals("FA-1 Theory", title)
        assertEquals("Kinematics & Waves", syllabus)
    }

    @Test
    fun noClassFeedParserExpandsInclusiveRangesAndVisibilityHelperFiltersClasses() {
        val csv = """
            id,startDate,endDate,title,notes
            winter,2026-12-24,2026-12-26,Winter Break,Campus closed
            rev,2026-11-29,2026-11-28,Convocation,
        """.trimIndent()

        val parsed = NoClassFeedParser.parse(csv)
        assertTrue(parsed.errors.isEmpty())
        assertEquals(5, parsed.holidays.size)
        assertTrue(parsed.holidays.all { it.holidayType == HolidayType.UNIVERSITY })
        assertTrue(parsed.holidays.all { NoClassFeedParser.isFeedNoClassHoliday(it) })
        assertEquals(
            listOf("2026-12-24", "2026-12-25", "2026-12-26", "2026-11-28", "2026-11-29"),
            parsed.holidays.map { it.date }
        )

        val noClassHoliday = parsed.holidays.first { it.date == "2026-12-24" }
        val nationalHoliday = AcademicHoliday(
            id = "hol-nat",
            date = "2026-12-27",
            holidayName = "Observed Day",
            holidayType = HolidayType.NATIONAL
        )
        val lec = TimetableEvent(id = "lec", date = "2026-12-24", startTime = "08:00", endTime = "09:00", subject = "Pathology", eventType = EventType.LECTURE)
        val prac = TimetableEvent(id = "prac", date = "2026-12-24", startTime = "09:15", endTime = "11:45", subject = "Posting", eventType = EventType.PRACTICAL)
        val personal = TimetableEvent(id = "pers", date = "2026-12-24", startTime = "10:00", endTime = "11:00", subject = "Study", eventType = EventType.PERSONAL)
        val fa = TimetableEvent(id = "fa", date = "2026-12-24", startTime = "12:00", endTime = "13:00", subject = "Microbiology", eventType = EventType.EXAM, originSource = FaTopicCodec.ORIGIN_FA_FEED)
        val acadDayLec = TimetableEvent(id = "acad-lec", date = "2026-12-27", startTime = "08:00", endTime = "09:00", subject = "Pharmacology", eventType = EventType.LECTURE)

        val hiddenMode = NoClassVisibilityHelper.filterVisibleEvents(
            events = listOf(lec, prac, personal, fa, acadDayLec),
            holidays = listOf(noClassHoliday, nationalHoliday),
            showScheduledOnNoClassDays = false
        )
        assertEquals(setOf("pers", "fa", "acad-lec"), hiddenMode.map { it.id }.toSet())

        val shownMode = NoClassVisibilityHelper.filterVisibleEvents(
            events = listOf(lec, prac, personal, fa, acadDayLec),
            holidays = listOf(noClassHoliday, nationalHoliday),
            showScheduledOnNoClassDays = true
        )
        assertEquals(5, shownMode.size)
    }

    @Test
    fun notificationTriggerCalculatorSeparatesAssessmentsAndExcludesFaFromNextClass() {
        val zone = ZoneId.of("Asia/Kolkata")
        val nowMillis = ZonedDateTime.of(
            LocalDate.of(2026, 11, 20),
            LocalTime.of(10, 0),
            zone
        ).toInstant().toEpochMilli()

        val regularLecture = TimetableEvent(
            id = "lec-1",
            date = "2026-11-20",
            startTime = "11:00",
            endTime = "12:00",
            subject = "Pathology",
            eventType = EventType.LECTURE
        )
        val faEvent = TimetableEvent(
            id = "fa-1",
            date = "2026-11-21",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Microbiology",
            topic = FaTopicCodec.encode("FA-2", "Virology"),
            venue = "Exam Hall",
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        val cancelledExam = TimetableEvent(
            id = "ex-canc",
            date = "2026-11-21",
            startTime = "14:00",
            endTime = "15:00",
            subject = "Pharmacology",
            eventType = EventType.EXAM,
            isCancelled = true
        )

        // Classes enabled, assessments disabled -> only regularLecture triggers on CHANNEL_NEXT_CLASS; FA does NOT
        val classOnlyPlan = NotificationTriggerCalculator.computePlan(
            events = listOf(regularLecture, faEvent, cancelledExam),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = true,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 15,
                notifyAssessments = false
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(1, classOnlyPlan.triggers.size)
        assertEquals(NotificationTriggerCalculator.CHANNEL_NEXT_CLASS, classOnlyPlan.triggers[0].channelId)
        assertTrue(classOnlyPlan.triggers[0].title.contains("Pathology"))

        // Assessments enabled -> 19:00 evening before (2026-11-20 19:00) + 1h before (2026-11-21 08:00)
        val assessmentPlan = NotificationTriggerCalculator.computePlan(
            events = listOf(regularLecture, faEvent, cancelledExam),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 15,
                notifyAssessments = true
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(2, assessmentPlan.triggers.size)
        assertTrue(assessmentPlan.triggers.all { it.channelId == NotificationTriggerCalculator.CHANNEL_ASSESSMENTS })
        assertTrue(assessmentPlan.triggers.all { it.eventId == faEvent.id })
        assertTrue(assessmentPlan.triggers.any { it.title == "Microbiology internal tomorrow" && it.body.contains("Exam Hall") })
        assertTrue(assessmentPlan.triggers.any { it.title.startsWith("Microbiology internal starts at ") && it.body == "Exam Hall" })
    }

    @Test
    fun pendingAssignmentMarkerHelperBuildsDatesAndSortsMonthDay() {
        val pending1 = AssignmentItem(
            id = "a1",
            subjectKey = "pathology",
            subject = "Pathology",
            date = "2026-11-18",
            text = "Slide notes",
            isDone = false,
            deadline = "2026-11-22",
            createdAt = 200L
        )
        val doneOnSameDay = AssignmentItem(
            id = "a2",
            subjectKey = "anatomy",
            subject = "Anatomy",
            date = "2026-11-22",
            text = "Completed chart",
            isDone = true,
            deadline = "2026-11-22",
            createdAt = 100L
        )
        val pending2 = AssignmentItem(
            id = "a3",
            subjectKey = "microbiology",
            subject = "Microbiology",
            date = "2026-11-22",
            text = "Culture worksheet",
            isDone = false,
            deadline = null,
            createdAt = 300L
        )

        val pendingDates = PendingAssignmentMarkerHelper.buildPendingDates(listOf(pending1, doneOnSameDay, pending2))
        assertEquals(setOf("2026-11-18", "2026-11-22"), pendingDates)

        val day22 = PendingAssignmentMarkerHelper.assignmentsForMonthDay(
            assignments = listOf(pending1, doneOnSameDay, pending2),
            dateIso = "2026-11-22"
        )
        assertEquals(listOf("a1", "a2"), day22.dueToday.map { it.id })
        assertEquals(listOf("a3", "a2"), day22.givenToday.map { it.id })
    }

    @Test
    fun faFeedParserParsesAndTrimsOptionalExamKindColumn() {
        val csv = """
            date,startTime,endTime,subject,title,syllabus,venue,kind
            2027-03-10,09:00,10:00,Physics,Unit 1 Quiz,Vectors;Motion,Room 101,  Quiz  
            2027-03-18,10:00,12:00,Mathematics,Midterm Assessment,Calculus,Hall A,ComprehensiveAssessmentLongLabel
            2027-03-25,14:00,15:00,Chemistry,Lab Test,Titration,Lab 2,
        """.trimIndent()

        val result = FaFeedParser.parse(
            csvContent = csv,
            programId = "class_a",
            batchCode = null
        )

        assertTrue(result.errors.isEmpty())
        assertEquals(3, result.events.size)
        assertEquals("Quiz", result.events[0].examKind)
        assertEquals("Comprehensiv", result.events[1].examKind)
        assertNull(result.events[2].examKind)
    }
}

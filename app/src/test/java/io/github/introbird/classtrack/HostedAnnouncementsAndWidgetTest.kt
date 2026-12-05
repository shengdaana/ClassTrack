package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.widget.WidgetContentSelector
import io.github.introbird.classtrack.widget.WidgetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class HostedAnnouncementsAndWidgetTest {

    @Test
    fun manifestAnnouncementAndAssignmentRespectProgramAndWildcardScoping() {
        val manifestCsv = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            program,CLASS_B_2026,Class B,available,
            announcement,*,2,https://example.org/ann-all.csv,
            announcement,CLASS_A_2025,5,https://example.org/ann-ii.csv,
            announcement,CLASS_B_2026,1,https://example.org/ann-i.csv,
            assignment,CLASS_A_2025,3,https://example.org/assign-ii.csv,
            assignment,*,1,https://example.org/assign-all.csv,
            assignment,CLASS_B_2026,4,https://example.org/assign-i.csv,
            announcement,CLASS_A_2025,9,http://insecure.org/ann.csv,
        """.trimIndent()

        val parsed = ManifestParser.parse(manifestCsv)
        val y2Announcements = parsed.feedsFor(FeedKind.ANNOUNCEMENT, "CLASS_A_2025")
        assertEquals(
            setOf("https://example.org/ann-all.csv", "https://example.org/ann-ii.csv"),
            y2Announcements.map { it.url }.toSet()
        )
        assertFalse(y2Announcements.any { it.url.contains("ann-i.csv") })
        assertFalse(y2Announcements.any { it.url.startsWith("http://") })

        val y1Assignments = parsed.feedsFor(FeedKind.ASSIGNMENT, "CLASS_B_2026")
        assertEquals(
            setOf("https://example.org/assign-i.csv", "https://example.org/assign-all.csv"),
            y1Assignments.map { it.url }.toSet()
        )
        assertFalse(y1Assignments.any { it.url.contains("assign-ii.csv") })
    }

    @Test
    fun announcementParserIgnoresUnknownColumnsSplitsLinksAndFiltersBatch() {
        val csv = """
            extra_flag,id,date,title,body,posted_by,attachment_urls,pinned,expires,batch,unused_col
            X1,a1,2026-11-18,Lab Schedule,"Report by 08:45 AM with lab coat.",Chemistry Dept,https://example.org/roster.pdf|http://bad.link|https://example.org/guidelines%20file.pdf,yes,2026-12-01,H,ignored
            X2,a2,2026-11-19,H1 Logbook Sign,"Bring completed slides.",Dr. Rao,,no,,H1,ignored
            X3,a3,2026-11-19,H2 Only Notice,"Ignore for H1.",Dr. Sen,,no,,H2,ignored
            X4,a4,2026-11-20,All Students,"General library note.",Academic Office,,,, ,ignored
        """.trimIndent()

        assertTrue(AnnouncementFeedParser.isValidAnnouncementCsv(csv))
        val parsed = AnnouncementFeedParser.parse(csvContent = csv, batchCode = "H1")
        assertTrue(parsed.errors.isEmpty())
        assertEquals(4, parsed.totalDataRows)
        assertEquals(listOf("a1", "a2", "a4"), parsed.announcements.map { it.id })

        val first = parsed.announcements.first { it.id == "a1" }
        assertTrue(first.isPinned)
        assertEquals("Chemistry Dept", first.postedBy)
        assertEquals(2, first.attachments.size)
        assertEquals("example.org/roster.pdf", first.attachments[0].displayName)
        assertEquals("example.org/guidelines file.pdf", first.attachments[1].displayName)
    }

    @Test
    fun announcementParserRejectsMalformedCsv() {
        val missingColumns = """
            id,date,title
            a1,2026-11-18,Missing body column
        """.trimIndent()
        assertFalse(AnnouncementFeedParser.isValidAnnouncementCsv(missingColumns))

        val badDatesOnly = """
            id,date,title,body
            a1,not-a-date,Bad Date,Some body
        """.trimIndent()
        assertFalse(AnnouncementFeedParser.isValidAnnouncementCsv(badDatesOnly))
    }

    @Test
    fun announcementFilterSortHidesExpiredOrdersPinnedThenNewestAndCountsUnread() {
        val csv = """
            id,date,title,body,posted_by,attachment_urls,pinned,expires,batch
            old_pinned,2026-11-10,Old Pinned,Pinned item,Dean,,yes,2026-11-25,
            expired_pinned,2026-11-19,Expired Pinned,Should be hidden,Dean,,yes,2026-11-17,
            expires_today,2026-11-18,Expires Today,Still visible today,Dean,,no,2026-11-18,
            newer_unpinned,2026-11-19,Newer Regular,Most recent regular notice,Office,,no,,
            older_unpinned,2026-11-12,Older Regular,Older notice,Office,,no,,
        """.trimIndent()

        val today = LocalDate.of(2026, 11, 18)
        val allParsed = AnnouncementFeedParser.parse(csvContent = csv, batchCode = "H1").announcements
        val active = AnnouncementFeedParser.filterAndSort(
            announcements = allParsed,
            batchCode = "H1",
            today = today
        )

        assertEquals(
            listOf("old_pinned", "newer_unpinned", "expires_today", "older_unpinned"),
            active.map { it.id }
        )
        assertFalse(active.any { it.id == "expired_pinned" })

        val readIds = setOf("old_pinned", "expires_today", "nonexistent_id")
        assertEquals(2, AnnouncementFeedParser.unreadCount(active, readIds))
    }

    @Test
    fun assignmentParserAndAllFiveMergeCasesWorkAccurately() {
        val incomingCsv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch,extra_col
            new_1,Pharmacology,2026-11-20,Review cholinergic agonists table,Dr. Nair,2026-11-26,Pharm Office,https://example.org/cholinergic.pdf,H1,ignored
            upd_1,Pathology,2026-11-18,Updated Hematology slides 1-10,Dr. Sen,2026-11-24,Dr. Sen,https://example.org/slides-revised.pdf,,ignored
            other_b,Surgery,2026-11-20,Only for A1,Dr. Das,2026-11-22,Surgery,,A1,ignored
        """.trimIndent()

        assertTrue(AssignmentFeedParser.isValidAssignmentCsv(incomingCsv))
        val parsed = AssignmentFeedParser.parse(incomingCsv, batchCode = "H1")
        assertTrue(parsed.errors.isEmpty())
        assertEquals(listOf("feed|new_1", "feed|upd_1"), parsed.entries.map { it.itemId })

        val postedByMap = AssignmentFeedParser.extractPostedByMap(listOf(incomingCsv))
        assertEquals("Pharm Office", postedByMap["feed|new_1"])
        assertEquals("Dr. Sen", postedByMap["feed|upd_1"])

        val existing = listOf(
            // Case 2: Existing feed row, marked done by student, server updates text & attachments
            AssignmentItem(
                id = "feed|upd_1",
                subjectKey = AssignmentItem.normalizeSubjectKey("Pathology"),
                subject = "Pathology",
                date = "2026-11-18",
                text = "Old Hematology slides 1-5",
                isDone = true,
                teacher = "Dr. Sen",
                deadline = "2026-11-22",
                attachments = AssignmentAttachmentHelper.encode(emptyList()),
                createdAt = 100L,
                updatedAt = 100L
            ),
            // Case 3: Vanished feed row with isDone = false -> must delete
            AssignmentItem(
                id = "feed|vanished_pending",
                subjectKey = "microbiology",
                subject = "Microbiology",
                date = "2026-11-15",
                text = "Pending vanished task",
                isDone = false,
                createdAt = 100L,
                updatedAt = 100L
            ),
            // Case 4: Vanished feed row with isDone = true -> must also delete
            AssignmentItem(
                id = "feed|vanished_done",
                subjectKey = "microbiology",
                subject = "Microbiology",
                date = "2026-11-14",
                text = "Done vanished task",
                isDone = true,
                createdAt = 100L,
                updatedAt = 100L
            ),
            // Case 5: Student-created assignment (never modified or deleted)
            AssignmentItem(
                id = "student-local-uuid-123",
                subjectKey = "pathology",
                subject = "Pathology",
                date = "2026-11-18",
                text = "My personal revision checklist",
                isDone = false,
                createdAt = 200L,
                updatedAt = 200L
            )
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = existing,
            incomingEntries = parsed.entries,
            now = 9999L
        )

        // Case 1: new row inserted
        assertEquals(listOf("feed|new_1"), plan.itemsToInsert.map { it.id })
        assertFalse(plan.itemsToInsert.single().isDone)
        assertTrue(plan.itemsToInsert.single().attachments.contains("https://example.org/cholinergic.pdf"))

        // Case 2: updated fields while keeping student's isDone = true
        assertEquals(listOf("feed|upd_1"), plan.itemsToUpdate.map { it.id })
        val updatedItem = plan.itemsToUpdate.single()
        assertEquals("Updated Hematology slides 1-10", updatedItem.text)
        assertEquals("2026-11-24", updatedItem.deadline)
        assertTrue(updatedItem.isDone)
        assertTrue(updatedItem.attachments.contains("slides-revised.pdf"))

        // Case 3 & 4: delete both vanished_pending and vanished_done; Case 5: never touch student item
        assertEquals(setOf("feed|vanished_pending", "feed|vanished_done"), plan.itemsToDelete.map { it.id }.toSet())
        assertFalse(plan.itemsToDelete.any { it.id == "student-local-uuid-123" })
        assertFalse(plan.itemsToUpdate.any { it.id == "student-local-uuid-123" })
    }

    @Test
    fun widgetContentSelectorCoversAllStatesExcludesFaCancelledAndNoClassAndSkipsUpNextDuplicate() {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2026, 11, 20)
        val todayIso = today.toString()

        val c1 = TimetableEvent(
            id = "c1",
            date = todayIso,
            startTime = "08:00",
            endTime = "09:00",
            subject = "Pathology",
            eventType = EventType.LECTURE
        )
        val c2 = TimetableEvent(
            id = "c2",
            date = todayIso,
            startTime = "09:30",
            endTime = "10:30",
            subject = "Pharmacology",
            eventType = EventType.LECTURE
        )
        val c3 = TimetableEvent(
            id = "c3",
            date = todayIso,
            startTime = "11:00",
            endTime = "12:00",
            subject = "Microbiology",
            eventType = EventType.PRACTICAL
        )
        val c4 = TimetableEvent(
            id = "c4",
            date = todayIso,
            startTime = "14:00",
            endTime = "15:00",
            subject = "Forensic Medicine",
            eventType = EventType.LECTURE
        )
        val cancelled = TimetableEvent(
            id = "canc",
            date = todayIso,
            startTime = "09:05",
            endTime = "09:25",
            subject = "Cancelled Class",
            eventType = EventType.LECTURE,
            isCancelled = true
        )
        val faEvent = TimetableEvent(
            id = "fa",
            date = todayIso,
            startTime = "09:10",
            endTime = "09:40",
            subject = "Pathology FA",
            eventType = EventType.EXAM,
            topic = FaTopicCodec.encode("FA-1", "General Pathology"),
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        val events = listOf(c1, c2, c3, c4, cancelled, faEvent)

        // 1. InProgress at 08:30 -> hero = c1 (50% progress), upcoming = [c2, c3, c4] (FA & cancelled excluded)
        val at0830 = ZonedDateTime.of(today, LocalTime.of(8, 30), zone)
        val inProgress = WidgetContentSelector.select(events, emptyList(), at0830) as WidgetState.InProgress
        assertEquals("c1", inProgress.event.id)
        assertEquals(0.5f, inProgress.progress, 0.01f)
        assertEquals(listOf("c2", "c3", "c4"), inProgress.upcoming.map { it.id })

        // 2. UpNext at 09:05 -> hero = c2; compact rows MUST NOT repeat c2 (only c3, c4 after Up next)
        val at0905 = ZonedDateTime.of(today, LocalTime.of(9, 5), zone)
        val upNext = WidgetContentSelector.select(events, emptyList(), at0905) as WidgetState.UpNext
        assertEquals("c2", upNext.event.id)
        assertEquals(listOf("c3", "c4"), upNext.upcoming.map { it.id })
        assertFalse(upNext.upcoming.any { it.id == "c2" })

        // Next boundary from 09:05 should be c2 start at 09:30 (ignoring cancelled/FA at 09:10 & 09:25)
        val expected0930 = ZonedDateTime.of(today, LocalTime.of(9, 30), zone).toInstant().toEpochMilli()
        assertEquals(expected0930, WidgetContentSelector.nextBoundaryMillis(events, emptyList(), at0905))

        // 3. DoneForToday at 16:00 -> boundary is tomorrow 00:05
        val at1600 = ZonedDateTime.of(today, LocalTime.of(16, 0), zone)
        assertEquals(WidgetState.DoneForToday, WidgetContentSelector.select(events, emptyList(), at1600))
        val expectedMidnight = today.plusDays(1).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
        assertEquals(expectedMidnight, WidgetContentSelector.nextBoundaryMillis(events, emptyList(), at1600))

        // 4. University No-Class day hides academic lectures/practicals -> NoClassesToday
        val uniHoliday = AcademicHoliday(
            id = "nc|winter",
            date = todayIso,
            holidayName = "Winter Break",
            holidayType = HolidayType.UNIVERSITY
        )
        assertEquals(
            WidgetState.NoClassesToday,
            WidgetContentSelector.select(events, listOf(uniHoliday), at0830)
        )
        assertEquals(
            WidgetState.NoClassesToday,
            WidgetContentSelector.select(emptyList(), emptyList(), at0830)
        )
    }
}

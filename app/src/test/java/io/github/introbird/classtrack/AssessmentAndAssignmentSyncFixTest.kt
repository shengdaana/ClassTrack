package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.DuplicateFeedEventCleaner
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedAssignmentEntry
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests verifying Fix 1:
 * - Same-id FA updates modify the item in place (including past -> future dates and examKind).
 * - Removed FA rows (and header-only feeds) delete unedited rows instead of cancelling them.
 * - Locally edited FA rows survive removal.
 * - Legacy unedited cancelled FA rows are detected for cleanup while edited/timetable rows survive.
 * - Removed feed assignments are deleted even when marked done, while student assignments survive.
 */
class AssessmentAndAssignmentSyncFixTest {

    private fun faEvent(
        id: String = "fa|row-1",
        slotKey: String? = "fa|row-1",
        date: String = "2026-04-01",
        startTime: String = "09:00",
        endTime: String = "10:00",
        subject: String = "Pathology",
        title: String = "FA 1",
        syllabus: String = "Cell injury",
        venue: String? = "Hall A",
        examKind: String? = "FA",
        tag: String? = null,
        feedKey: String? = "fa|*",
        isCancelled: Boolean = false,
        isEdited: Boolean = false
    ) = TimetableEvent(
        id = id,
        date = date,
        startTime = startTime,
        endTime = endTime,
        subject = subject,
        topic = FaTopicCodec.encode(title, syllabus),
        venue = venue,
        eventType = EventType.EXAM,
        originSource = FaTopicCodec.ORIGIN_FA_FEED,
        packageTag = "mbbs_2",
        slotKey = slotKey,
        feedKey = feedKey,
        examKind = examKind,
        tag = tag,
        isCancelled = isCancelled,
        isEdited = isEdited
    )

    @Test
    fun faSameIdWithNewDateAndFieldsUpdatesInPlaceIncludingPastToFuture() {
        val existingPast = faEvent(
            date = "2025-12-01",
            startTime = "09:00",
            endTime = "10:00",
            examKind = "FA",
            isCancelled = true
        )
        val incomingFuture = faEvent(
            date = "2027-02-15",
            startTime = "11:00",
            endTime = "12:30",
            title = "FA 1 Revised",
            syllabus = "Neoplasia",
            venue = "Auditorium",
            examKind = "MCQ",
            tag = "MCQ",
            isCancelled = false
        )

        val plan = FeedMergeEngine.planMultiFeedFaMerge(
            existingEvents = listOf(existingPast),
            incomingFaByFeedKey = mapOf("fa|*" to listOf(incomingFuture)),
            activeFaFeedKeys = setOf("fa|*"),
            removedFaFeedKeys = emptySet(),
            programId = "mbbs_2",
            now = 5000L
        )

        assertTrue(plan.eventsToInsert.isEmpty())
        assertTrue(plan.eventsToDelete.isEmpty())
        assertEquals(1, plan.eventsToUpdate.size)
        val updated = plan.eventsToUpdate.single()
        assertEquals(existingPast.id, updated.id)
        assertEquals("2027-02-15", updated.date)
        assertEquals("11:00", updated.startTime)
        assertEquals("12:30", updated.endTime)
        assertEquals("Auditorium", updated.venue)
        assertEquals("MCQ", updated.examKind)
        assertEquals("MCQ", updated.tag)
        assertEquals(false, updated.isCancelled)
    }

    @Test
    fun faRemovedRowIsDeletedNotCancelled() {
        val kept = faEvent(id = "fa|keep", slotKey = "fa|keep")
        val removed = faEvent(id = "fa|gone", slotKey = "fa|gone", isCancelled = false)

        val plan = FeedMergeEngine.planMultiFeedFaMerge(
            existingEvents = listOf(kept, removed),
            incomingFaByFeedKey = mapOf("fa|*" to listOf(kept)),
            activeFaFeedKeys = setOf("fa|*"),
            removedFaFeedKeys = emptySet(),
            programId = "mbbs_2",
            now = 5000L
        )

        assertTrue(plan.eventsToInsert.isEmpty())
        assertTrue(plan.eventsToUpdate.isEmpty())
        assertEquals(listOf("fa|gone"), plan.eventsToDelete.map { it.id })
        assertEquals(1, plan.diff.cancelled)
    }

    @Test
    fun faHeaderOnlyFeedDeletesAllUneditedAndKeepsLocallyEdited() {
        val unedited = faEvent(id = "fa|u1", slotKey = "fa|u1", isEdited = false)
        val edited = faEvent(id = "fa|e1", slotKey = "fa|e1", isEdited = true)

        val plan = FeedMergeEngine.planMultiFeedFaMerge(
            existingEvents = listOf(unedited, edited),
            incomingFaByFeedKey = mapOf("fa|*" to emptyList()),
            activeFaFeedKeys = setOf("fa|*"),
            removedFaFeedKeys = emptySet(),
            programId = "mbbs_2",
            now = 5000L
        )

        assertTrue(plan.eventsToInsert.isEmpty())
        assertTrue(plan.eventsToUpdate.isEmpty())
        assertEquals(listOf("fa|u1"), plan.eventsToDelete.map { it.id })
        assertEquals(1, plan.diff.keptEdited)
    }

    @Test
    fun legacyCancelledFaRowsAreCleanedWhileEditedAndTimetableRowsSurvive() {
        val legacyCancelledUnedited = faEvent(
            id = "old-scheme-fa-1",
            slotKey = "fa|old|key",
            feedKey = null,
            isCancelled = true,
            isEdited = false
        )
        val editedCancelledFa = faEvent(
            id = "fa|edited",
            isCancelled = true,
            isEdited = true
        )
        val activeFa = faEvent(
            id = "fa|active",
            isCancelled = false,
            isEdited = false
        )
        val cancelledLecture = TimetableEvent(
            id = "tt|lec-1",
            date = "2026-04-02",
            startTime = "10:00",
            endTime = "11:00",
            subject = "Anatomy",
            eventType = EventType.LECTURE,
            originSource = FeedMergeEngine.ORIGIN_FEED_TIMETABLE,
            isCancelled = true,
            isEdited = false
        )

        val found = DuplicateFeedEventCleaner.findLegacyCancelledFaEvents(
            listOf(legacyCancelledUnedited, editedCancelledFa, activeFa, cancelledLecture)
        )

        assertEquals(listOf("old-scheme-fa-1"), found.map { it.id })
    }

    @Test
    fun removedFeedAssignmentIsDeletedEvenWhenDoneWhileStudentAssignmentSurvives() {
        val doneFeedRemoved = AssignmentItem(
            id = "feed|a1",
            subjectKey = "path",
            subject = "Pathology",
            date = "2026-04-01",
            text = "Worksheet 1",
            isDone = true
        )
        val studentAdded = AssignmentItem(
            id = "manual-1",
            subjectKey = "anat",
            subject = "Anatomy",
            date = "2026-04-02",
            text = "My own notes",
            isDone = false
        )
        val keptFeedEntry = FeedAssignmentEntry(
            rawId = "a2",
            itemId = "feed|a2",
            subject = "Pharmacology",
            subjectKey = "pharm",
            classDate = "2026-04-03",
            text = "Lab record",
            teacher = null,
            deadline = null,
            postedBy = "Dept",
            attachmentsEncoded = ""
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = listOf(doneFeedRemoved, studentAdded),
            incomingEntries = listOf(keptFeedEntry),
            now = 5000L
        )

        assertEquals(listOf("feed|a1"), plan.itemsToDelete.map { it.id })
        assertEquals(listOf("feed|a2"), plan.itemsToInsert.map { it.id })
        assertTrue(plan.itemsToUpdate.isEmpty())
    }
}

package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.MultiFeedSyncHelper
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class AssignmentFeedCleanupLogicTest {

    @Test
    fun removedFromFeedDeletesPendingFeedItemAndKeepsPresentOnes() {
        val incomingCsv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch
            keep_1,Pathology,2026-11-20,Read slides 1-10,Dr. Sen,2026-11-25,Dr. Sen,,
        """.trimIndent()
        val parsed = AssignmentFeedParser.parse(incomingCsv, batchCode = "A1")
        assertTrue(parsed.isValidPayload)

        val existing = listOf(
            AssignmentItem(
                id = "feed|keep_1",
                subjectKey = "pathology",
                subject = "Pathology",
                date = "2026-11-20",
                text = "Read slides 1-10",
                isDone = false,
                teacher = "Dr. Sen",
                deadline = "2026-11-25"
            ),
            AssignmentItem(
                id = "feed|removed_1",
                subjectKey = "anatomy",
                subject = "Anatomy",
                date = "2026-11-21",
                text = "Complete osteology sheet",
                isDone = false
            )
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = existing,
            incomingEntries = parsed.entries,
            now = 5000L
        )
        assertEquals(listOf("feed|removed_1"), plan.itemsToDelete.map { it.id })
        assertTrue(plan.itemsToInsert.isEmpty())
        assertTrue(plan.itemsToUpdate.isEmpty())
    }

    @Test
    fun lastOneRemovedFromHeaderOnlyFeedDeletesAllFeedAssignments() {
        val headerOnlyCsv = "id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch\n"
        assertNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.ASSIGNMENT, headerOnlyCsv))
        assertTrue(AssignmentFeedParser.isValidAssignmentCsv(headerOnlyCsv))

        val parsed = AssignmentFeedParser.parse(headerOnlyCsv, batchCode = "A1")
        assertTrue(parsed.isValidPayload)
        assertTrue(parsed.entries.isEmpty())

        val existing = listOf(
            AssignmentItem(
                id = "feed|last_item",
                subjectKey = "chemistry",
                subject = "Chemistry",
                date = "2026-11-22",
                text = "Balance redox equations",
                isDone = false
            ),
            AssignmentItem(
                id = "student-keep-1",
                subjectKey = "chemistry",
                subject = "Chemistry",
                date = "2026-11-22",
                text = "Personal study note",
                isDone = false
            )
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = existing,
            incomingEntries = parsed.entries,
            now = 5000L
        )
        assertEquals(listOf("feed|last_item"), plan.itemsToDelete.map { it.id })
        assertFalse(plan.itemsToDelete.any { it.id == "student-keep-1" })
    }

    @Test
    fun markedDoneFeedAssignmentIsRemovedWhenDroppedFromFeed() {
        val headerOnlyCsv = "id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch"
        val parsed = AssignmentFeedParser.parse(headerOnlyCsv, batchCode = "A1")
        assertTrue(parsed.isValidPayload)

        val existing = listOf(
            AssignmentItem(
                id = "feed|done_vanished",
                subjectKey = "biology",
                subject = "Biology",
                date = "2026-11-20",
                text = "Draw cell cycle",
                isDone = true
            )
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = existing,
            incomingEntries = parsed.entries,
            now = 6000L
        )
        assertEquals(listOf("feed|done_vanished"), plan.itemsToDelete.map { it.id })
    }

    @Test
    fun studentCreatedAssignmentIsKeptPendingAndDoneEvenOnEmptyFeed() {
        val headerOnlyCsv = "id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch"
        val parsed = AssignmentFeedParser.parse(headerOnlyCsv, batchCode = "A1")
        assertTrue(parsed.isValidPayload)

        val existing = listOf(
            AssignmentItem(
                id = "local-uuid-1",
                subjectKey = "physics",
                subject = "Physics",
                date = "2026-11-18",
                text = "My own lab record",
                isDone = false
            ),
            AssignmentItem(
                id = "local-uuid-2",
                subjectKey = "physics",
                subject = "Physics",
                date = "2026-11-19",
                text = "Already finished homework",
                isDone = true
            )
        )

        val plan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = existing,
            incomingEntries = parsed.entries,
            now = 7000L
        )
        assertEquals(0, plan.totalChanges)
        assertTrue(plan.itemsToDelete.isEmpty())
    }

    @Test
    fun invalidOrFailedAssignmentPayloadsAreRejectedBeforeMerge() {
        val htmlPage = "<!DOCTYPE html><html><body>Sign in</body></html>"
        assertNotNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.ASSIGNMENT, htmlPage))
        assertFalse(AssignmentFeedParser.isValidAssignmentCsv(htmlPage))

        val blankFile = "   \n  "
        assertNotNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.ASSIGNMENT, blankFile))
        assertFalse(AssignmentFeedParser.isValidAssignmentCsv(blankFile))

        val missingColumns = "title,notes\nTask,Notes"
        assertNotNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.ASSIGNMENT, missingColumns))
        assertFalse(AssignmentFeedParser.parse(missingColumns).isValidPayload)

        val allInvalidRows = """
            id,subject,class_date,text
            row1,Physics,not-a-date,Valid text
            ,Chemistry,2026-11-20,Missing id
        """.trimIndent()
        val parsedInvalidRows = AssignmentFeedParser.parse(allInvalidRows)
        assertFalse(parsedInvalidRows.isValidPayload)
    }

    @Test
    fun previouslyEditedFeedAssignmentIsStillControlledAndUpdatedOrDeletedByFeed() {
        val existingPreviouslyEdited = AssignmentItem(
            id = "feed|legacy_edited",
            subjectKey = "pathology",
            subject = "Pathology",
            date = "2026-11-20",
            text = "Locally tweaked copy from older build",
            isDone = true,
            teacher = "Old Teacher",
            createdAt = 100L,
            updatedAt = 999L
        )

        val incomingCsv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch
            legacy_edited,Pathology,2026-11-20,Canonical feed text,Dr. Nair,2026-11-28,Dept,,
        """.trimIndent()
        val parsed = AssignmentFeedParser.parse(incomingCsv)

        val updatePlan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = listOf(existingPreviouslyEdited),
            incomingEntries = parsed.entries,
            now = 5000L
        )
        assertEquals(1, updatePlan.itemsToUpdate.size)
        assertEquals("Canonical feed text", updatePlan.itemsToUpdate.single().text)
        assertTrue(updatePlan.itemsToUpdate.single().isDone)

        val deletePlan = FeedMergeEngine.planAssignmentMerge(
            existingAssignments = listOf(existingPreviouslyEdited),
            incomingEntries = emptyList(),
            now = 5000L
        )
        assertEquals(listOf("feed|legacy_edited"), deletePlan.itemsToDelete.map { it.id })
    }

    @Test
    fun notificationIdsForRemovedAssignmentMatchScheduledTriggerIds() {
        val zone = ZoneId.of("Asia/Kolkata")
        val deadlineDate = LocalDate.of(2026, 11, 25)
        val nowMillis = ZonedDateTime.of(LocalDate.of(2026, 11, 23), LocalTime.of(8, 0), zone)
            .toInstant()
            .toEpochMilli()
        val item = AssignmentItem(
            id = "feed|a_due_1",
            subjectKey = "physics",
            subject = "Physics",
            date = "2026-11-20",
            text = "Submit assignment",
            isDone = false,
            deadline = deadlineDate.toString()
        )
        val plan = NotificationTriggerCalculator.computePlan(
            events = emptyList(),
            assignments = listOf(item),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = true,
                leadMinutes = 10
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(2, plan.triggers.size)
        val computedIds = NotificationTriggerCalculator.assignmentNotificationIds(item, zone).toSet()
        assertEquals(plan.triggers.map { it.notificationId }.toSet(), computedIds)
        assertTrue(plan.triggers.all { it.assignmentId == item.id })
    }
}

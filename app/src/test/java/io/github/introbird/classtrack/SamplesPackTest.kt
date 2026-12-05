package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.ChangesFeedParser
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.feed.CsvDetectedType
import io.github.introbird.classtrack.domain.feed.FaFeedParser
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.feed.FeedTimetableParser
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.domain.feed.NoClassFeedParser
import io.github.introbird.classtrack.domain.feed.OfflineCsvBatchImporter
import io.github.introbird.classtrack.domain.feed.PatternExpander
import io.github.introbird.classtrack.domain.feed.RotationExpander
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SamplesPackTest {

    private fun resolveSamplesDir(): File {
        val candidates = listOf(
            File("samples"),
            File("../samples"),
            File("../../samples")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate root samples/ from ${File(".").absolutePath}")
    }

    private fun readSample(fileName: String): String {
        val file = File(resolveSamplesDir(), fileName)
        assertTrue("Expected sample file to exist: ${file.absolutePath}", file.isFile)
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun allTenSampleFilesAreAutoDetectedAndValid() {
        val expected = listOf(
            "manifest.csv" to CsvDetectedType.MANIFEST,
            "batches.csv" to CsvDetectedType.BATCH,
            "timetable.csv" to CsvDetectedType.TIMETABLE,
            "pattern.csv" to CsvDetectedType.PATTERN,
            "rotation.csv" to CsvDetectedType.ROTATION,
            "changes.csv" to CsvDetectedType.CHANGES,
            "fa.csv" to CsvDetectedType.FA,
            "noclass.csv" to CsvDetectedType.NOCLASS,
            "announcements.csv" to CsvDetectedType.ANNOUNCEMENT,
            "assignments.csv" to CsvDetectedType.ASSIGNMENT
        )

        expected.forEach { (fileName, expectedType) ->
            val csv = readSample(fileName)
            val detected = FeedLinkTester.detectType(csv, fileNameHint = fileName)
            assertEquals("Failed detectType for $fileName", expectedType, detected)

            val summary = FeedLinkTester.inspectCsvContent(csv, fileNameHint = fileName)
            assertEquals(expectedType, summary.detectedType)
            assertNull("Unexpected inspection error for $fileName: ${summary.error}", summary.error)
            assertTrue("Expected warnings to be empty for $fileName, got ${summary.warnings}", summary.warnings.isEmpty())
            assertTrue("Expected non-zero rows for $fileName", summary.dataRowCount > 0)
            assertTrue("Expected non-zero expanded count for $fileName", summary.expandedCount > 0)
        }
    }

    @Test
    fun manifestAndBatchesParseCleanlyFor2027ClassACohort() {
        val manifest = ManifestParser.parse(readSample("manifest.csv"))
        assertTrue(manifest.errors.isEmpty())
        assertTrue(manifest.warnings.isEmpty())
        assertEquals(2, manifest.programs.size)
        assertTrue(manifest.programs.first { it.programId == "CLASS_A_2027" }.isAvailable)
        assertFalse(manifest.programs.first { it.programId == "CLASS_A_FALL_2027" }.isAvailable)
        assertEquals(4, manifest.batchesForProgram("CLASS_A_2027").size)
        assertEquals(8, manifest.allRelevantFeedsFor("CLASS_A_2027").size)

        val batches = OfflineCsvBatchImporter.parseBatchCsv(readSample("batches.csv"))
        assertTrue(batches.errors.isEmpty())
        assertEquals(4, batches.batches.size)
        assertEquals(1, batches.batches.first { it.batchCode == "A1" }.rollFrom)
        assertEquals(25, batches.batches.first { it.batchCode == "A1" }.rollTo)
        assertEquals(76, batches.batches.first { it.batchCode == "B2" }.rollFrom)
        assertEquals(100, batches.batches.first { it.batchCode == "B2" }.rollTo)
    }

    @Test
    fun patternRotationTimetableFaKindAndCompositeScheduleEngineWorkTogether() {
        val tt = FeedTimetableParser.parse(
            csvContent = readSample("timetable.csv"),
            programId = "CLASS_A_2027",
            batchCode = "A1",
            feedLabel = "Campus"
        )
        assertTrue(tt.errors.isEmpty())
        assertEquals(5, tt.events.size)

        val pat = PatternExpander.parse(
            csvContent = readSample("pattern.csv"),
            programId = "CLASS_A_2027",
            batchCode = "A1",
            feedLabel = "Core"
        )
        assertTrue(pat.errors.isEmpty())
        assertTrue(pat.events.any { it.subject == "Mathematics" })
        assertTrue(pat.events.any { it.subject == "Physics" })
        assertTrue(pat.events.any { it.subject == "English" })
        // Skip date 2027-03-26 on pat_math must not emit an event
        assertFalse(pat.events.any { it.subject == "Mathematics" && it.date == "2027-03-26" })
        // Biweekly pat_eng emits week 0 (2027-01-28), skips week 1 (2027-02-04), emits week 2 (2027-02-11)
        assertTrue(pat.events.any { it.subject == "English" && it.date == "2027-01-28" })
        assertFalse(pat.events.any { it.subject == "English" && it.date == "2027-02-04" })
        assertTrue(pat.events.any { it.subject == "English" && it.date == "2027-02-11" })

        val rot = RotationExpander.parse(
            csvContent = readSample("rotation.csv"),
            programId = "CLASS_A_2027",
            batchCode = "A1",
            feedLabel = "Labs"
        )
        assertTrue(rot.errors.isEmpty())
        assertTrue(rot.events.isNotEmpty())
        assertTrue(rot.events.all { it.eventType == EventType.PRACTICAL })
        assertTrue(rot.events.all { it.subject == "Computer Lab Posting" })

        val fa = FaFeedParser.parse(
            csvContent = readSample("fa.csv"),
            programId = "CLASS_A_2027",
            batchCode = "A1",
            feedLabel = "Assessments"
        )
        assertTrue(fa.errors.isEmpty())
        assertEquals(3, fa.events.size)
        val mathExam = fa.events.first { it.date == "2027-03-03" }
        assertTrue(FaTopicCodec.isReplacingFa(mathExam))
        assertEquals("Quiz", mathExam.examKind)
        assertEquals("Lab Exam", fa.events.first { it.date == "2027-03-17" }.examKind)
        assertEquals("Midterm", fa.events.first { it.date == "2027-04-08" }.examKind)

        val changes = ChangesFeedParser.parse(
            csvContent = readSample("changes.csv"),
            programId = "CLASS_A_2027",
            feedKey = "changes|label:weekly"
        )
        assertTrue(changes.errors.isEmpty())
        assertEquals(3, changes.changes.size)

        val composed = CompositeScheduleEngine.compose(
            baseEvents = tt.events + pat.events + rot.events + fa.events,
            changes = changes.changes,
            batchCode = "A1"
        )

        // 2027-02-10 Mathematics replaced by Applied Linear Algebra Workshop
        val feb10 = composed.events.filter { it.date == "2027-02-10" }
        assertTrue(feb10.any { it.topic == "Applied Linear Algebra Workshop" })

        // 2027-02-15 Computer Lab Posting cancelled for A1
        val feb15Lab = composed.events.first { it.date == "2027-02-15" && it.subject == "Computer Lab Posting" }
        assertTrue(feb15Lab.isCancelled)

        // 2027-02-19 added Problem Solving Clinic session
        assertTrue(composed.events.any { it.date == "2027-02-19" && it.topic == "Problem Solving Clinic" })

        // 2027-03-03 FA replaces Mathematics lecture
        val mar03 = composed.events.filter { it.date == "2027-03-03" }
        assertTrue(mar03.any { FaTopicCodec.isFaEvent(it) && it.subject == "Mathematics" })
        assertFalse(mar03.any { !FaTopicCodec.isFaEvent(it) && it.subject == "Mathematics" })
    }

    @Test
    fun noClassPrecedenceAndNoticesAndAssignmentsParseCleanly() {
        val noClass = NoClassFeedParser.parse(readSample("noclass.csv"), feedLabel = "Holidays")
        assertTrue(noClass.errors.isEmpty())
        assertEquals(11, noClass.holidays.size)
        val apr28 = noClass.holidays.first { it.date == "2027-04-28" }
        assertEquals("Annual Convocation Holiday", apr28.holidayName)

        val announcements = AnnouncementFeedParser.parse(
            csvContent = readSample("announcements.csv"),
            batchCode = "A1",
            feedLabel = "Notices"
        )
        assertTrue(announcements.errors.isEmpty())
        assertEquals(3, announcements.announcements.size)
        val sorted = AnnouncementFeedParser.filterAndSort(
            announcements = announcements.announcements,
            batchCode = "A1",
            today = LocalDate.of(2027, 3, 15)
        )
        assertEquals(3, sorted.size)
        assertTrue(sorted.first().isPinned)
        val badgeAnnouncement = announcements.announcements.first { it.id.endsWith("ann_2027_01") }
        assertEquals("Lab Badge Guide", badgeAnnouncement.attachments.single().displayName)
        val libraryAnnouncement = announcements.announcements.first { it.id.endsWith("ann_2027_02") }
        assertEquals(
            "example.org/classtrack/2027/library-h...",
            libraryAnnouncement.attachments.single().displayName
        )

        val assignments = AssignmentFeedParser.parse(
            csvContent = readSample("assignments.csv"),
            batchCode = "A1",
            feedLabel = "Coursework"
        )
        assertTrue(assignments.errors.isEmpty())
        assertEquals(3, assignments.entries.size)
        val labAsg = assignments.entries.first { it.rawId == "asg_2027_2" }
        assertEquals("Lab Instructors", labAsg.postedBy)
        val labAttachments = io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
            .decode(labAsg.attachmentsEncoded)
        assertEquals(2, labAttachments.size)
        assertEquals("Lab Sheet", labAttachments[0].displayName)
        assertEquals("example.org/classtrack/2027/rubric", labAttachments[1].displayName)
    }
}

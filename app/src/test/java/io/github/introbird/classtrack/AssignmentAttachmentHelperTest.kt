package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.assignments.AssignmentAttachment
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.assignments.AttachmentFileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignmentAttachmentHelperTest {

    @Test
    fun encodeAndDecodeRoundTripPreservesOrderAndSanitizesTabs() {
        val input = listOf(
            AssignmentAttachment("content://doc/1", "Pathology\tNotes.pdf"),
            AssignmentAttachment("content://doc/2", "Chest X-Ray.jpg")
        )
        val encoded = AssignmentAttachmentHelper.encode(input)
        val decoded = AssignmentAttachmentHelper.decode(encoded)

        assertEquals(2, decoded.size)
        assertEquals("content://doc/1", decoded[0].uri)
        assertEquals("Pathology Notes.pdf", decoded[0].displayName)
        assertEquals("content://doc/2", decoded[1].uri)
        assertEquals("Chest X-Ray.jpg", decoded[1].displayName)
    }

    @Test
    fun decodeEmptyAndMalformedReturnsValidEntriesOnly() {
        assertTrue(AssignmentAttachmentHelper.decode("").isEmpty())
        assertTrue(AssignmentAttachmentHelper.decode("   \n  ").isEmpty())

        val decoded = AssignmentAttachmentHelper.decode(
            "badlinewithouttab\n\tmissinguri\ncontent://ok/1\tLabReport.pdf\ncontent://ok/2\t"
        )
        assertEquals(1, decoded.size)
        assertEquals(AssignmentAttachment("content://ok/1", "LabReport.pdf"), decoded.first())
    }

    @Test
    fun addEnforcesMaxFiveAndDeduplicatesByUri() {
        var raw = ""
        for (i in 1..6) {
            val next = AssignmentAttachmentHelper.add(
                raw,
                AssignmentAttachment("content://doc/$i", "File$i.pdf")
            )
            raw = AssignmentAttachmentHelper.encode(next)
        }
        val afterSix = AssignmentAttachmentHelper.decode(raw)
        assertEquals(AssignmentAttachmentHelper.MAX_ATTACHMENTS, afterSix.size)
        assertFalse(AssignmentAttachmentHelper.canAddMore(afterSix))
        assertTrue(afterSix.none { it.uri == "content://doc/6" })

        // Updating display name for existing URI still succeeds even at limit
        val updatedExisting = AssignmentAttachmentHelper.add(
            raw,
            AssignmentAttachment("content://doc/2", "Renamed.pdf")
        )
        assertEquals(5, updatedExisting.size)
        assertEquals("Renamed.pdf", updatedExisting.last().displayName)
    }

    @Test
    fun removeDropsMatchingUriAndReturnsEmptyStringWhenLastRemoved() {
        val raw = AssignmentAttachmentHelper.encode(
            listOf(
                AssignmentAttachment("content://a", "A.pdf"),
                AssignmentAttachment("content://b", "B.png")
            )
        )
        val afterFirst = AssignmentAttachmentHelper.remove(raw, "content://a")
        assertEquals(listOf(AssignmentAttachment("content://b", "B.png")), afterFirst)

        val encodedOne = AssignmentAttachmentHelper.encode(afterFirst)
        val afterSecond = AssignmentAttachmentHelper.remove(encodedOne, "content://b")
        assertEquals("", AssignmentAttachmentHelper.encode(afterSecond))
    }

    @Test
    fun categorizeFileIdentifiesMedicalStudyFileTypes() {
        assertEquals(AttachmentFileCategory.PDF, AssignmentAttachmentHelper.categorizeFile("slides.pdf"))
        assertEquals(AttachmentFileCategory.IMAGE, AssignmentAttachmentHelper.categorizeFile("ecg.jpeg"))
        assertEquals(AttachmentFileCategory.DOCUMENT, AssignmentAttachmentHelper.categorizeFile("notes.docx"))
        assertEquals(AttachmentFileCategory.SPREADSHEET, AssignmentAttachmentHelper.categorizeFile("wards.csv"))
        assertEquals(AttachmentFileCategory.PRESENTATION, AssignmentAttachmentHelper.categorizeFile("seminar.pptx"))
        assertEquals(AttachmentFileCategory.OTHER, AssignmentAttachmentHelper.categorizeFile("archive.bin"))
    }
}

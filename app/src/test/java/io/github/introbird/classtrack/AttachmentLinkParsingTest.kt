package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentLinkParsingTest {

    @Test
    fun announcementLabelParsingHandlesBlanksFewerMoreNoLinksAndTruncation() {
        val longLabel = "A".repeat(55)
        val csv = """
            id,date,title,body,posted_by,attachment_urls,attachmentLabels,pinned,expires,batch
            a_mid,2027-02-01,Middle Blank,Body,Office,https://drive.google.com/file/d/123/view|https://t.me/mychan/42|https://example.org/doc.pdf,First Label||Third Label,,,
            a_fewer,2027-02-02,Fewer Labels,Body,Office,https://t.me/mychan/1|https://example.org/two.pdf,Only First,,,
            a_more,2027-02-03,More Labels,Body,Office,https://example.org/one.pdf|https://example.org/two.pdf,One|Two|Extra Three|Extra Four,,,
            a_nolink,2027-02-04,Label With No Link,Body,Office,,Orphan Label,,,
            a_long,2027-02-05,Long Label,Body,Office,https://example.org/file.pdf,$longLabel,,,
        """.trimIndent()

        assertTrue(AnnouncementFeedParser.isValidAnnouncementCsv(csv))
        val parsed = AnnouncementFeedParser.parse(csv)
        assertTrue(parsed.errors.isEmpty())
        assertEquals(5, parsed.announcements.size)

        val mid = parsed.announcements.first { it.id == "a_mid" }
        assertEquals(listOf("First Label", "t.me/mychan/42", "Third Label"), mid.attachments.map { it.displayName })

        val fewer = parsed.announcements.first { it.id == "a_fewer" }
        assertEquals(listOf("Only First", "example.org/two.pdf"), fewer.attachments.map { it.displayName })

        val more = parsed.announcements.first { it.id == "a_more" }
        assertEquals(listOf("One", "Two"), more.attachments.map { it.displayName })

        val noLink = parsed.announcements.first { it.id == "a_nolink" }
        assertTrue(noLink.attachments.isEmpty())

        val longRow = parsed.announcements.first { it.id == "a_long" }
        assertEquals(40, longRow.attachments.single().displayName.length)
        assertEquals("A".repeat(40), longRow.attachments.single().displayName)
    }

    @Test
    fun assignmentLabelParsingHandlesBlanksFewerMoreNoLinksAndHeaderVariants() {
        val csv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,Attachment Labels,batch
            asg_1,Anatomy,2027-02-01,Task 1,Dr. A,2027-02-10,Dept,https://drive.google.com/file/d/abc/view|https://t.me/anat/99|https://example.org/notes.pdf,Atlas||Notes PDF,
            asg_2,Anatomy,2027-02-02,Task 2,Dr. A,2027-02-11,Dept,https://example.org/a.pdf|https://example.org/b.pdf,First Only,
            asg_3,Anatomy,2027-02-03,Task 3,Dr. A,2027-02-12,Dept,https://example.org/c.pdf,C Label|Ignored Extra 1|Ignored Extra 2,
            asg_4,Anatomy,2027-02-04,Task 4,Dr. A,2027-02-13,Dept,,Orphan Text Should Not Fail,
        """.trimIndent()

        assertTrue(AssignmentFeedParser.isValidAssignmentCsv(csv))
        val parsed = AssignmentFeedParser.parse(csv)
        assertTrue(parsed.errors.isEmpty())
        assertEquals(4, parsed.entries.size)

        val a1 = AssignmentAttachmentHelper.decode(parsed.entries[0].attachmentsEncoded)
        assertEquals(listOf("Atlas", "t.me/anat/99", "Notes PDF"), a1.map { it.displayName })
        assertEquals("https://drive.google.com/file/d/abc/view", a1[0].uri)

        val a2 = AssignmentAttachmentHelper.decode(parsed.entries[1].attachmentsEncoded)
        assertEquals(listOf("First Only", "example.org/b.pdf"), a2.map { it.displayName })

        val a3 = AssignmentAttachmentHelper.decode(parsed.entries[2].attachmentsEncoded)
        assertEquals(listOf("C Label"), a3.map { it.displayName })

        val a4 = AssignmentAttachmentHelper.decode(parsed.entries[3].attachmentsEncoded)
        assertTrue(a4.isEmpty())
    }

    @Test
    fun feedsWithoutLabelColumnsStillParseCleanly() {
        val annCsv = """
            id,date,title,body,posted_by,attachment_urls,pinned,expires,batch
            a1,2027-02-01,Notice,Body text,Office,https://t.me/classupdates/55,no,,
        """.trimIndent()
        val annParsed = AnnouncementFeedParser.parse(annCsv)
        assertTrue(annParsed.errors.isEmpty())
        assertEquals("t.me/classupdates/55", annParsed.announcements.single().attachments.single().displayName)

        val asgCsv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch
            x1,Physics,2027-02-01,Read Ch 1,Dr. B,2027-02-05,Dept,https://docs.google.com/spreadsheets/d/sheetId123/edit?usp=sharing,
        """.trimIndent()
        val asgParsed = AssignmentFeedParser.parse(asgCsv)
        assertTrue(asgParsed.errors.isEmpty())
        val attachments = AssignmentAttachmentHelper.decode(asgParsed.entries.single().attachmentsEncoded)
        assertEquals("docs.google.com · Sheet", attachments.single().displayName)
        assertEquals(
            "https://docs.google.com/spreadsheets/d/sheetId123/edit?usp=sharing",
            attachments.single().uri
        )
    }

    @Test
    fun automaticUrlDisplayNamesCoverDriveDocsTelegramPlainLongAndQueryUrls() {
        assertEquals(
            "drive.google.com",
            AnnouncementFeedParser.shortenUrlDisplayName(
                "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUvWxYz/view?usp=sharing"
            )
        )
        assertEquals(
            "drive.google.com · Folder",
            AnnouncementFeedParser.shortenUrlDisplayName(
                "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMn?usp=drive_link"
            )
        )
        assertEquals(
            "docs.google.com · Doc",
            AnnouncementFeedParser.shortenUrlDisplayName(
                "https://docs.google.com/document/d/1DocIdHere/edit?usp=sharing"
            )
        )
        assertEquals(
            "docs.google.com · Sheet",
            AnnouncementFeedParser.shortenUrlDisplayName(
                "https://docs.google.com/spreadsheets/d/1SheetIdHere/edit#gid=0"
            )
        )
        assertEquals(
            "t.me/channelname/123",
            AnnouncementFeedParser.shortenUrlDisplayName("https://t.me/channelname/123")
        )
        assertEquals(
            "t.me/+AbCdEfGhIjKlMnOp",
            AnnouncementFeedParser.shortenUrlDisplayName("https://t.me/+AbCdEfGhIjKlMnOp")
        )
        assertEquals(
            "example.org",
            AnnouncementFeedParser.shortenUrlDisplayName("https://www.example.org/?ref=banner")
        )
        assertEquals(
            "example.org/syllabus/week1.pdf",
            AnnouncementFeedParser.shortenUrlDisplayName("https://example.org/syllabus/week1.pdf?token=secret&dl=1")
        )

        val longUrl = "https://example.org/very-long-department-folder/sub-directory/semester-notes-final.pdf"
        val shortened = AnnouncementFeedParser.shortenUrlDisplayName(longUrl)
        assertTrue(shortened.length <= 40)
        assertTrue(shortened.endsWith("..."))
        assertTrue(shortened.startsWith("example.org/"))
    }

    @Test
    fun httpsOnlyRuleAndFiveLinkLimitArePreserved() {
        val rawUrls = listOf(
            "http://insecure.example.org/a.pdf",
            "https://example.org/1.pdf",
            "https://example.org/2.pdf",
            "https://example.org/3.pdf",
            "https://example.org/4.pdf",
            "https://example.org/5.pdf",
            "https://example.org/6.pdf"
        ).joinToString("|")
        val rawLabels = "Bad|One|Two|Three|Four|Five|Six"

        val links = AnnouncementFeedParser.parseAttachmentLinks(rawUrls, rawLabels)
        assertEquals(5, links.size)
        assertFalse(links.any { it.url.startsWith("http://") })
        assertEquals(listOf("One", "Two", "Three", "Four", "Five"), links.map { it.displayName })
    }

    @Test
    fun allFourThemesProvideReadableDistinctLinkAccentColor() {
        val themes = listOf(
            AppThemes.ClassicLight,
            AppThemes.ClassicDark,
            AppThemes.CitrusPop,
            AppThemes.OceanDusk
        )
        themes.forEach { theme ->
            assertNotEquals(
                "${theme.id.displayName} linkAccentColor must be distinct from textPrimary",
                theme.textPrimary,
                theme.linkAccentColor
            )
            val surfaceRatio = AppThemes.contrastRatio(theme.linkAccentColor, theme.surfaceBg)
            assertTrue(
                "${theme.id.displayName} linkAccentColor contrast on surfaceBg was $surfaceRatio (< 4.5)",
                surfaceRatio >= 4.5
            )
            val variantRatio = AppThemes.contrastRatio(theme.linkAccentColor, theme.surfaceVariantBg)
            assertTrue(
                "${theme.id.displayName} linkAccentColor contrast on surfaceVariantBg was $variantRatio (< 3.5)",
                variantRatio >= 3.5
            )
        }
    }
}

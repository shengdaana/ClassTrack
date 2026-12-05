package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.feed.CsvDetectedType
import io.github.introbird.classtrack.domain.feed.FeedCatalogResolver
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedDownloader
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.domain.feed.OfflineCsvBatchImporter
import io.github.introbird.classtrack.domain.timetable.EmptyTimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class GroupCOnboardingLogicTest {

    @Test
    fun feedConfig_treatsBlankAndPlaceholderAsUnconfigured() {
        assertNull(FeedConfig.resolveManifestUrl(""))
        assertNull(FeedConfig.resolveManifestUrl("   "))
        assertNull(FeedConfig.resolveManifestUrl("MANIFEST_URL"))
        assertFalse(FeedConfig.isManifestConfigured(""))
        assertFalse(FeedConfig.isManifestConfigured("MANIFEST_URL"))
        assertEquals("Not set up", FeedConfig.displayManifestUrl(""))

        val httpsUrl = "https://example.org/classtrack/manifest.csv"
        assertEquals(httpsUrl, FeedConfig.resolveManifestUrl(httpsUrl))
        assertTrue(FeedConfig.isManifestConfigured(httpsUrl))
    }

    @Test
    fun catalogResolver_returnsEmptyForNullAndNeverInjectsCollegeBatches() {
        assertTrue(FeedCatalogResolver.resolvePrograms(null).isEmpty())
        assertEquals(EmptyTimetableProgram, TimetableRegistry.findProgram("", emptyList()))

        val manifest = ManifestParser.parse(
            """
            type,col1,col2,col3,col4,col5
            program,cs_sem4,B.Sc. CS Semester 4,available,,
            pattern,cs_sem4,1,https://example.org/pattern.csv,Core
            """.trimIndent()
        )
        val programs = FeedCatalogResolver.resolvePrograms(manifest)
        assertEquals(1, programs.size)
        assertEquals("cs_sem4", programs.first().id)
        assertFalse(programs.first().hasBatches)
        assertTrue(programs.first().batches.isEmpty())
    }

    @Test
    fun catalogResolver_synthesizesSingleGlobalProgramWhenProgramsOmitted() {
        val manifest = ManifestParser.parse(
            """
            type,col1,col2,col3,col4,col5
            batch,*,A1,A,1,25
            batch,*,A2,A,26,50
            timetable,*,1,https://example.org/slots.csv,Main
            """.trimIndent()
        )
        val programs = FeedCatalogResolver.resolvePrograms(manifest)
        assertEquals(1, programs.size)
        val globalProg = programs.first()
        assertEquals("*", globalProg.id)
        assertTrue(globalProg.hasBatches)
        assertEquals("A1", globalProg.resolveBatchForRoll(12)?.code)
        assertEquals("A2", globalProg.resolveBatchForRoll(40)?.code)
        assertNull(globalProg.resolveBatchForRoll(99))
    }

    @Test
    fun linkTester_normalizesGoogleSheetViewUrlsAndDetectsAllTenFormats() {
        val rawViewUrl = "https://docs.google.com/spreadsheets/d/abc123XYZ/edit#gid=4567"
        assertTrue(FeedLinkTester.isGoogleSheetsHtmlViewUrl(rawViewUrl))
        assertEquals(
            "https://docs.google.com/spreadsheets/d/abc123XYZ/export?format=csv&gid=4567",
            FeedLinkTester.normalizeSheetUrlIfPossible(rawViewUrl)
        )

        val manifestCsv = """
            type,col1,col2,col3,col4,col5
            program,p1,Engineering Year 1,available,,
            timetable,p1,1,https://example.org/t.csv,
        """.trimIndent()
        assertEquals(CsvDetectedType.MANIFEST, FeedLinkTester.detectType(manifestCsv))

        val batchCsv = """
            program_id,code,letter,roll_from,roll_to
            custom-csv,A1,A,1,20
        """.trimIndent()
        assertEquals(CsvDetectedType.BATCH, FeedLinkTester.detectType(batchCsv))

        val patternCsv = """
            id,weekday,startTime,endTime,subject,startDate,endDate
            p1,MON|WED,09:00,10:00,Physics,2026-09-01,2026-10-01
        """.trimIndent()
        assertEquals(CsvDetectedType.PATTERN, FeedLinkTester.detectType(patternCsv))

        val rotationCsv = """
            id,startDate,endDate,batch,department,startTime,endTime
            r1,2026-09-01,2026-09-14,A1,Chemistry Lab,14:00,16:00
        """.trimIndent()
        assertEquals(CsvDetectedType.ROTATION, FeedLinkTester.detectType(rotationCsv))

        val changesCsv = """
            id,date,startTime,endTime,action,subject
            c1,2026-09-05,09:00,10:00,cancel,
        """.trimIndent()
        assertEquals(CsvDetectedType.CHANGES, FeedLinkTester.detectType(changesCsv))

        val faCsv = """
            id,date,startTime,endTime,subject,title,replaces
            fa1,2026-09-10,09:00,10:30,Physics,Quiz 1,yes
        """.trimIndent()
        assertEquals(CsvDetectedType.FA, FeedLinkTester.detectType(faCsv))

        val noClassCsv = """
            id,startDate,endDate,title,type
            h1,2026-10-02,2026-10-02,Public Holiday,university
        """.trimIndent()
        assertEquals(CsvDetectedType.NOCLASS, FeedLinkTester.detectType(noClassCsv))

        val announcementCsv = """
            id,date,title,body,pinned
            a1,2026-09-01,Orientation,Meet in Hall 2,yes
        """.trimIndent()
        assertEquals(CsvDetectedType.ANNOUNCEMENT, FeedLinkTester.detectType(announcementCsv))

        val assignmentCsv = """
            id,subject,classDate,text,deadline
            as1,Physics,2026-09-02,Lab report 1,2026-09-09
        """.trimIndent()
        assertEquals(CsvDetectedType.ASSIGNMENT, FeedLinkTester.detectType(assignmentCsv))

        val timetableCsv = """
            date,startTime,endTime,subject,topic
            2026-09-02,10:00,11:00,Calculus,Limits
        """.trimIndent()
        assertEquals(CsvDetectedType.TIMETABLE, FeedLinkTester.detectType(timetableCsv))
    }

    @Test
    fun linkTester_reportsRemoteSuccessAndRejectsHtmlLoginPages() {
        val patternCsv = """
            id,weekday,startTime,endTime,subject,startDate,endDate
            p1,MON,09:00,10:00,Algorithms,2026-09-07,2026-09-21
        """.trimIndent()
        val okDownloader = FeedDownloader(
            connectionFactory = { url -> FakeHttpConnection(url, 200, "text/csv", patternCsv) }
        )
        val okReport = FeedLinkTester.testRemoteUrl("https://example.org/pattern.csv", okDownloader)
        assertTrue(okReport.isSuccess)
        assertEquals("example.org", okReport.hostOnly)
        assertEquals(200, okReport.httpStatus)
        assertEquals(CsvDetectedType.PATTERN, okReport.detectedType)
        assertEquals(1, okReport.dataRowCount)
        assertEquals(3, okReport.expandedCount)

        val htmlLogin = "<!DOCTYPE html><html><head><title>Sign in</title></head><body>Login</body></html>"
        val htmlDownloader = FeedDownloader(
            connectionFactory = { url -> FakeHttpConnection(url, 200, "text/html", htmlLogin) }
        )
        val failReport = FeedLinkTester.testRemoteUrl(
            "https://docs.google.com/spreadsheets/d/xyz/edit?gid=0",
            htmlDownloader
        )
        assertFalse(failReport.isSuccess)
        assertTrue(failReport.errorMessage?.contains("web page", ignoreCase = true) == true)
        assertTrue(failReport.errorMessage?.contains("Anyone with the link", ignoreCase = true) == true)
    }

    @Test
    fun offlineBatchImporter_stagesParsesAndAllowsTypeOverride() {
        val batchCsv = """
            program_id,code,letter,roll_from,roll_to
            *,B1,B,1,30
            *,B2,B,31,60
        """.trimIndent()
        val parsedBatches = OfflineCsvBatchImporter.parseBatchCsv(batchCsv)
        assertEquals(2, parsedBatches.batches.size)
        assertTrue(parsedBatches.errors.isEmpty())

        val staged = OfflineCsvBatchImporter.stageFile(
            id = "f1",
            fileName = "custom_schedule.csv",
            csvContent = "date,startTime,endTime,subject,replaces\n2026-09-04,09:00,10:00,Chemistry,yes"
        )
        assertEquals(CsvDetectedType.FA, staged.selectedType)
        assertTrue(staged.isValid)

        val overridden = OfflineCsvBatchImporter.overrideFileType(staged, CsvDetectedType.TIMETABLE)
        assertEquals(CsvDetectedType.TIMETABLE, overridden.selectedType)
        assertEquals(1, overridden.inspection.expandedCount)
    }

    private class FakeHttpConnection(
        url: URL,
        private val code: Int,
        private val type: String,
        private val body: String
    ) : HttpURLConnection(url) {
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun connect() {}
        override fun getResponseCode(): Int = code
        override fun getContentType(): String = type
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
        override fun getErrorStream(): InputStream? = null
    }
}

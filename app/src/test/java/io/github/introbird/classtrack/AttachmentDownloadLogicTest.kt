package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadResult
import io.github.introbird.classtrack.domain.attachments.AttachmentFileDownloader
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassification
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassifier
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AttachmentDownloadLogicTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("classtrack_dl_test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    // --- Link Classification ---

    @Test
    fun classify_googleDriveFileVariants_returnDownloadUrl() {
        val cases = listOf(
            "https://drive.google.com/file/d/1AbCdEf_12345/view?usp=sharing" to "1AbCdEf_12345",
            "https://drive.google.com/file/d/xyz-987/preview" to "xyz-987",
            "https://drive.google.com/open?id=fileId_42" to "fileId_42",
            "https://drive.google.com/uc?id=ucId_99&export=view" to "ucId_99",
            "https://drive.google.com/uc?export=download&id=already_good" to "already_good"
        )
        cases.forEach { (input, expectedId) ->
            val result = AttachmentLinkClassifier.classify(input)
            assertTrue("Expected Downloadable for $input", result is AttachmentLinkClassification.Downloadable)
            val downloadable = result as AttachmentLinkClassification.Downloadable
            assertEquals(input, downloadable.originalUrl)
            assertEquals(
                "https://drive.google.com/uc?export=download&id=$expectedId",
                downloadable.downloadUrl
            )
            assertNull(downloadable.fileTypeHint)
        }
    }

    @Test
    fun classify_googleDocsSheetsSlides_exportAsPdf() {
        val doc = AttachmentLinkClassifier.classify(
            "https://docs.google.com/document/d/DOC_123/edit?usp=sharing"
        ) as AttachmentLinkClassification.Downloadable
        assertEquals("https://docs.google.com/document/d/DOC_123/export?format=pdf", doc.downloadUrl)
        assertEquals("pdf", doc.fileTypeHint)

        val sheet = AttachmentLinkClassifier.classify(
            "https://docs.google.com/spreadsheets/d/SHEET-456/edit#gid=0"
        ) as AttachmentLinkClassification.Downloadable
        assertEquals("https://docs.google.com/spreadsheets/d/SHEET-456/export?format=pdf", sheet.downloadUrl)
        assertEquals("pdf", sheet.fileTypeHint)

        val slides = AttachmentLinkClassifier.classify(
            "https://docs.google.com/presentation/d/SLIDE_789/present?slide=id.p"
        ) as AttachmentLinkClassification.Downloadable
        assertEquals("https://docs.google.com/presentation/d/SLIDE_789/export/pdf", slides.downloadUrl)
        assertEquals("pdf", slides.fileTypeHint)
    }

    @Test
    fun classify_directHttpsExtensions_areDownloadable() {
        val extensions = listOf("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "jpg", "jpeg", "png", "webp", "txt")
        extensions.forEach { ext ->
            val url = "https://example.org/files/Week1.$ext?v=2"
            val result = AttachmentLinkClassifier.classify(url)
            assertTrue("Expected Downloadable for .$ext", result is AttachmentLinkClassification.Downloadable)
            val dl = result as AttachmentLinkClassification.Downloadable
            assertEquals(url, dl.originalUrl)
            assertEquals(url, dl.downloadUrl)
            assertEquals(ext, dl.fileTypeHint)
        }

        val upperCase = AttachmentLinkClassifier.classify("https://example.org/NOTES.PDF")
        assertTrue(upperCase is AttachmentLinkClassification.Downloadable)
        assertEquals("pdf", (upperCase as AttachmentLinkClassification.Downloadable).fileTypeHint)
    }

    @Test
    fun classify_nonDownloadableLinks_returnOpenOnly() {
        val openOnlyLinks = listOf(
            "https://t.me/classtrack_group/123",
            "https://drive.google.com/drive/folders/1FolderIdABC",
            "https://example.org/syllabus",
            "https://docs.google.com/forms/d/e/1FAIpQLSc/viewform",
            "https://example.org/archive.zip",
            "http://example.org/file.pdf",
            "https://drive.google.com/open?foo=bar",
            "",
            "not a url"
        )
        openOnlyLinks.forEach { url ->
            val result = AttachmentLinkClassifier.classify(url)
            assertTrue("Expected OpenOnly for '$url'", result is AttachmentLinkClassification.OpenOnly)
        }
    }

    // --- Deterministic Filename & Sanitization ---

    @Test
    fun extractContentDispositionFilename_supportsPlainAndUtf8() {
        assertEquals(
            "Lecture Notes.pdf",
            AttachmentLinkClassifier.extractContentDispositionFilename(
                """attachment; filename="Lecture Notes.pdf""""
            )
        )
        assertEquals(
            "syllabus.pdf",
            AttachmentLinkClassifier.extractContentDispositionFilename(
                "inline; filename=syllabus.pdf"
            )
        )
        assertEquals(
            "Unit 1 Notes.pdf",
            AttachmentLinkClassifier.extractContentDispositionFilename(
                "attachment; filename*=UTF-8''Unit%201%20Notes.pdf"
            )
        )
        assertNull(AttachmentLinkClassifier.extractContentDispositionFilename("inline"))
    }

    @Test
    fun buildDeterministicFileName_sanitizesPathTraversalControlCharsAndCapsLength() {
        val url = "https://docs.google.com/document/d/abc123/export?format=pdf"
        val evilName = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = url,
            contentDisposition = """attachment; filename="../../etc/pass\u0000wd:test*.pdf""""
        )
        assertFalse(evilName.contains("/"))
        assertFalse(evilName.contains("\\"))
        assertFalse(evilName.contains(".."))
        assertFalse(evilName.contains("\u0000"))
        assertFalse(evilName.contains(":"))
        assertFalse(evilName.contains("*"))
        assertTrue(evilName.endsWith(".pdf"))
        assertTrue(AttachmentLinkClassifier.isHashMatchFileName(evilName, url))

        val longTitle = "A".repeat(150) + ".pdf"
        val capped = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = url,
            linkText = longTitle
        )
        assertTrue("Length was ${capped.length}", capped.length <= AttachmentLinkClassifier.MAX_FILENAME_LENGTH)
        assertTrue(capped.endsWith(".pdf"))
        assertTrue(AttachmentLinkClassifier.isHashMatchFileName(capped, url))
    }

    @Test
    fun buildDeterministicFileName_prefersHeaderThenLinkTextThenPathAndAddsHintExt() {
        val url = "https://example.org/course/week1_handout.pdf"
        val fromHeader = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = url,
            contentDisposition = """attachment; filename="Official_Handout.pdf"""",
            linkText = "Link text"
        )
        assertTrue(fromHeader.startsWith("Official_Handout_"))
        assertTrue(fromHeader.endsWith(".pdf"))

        val fromLinkText = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = "https://docs.google.com/document/d/123/export?format=pdf",
            linkText = "Biology Notes",
            extensionHint = "pdf"
        )
        assertTrue(fromLinkText.startsWith("Biology_Notes_"))
        assertTrue(fromLinkText.endsWith(".pdf"))

        val fromMime = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = "https://drive.google.com/uc?export=download&id=555",
            linkText = "Diagram",
            contentType = "image/png; charset=binary"
        )
        assertTrue(fromMime.startsWith("Diagram_"))
        assertTrue(fromMime.endsWith(".png"))

        val fromPath = AttachmentLinkClassifier.buildDeterministicFileName(
            downloadUrl = url
        )
        assertTrue(fromPath.startsWith("week1_handout_"))
        assertTrue(fromPath.endsWith(".pdf"))
    }

    @Test
    fun buildDeterministicFileName_differentUrlsProduceDifferentHashesAndIgnorePartFiles() {
        val urlA = "https://example.org/notes.pdf?v=1"
        val urlB = "https://example.org/notes.pdf?v=2"
        val nameA = AttachmentLinkClassifier.buildDeterministicFileName(urlA, linkText = "Notes")
        val nameB = AttachmentLinkClassifier.buildDeterministicFileName(urlB, linkText = "Notes")

        assertNotEquals(nameA, nameB)
        assertTrue(AttachmentLinkClassifier.isHashMatchFileName(nameA, urlA))
        assertFalse(AttachmentLinkClassifier.isHashMatchFileName(nameA, urlB))
        assertFalse(
            AttachmentLinkClassifier.isHashMatchFileName(
                "dl_${AttachmentLinkClassifier.shortUrlHash(urlA)}.part",
                urlA
            )
        )
    }

    // --- Safety Checks ---

    @Test
    fun isHtmlContentType_rejectsHtmlAndAllowsFiles() {
        assertTrue(AttachmentLinkClassifier.isHtmlContentType("text/html"))
        assertTrue(AttachmentLinkClassifier.isHtmlContentType("text/html; charset=UTF-8"))
        assertTrue(AttachmentLinkClassifier.isHtmlContentType("APPLICATION/XHTML+XML"))
        assertFalse(AttachmentLinkClassifier.isHtmlContentType("application/pdf"))
        assertFalse(AttachmentLinkClassifier.isHtmlContentType("image/jpeg"))
        assertFalse(AttachmentLinkClassifier.isHtmlContentType("application/octet-stream"))
        assertFalse(AttachmentLinkClassifier.isHtmlContentType(null))
    }

    @Test
    fun isWithinSizeLimit_enforcesFiftyMegabyteBoundary() {
        val limit = AttachmentLinkClassifier.MAX_DOWNLOAD_BYTES
        assertTrue(AttachmentLinkClassifier.isWithinSizeLimit(limit - 1L))
        assertTrue(AttachmentLinkClassifier.isWithinSizeLimit(limit))
        assertFalse(AttachmentLinkClassifier.isWithinSizeLimit(limit + 1L))
    }

    @Test
    fun isAllowedRedirectTarget_allowsTrustedGoogleAndSameOriginHttpsOnly() {
        assertTrue(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://drive.google.com/uc?id=1",
                "docs.google.com"
            )
        )
        assertTrue(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://docs.google.com/document/d/1/export?format=pdf",
                "drive.google.com"
            )
        )
        assertTrue(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://doc-0k-12-docs.googleusercontent.com/docs/securesc/abc",
                "drive.google.com"
            )
        )
        assertTrue(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://cdn.school.edu/files/new-path.pdf",
                "cdn.school.edu"
            )
        )
        // Rejections
        assertFalse(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "http://drive.google.com/uc?id=1",
                "drive.google.com"
            )
        )
        assertFalse(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://evilgoogleusercontent.com/file.pdf",
                "drive.google.com"
            )
        )
        assertFalse(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://googleusercontent.com/file.pdf",
                "drive.google.com"
            )
        )
        assertFalse(
            AttachmentLinkClassifier.isAllowedRedirectTarget(
                "https://evil.example.net/steal.pdf",
                "school.edu"
            )
        )
    }

    @Test
    fun formatByteSize_formatsBytesKilobytesAndMegabytes() {
        assertEquals("0 B", AttachmentLinkClassifier.formatByteSize(0L))
        assertEquals("512 B", AttachmentLinkClassifier.formatByteSize(512L))
        assertEquals("1.5 KB", AttachmentLinkClassifier.formatByteSize(1536L))
        assertEquals("2.0 MB", AttachmentLinkClassifier.formatByteSize(2L * 1024L * 1024L))
    }

    @Test
    fun mimeTypeForFileName_mapsSupportedExtensions() {
        assertEquals("application/pdf", AttachmentLinkClassifier.mimeTypeForFileName("a.pdf"))
        assertEquals("image/jpeg", AttachmentLinkClassifier.mimeTypeForFileName("photo.JPEG"))
        assertEquals("text/plain", AttachmentLinkClassifier.mimeTypeForFileName("readme.txt"))
        assertEquals("*/*", AttachmentLinkClassifier.mimeTypeForFileName("unknown.bin"))
    }

    // --- Downloader Mechanics (Fake HttpURLConnection) ---

    @Test
    fun downloader_happyPathWithAllowedRedirect_savesFileAndReportsProgress() {
        val initial = "https://drive.google.com/uc?export=download&id=abc123"
        val redirect = "https://doc-0a-01.googleusercontent.com/dl/abc123"
        val payload = "%PDF-1.4 fake pdf bytes".toByteArray()
        val progressEvents = mutableListOf<Pair<Long, Long?>>()

        val downloader = AttachmentFileDownloader(connectionFactory = { url ->
            when (url.toString()) {
                initial -> FakeHttpURLConnection(
                    url = url,
                    statusCode = 302,
                    headers = mapOf("Location" to redirect)
                )
                redirect -> FakeHttpURLConnection(
                    url = url,
                    statusCode = 200,
                    headers = mapOf(
                        "Content-Type" to "application/pdf",
                        "Content-Length" to payload.size.toString(),
                        "Content-Disposition" to """attachment; filename="Math Notes.pdf""""
                    ),
                    body = payload
                )
                else -> error("Unexpected URL: $url")
            }
        })

        val result = downloader.download(
            downloadUrl = initial,
            targetDir = tempDir,
            onProgress = { read, total -> progressEvents.add(read to total) }
        )

        assertTrue(result is AttachmentDownloadResult.Success)
        val success = result as AttachmentDownloadResult.Success
        assertTrue(success.file.exists())
        assertTrue(success.file.name.startsWith("Math_Notes_"))
        assertTrue(success.file.name.endsWith(".pdf"))
        assertEquals(payload.toList(), success.file.readBytes().toList())
        assertEquals(payload.size.toLong(), success.sizeBytes)
        assertTrue(progressEvents.any { it.first == payload.size.toLong() && it.second == payload.size.toLong() })
        assertTrue(tempDir.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun downloader_htmlResponse_failsWithPlainSharingMessageAndLeavesNoPartFile() {
        val url = "https://drive.google.com/uc?export=download&id=private1"
        val downloader = AttachmentFileDownloader(connectionFactory = { u ->
            FakeHttpURLConnection(
                url = u,
                statusCode = 200,
                headers = mapOf("Content-Type" to "text/html; charset=UTF-8"),
                body = "<html><body>Sign in</body></html>".toByteArray()
            )
        })

        val result = downloader.download(downloadUrl = url, targetDir = tempDir)
        assertTrue(result is AttachmentDownloadResult.Failure)
        assertEquals(AttachmentLinkClassifier.ERROR_HTML_RESPONSE, (result as AttachmentDownloadResult.Failure).message)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun downloader_forbiddenStatus_returnsSharingMessage() {
        val url = "https://docs.google.com/document/d/privateDoc/export?format=pdf"
        val downloader = AttachmentFileDownloader(connectionFactory = { u ->
            FakeHttpURLConnection(url = u, statusCode = 403)
        })

        val result = downloader.download(downloadUrl = url, targetDir = tempDir)
        assertTrue(result is AttachmentDownloadResult.Failure)
        assertEquals(AttachmentLinkClassifier.ERROR_HTML_RESPONSE, (result as AttachmentDownloadResult.Failure).message)
    }

    @Test
    fun downloader_exceedingMaxBytes_abortsAndDeletesPartialFile() {
        val url = "https://example.org/huge.pdf"
        val smallLimit = 100L
        val downloader = AttachmentFileDownloader(
            maxBytes = smallLimit,
            connectionFactory = { u ->
                FakeHttpURLConnection(
                    url = u,
                    statusCode = 200,
                    headers = mapOf("Content-Type" to "application/pdf"),
                    body = ByteArray(256) { 0x41 }
                )
            }
        )

        val result = downloader.download(downloadUrl = url, targetDir = tempDir)
        assertTrue(result is AttachmentDownloadResult.Failure)
        assertEquals(AttachmentLinkClassifier.ERROR_TOO_LARGE, (result as AttachmentDownloadResult.Failure).message)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun downloader_unsafeRedirect_isRejected() {
        val url = "https://drive.google.com/uc?export=download&id=abc"
        val downloader = AttachmentFileDownloader(connectionFactory = { u ->
            FakeHttpURLConnection(
                url = u,
                statusCode = 302,
                headers = mapOf("Location" to "https://untrusted.example.net/payload.pdf")
            )
        })

        val result = downloader.download(downloadUrl = url, targetDir = tempDir)
        assertTrue(result is AttachmentDownloadResult.Failure)
        assertEquals(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT, (result as AttachmentDownloadResult.Failure).message)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun downloader_cancelledDuringTransfer_deletesPartialFile() {
        val url = "https://example.org/notes.pdf"
        var checks = 0
        val downloader = AttachmentFileDownloader(connectionFactory = { u ->
            FakeHttpURLConnection(
                url = u,
                statusCode = 200,
                headers = mapOf("Content-Type" to "application/pdf"),
                body = ByteArray(1024) { 0x42 }
            )
        })

        val result = downloader.download(
            downloadUrl = url,
            targetDir = tempDir,
            isCancelled = { ++checks >= 2 }
        )

        assertTrue(result is AttachmentDownloadResult.Failure)
        assertTrue((result as AttachmentDownloadResult.Failure).isCancelled)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val statusCode: Int,
        private val headers: Map<String, String> = emptyMap(),
        private val body: ByteArray = ByteArray(0)
    ) : HttpURLConnection(url) {

        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = statusCode

        override fun getHeaderField(name: String?): String? {
            if (name == null) return null
            return headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        }

        override fun getContentType(): String? = getHeaderField("Content-Type")

        override fun getContentLengthLong(): Long {
            return getHeaderField("Content-Length")?.toLongOrNull() ?: -1L
        }

        override fun getInputStream(): InputStream = ByteArrayInputStream(body)
    }
}

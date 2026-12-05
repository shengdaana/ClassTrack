package io.github.introbird.classtrack

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.feed.FeedCache
import io.github.introbird.classtrack.domain.feed.FeedCheckOutcome
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedDownloadResult
import io.github.introbird.classtrack.domain.feed.FeedDownloader
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedPreferences
import io.github.introbird.classtrack.domain.feed.FeedSyncOrchestrator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeedSyncSafetyRobolectricTest {

    private lateinit var context: Context
    private lateinit var cache: FeedCache
    private lateinit var feedPrefs: FeedPreferences
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cache = FeedCache(context)
        feedPrefs = FeedPreferences(context)
        db = AppDatabase.getInstance(context)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        cache.clearAll()
        context.getSharedPreferences(FeedConfig.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        cache.clearAll()
    }

    @Test
    fun downloaderRejectsOversizedAndInvalidFeeds() {
        val manifestUrl = "https://example.org/manifest.csv"
        val bigUrl = "https://example.org/oversized.csv"
        val badCsvUrl = "https://example.org/malformed.csv"

        val downloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    bigUrl -> FakeHttpsConnection(
                        url = url,
                        httpStatus = 200,
                        bodyBytes = ByteArray(FeedConfig.MAX_DOWNLOAD_BYTES + 1024) { 'a'.code.toByte() }
                    )
                    badCsvUrl -> FakeHttpsConnection(
                        url = url,
                        httpStatus = 200,
                        bodyBytes = "not,valid,csv\n1,2,3".toByteArray()
                    )
                    else -> FakeHttpsConnection(
                        url = url,
                        httpStatus = 200,
                        bodyBytes = "type,col1,col2,col3\nannouncement,*,2,$bigUrl\n".toByteArray()
                    )
                }
            }
        )

        val oversized = downloader.downloadAndValidate(bigUrl) { true }
        assertTrue(oversized is FeedDownloadResult.Failure)
        assertTrue((oversized as FeedDownloadResult.Failure).reason.contains("2 MB"))

        val invalid = downloader.downloadAndValidate(badCsvUrl) { content ->
            content.startsWith("id,date,title,body")
        }
        assertTrue(invalid is FeedDownloadResult.Failure)

        val nonHttps = downloader.downloadAndValidate("http://example.org/ann.csv") { true }
        assertTrue(nonHttps is FeedDownloadResult.Failure)

        assertTrue(downloader.downloadAndValidate(manifestUrl) { it.contains("announcement") } is FeedDownloadResult.Success)
    }

    @Test
    fun failedAnnouncementAndAssignmentSyncLeavesExistingCacheAndRoomUntouched() = runBlocking {
        val manifestUrl = "https://example.org/manifest.csv"
        val annUrl = "https://example.org/ann.csv"
        val assignUrl = "https://example.org/assign.csv"

        val existingAnnouncementCsv = """
            id,date,title,body,posted_by,attachment_urls,pinned,expires,batch
            old_1,2026-11-18,Existing Notice,Keep this cached notice,Academic Office,,yes,,
        """.trimIndent()
        val existingAssignment = AssignmentItem(
            id = "feed|kept_1",
            subjectKey = "chemistry",
            subject = "Chemistry",
            date = "2026-11-18",
            text = "Keep this existing feed assignment",
            isDone = false,
            createdAt = 100L,
            updatedAt = 100L
        )
        db.assignmentDao().insertAssignment(existingAssignment)
        cache.saveFeed(FeedKind.ANNOUNCEMENT, cache.scopeKey("*"), existingAnnouncementCsv)
        feedPrefs.recordKnownAnnouncementIds(listOf("old_1"))
        feedPrefs.setInstalledVersion(FeedKind.ANNOUNCEMENT, cache.scopeKey("*"), 1)
        feedPrefs.setInstalledVersion(FeedKind.ASSIGNMENT, cache.scopeKey("CLASS_A_2025"), 1)
        feedPrefs.setManifestUrl(manifestUrl)

        val nextManifest = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            announcement,*,2,$annUrl,
            assignment,CLASS_A_2025,2,$assignUrl,
        """.trimIndent()

        // Both updated feeds are broken (announcement > 2 MB, assignment missing required columns)
        val downloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, nextManifest.toByteArray())
                    annUrl -> FakeHttpsConnection(url, 200, ByteArray(FeedConfig.MAX_DOWNLOAD_BYTES + 512) { 'x'.code.toByte() })
                    assignUrl -> FakeHttpsConnection(url, 200, "wrong,header\nfoo,bar".toByteArray())
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )

        val orchestrator = FeedSyncOrchestrator(
            context = context,
            downloader = downloader,
            cache = cache,
            feedPrefs = feedPrefs
        )

        val outcome = orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true
        )

        assertTrue(outcome is FeedCheckOutcome.Error)
        // Cached announcement CSV and installed versions must remain at version 1
        assertEquals(existingAnnouncementCsv, cache.readFeed(FeedKind.ANNOUNCEMENT, cache.scopeKey("*")))
        assertEquals(1, feedPrefs.getInstalledVersion(FeedKind.ANNOUNCEMENT, cache.scopeKey("*")))
        assertEquals(1, feedPrefs.getInstalledVersion(FeedKind.ASSIGNMENT, cache.scopeKey("CLASS_A_2025")))
        // Existing Room assignment must remain intact
        val storedAssignments = db.assignmentDao().getAllAssignments().first()
        assertTrue(storedAssignments.any { it.id == "feed|kept_1" && it.text == "Keep this existing feed assignment" })
    }

    @Test
    fun validAdditiveSyncAppliesAnnouncementsAndAssignmentsSilently() = runBlocking {
        val manifestUrl = "https://example.org/manifest.csv"
        val annUrl = "https://example.org/ann-y2.csv"
        val assignUrl = "https://example.org/assign-y2.csv"

        feedPrefs.setManifestUrl(manifestUrl)

        val manifest = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            announcement,CLASS_A_2025,1,$annUrl,
            assignment,CLASS_A_2025,1,$assignUrl,
        """.trimIndent()

        val annCsv = """
            id,date,title,body,posted_by,attachment_urls,pinned,expires,batch
            y2_ann_1,2026-11-19,Exam Hall Change,Report to Hall B,Exam Office,https://example.org/map.pdf,yes,,
        """.trimIndent()

        val assignCsv = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch
            y2_task_1,Physics,2026-11-19,Prepare optics flowchart,Dr. Patel,2026-11-26,Physics Dept,https://example.org/flowchart.pdf,A1
        """.trimIndent()

        val downloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, manifest.toByteArray())
                    annUrl -> FakeHttpsConnection(url, 200, annCsv.toByteArray())
                    assignUrl -> FakeHttpsConnection(url, 200, assignCsv.toByteArray())
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )

        val orchestrator = FeedSyncOrchestrator(
            context = context,
            downloader = downloader,
            cache = cache,
            feedPrefs = feedPrefs
        )

        val outcome = orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true
        )

        assertTrue(outcome is FeedCheckOutcome.AppliedSilently)
        val applied = outcome as FeedCheckOutcome.AppliedSilently
        assertEquals(1, applied.newUnreadAnnouncements)
        assertEquals(1, applied.assignmentChanges)

        val activeAnnouncements = orchestrator.loadActiveCachedAnnouncements("CLASS_A_2025", "A1")
        assertEquals(listOf("y2_ann_1"), activeAnnouncements.map { it.id })

        val postedByMap = orchestrator.loadCachedAssignmentPostedByMap("CLASS_A_2025")
        assertEquals("Physics Dept", postedByMap["feed|y2_task_1"])

        val stored = db.assignmentDao().getAllAssignments().first()
        assertTrue(stored.any { it.id == "feed|y2_task_1" })
    }

    @Test
    fun headerOnlyFeedDeletesLastAndDoneFeedAssignmentsCancelsAlarmsAndKeepsStudentItems() = runBlocking {
        val manifestUrl = "https://example.org/manifest.csv"
        val assignUrl = "https://example.org/assign.csv"

        val pendingFeed = AssignmentItem(
            id = "feed|removed_pending",
            subjectKey = "physics",
            subject = "Physics",
            date = "2026-11-18",
            text = "Feed task 1",
            isDone = false,
            deadline = java.time.LocalDate.now().plusDays(3).toString(),
            createdAt = 100L,
            updatedAt = 100L
        )
        val doneFeed = AssignmentItem(
            id = "feed|removed_done",
            subjectKey = "chemistry",
            subject = "Chemistry",
            date = "2026-11-18",
            text = "Completed feed task",
            isDone = true,
            deadline = java.time.LocalDate.now().plusDays(4).toString(),
            createdAt = 100L,
            updatedAt = 250L
        )
        val studentItem = AssignmentItem(
            id = "student-personal-1",
            subjectKey = "physics",
            subject = "Physics",
            date = "2026-11-18",
            text = "Keep my personal task",
            isDone = false,
            createdAt = 150L,
            updatedAt = 150L
        )
        db.assignmentDao().insertAssignment(pendingFeed)
        db.assignmentDao().insertAssignment(doneFeed)
        db.assignmentDao().insertAssignment(studentItem)

        io.github.introbird.classtrack.notifications.ReminderScheduler.rescheduleFromData(
            context = context,
            events = emptyList(),
            assignments = listOf(pendingFeed, studentItem),
            prefs = io.github.introbird.classtrack.domain.notifications.NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = true,
                leadMinutes = 10
            )
        )
        val scheduledBefore = context.getSharedPreferences("classtrack_alarm_prefs", Context.MODE_PRIVATE)
            .getStringSet("scheduled_assignment_trigger_map", emptySet())
            .orEmpty()
        assertTrue(scheduledBefore.any { it.endsWith("|feed|removed_pending") })

        feedPrefs.setManifestUrl(manifestUrl)
        feedPrefs.setInstalledVersion(FeedKind.ASSIGNMENT, cache.scopeKey("CLASS_A_2025"), 1)

        val nextManifest = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            assignment,CLASS_A_2025,2,$assignUrl,
        """.trimIndent()
        val headerOnlyAssignCsv = "id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch\n"

        val downloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, nextManifest.toByteArray())
                    assignUrl -> FakeHttpsConnection(url, 200, headerOnlyAssignCsv.toByteArray())
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )

        val orchestrator = FeedSyncOrchestrator(
            context = context,
            downloader = downloader,
            cache = cache,
            feedPrefs = feedPrefs
        )

        val outcome = orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true
        )

        assertTrue(outcome is FeedCheckOutcome.AppliedSilently)
        val remaining = db.assignmentDao().getAllAssignments().first()
        assertEquals(listOf("student-personal-1"), remaining.map { it.id })

        val scheduledAfter = context.getSharedPreferences("classtrack_alarm_prefs", Context.MODE_PRIVATE)
            .getStringSet("scheduled_assignment_trigger_map", emptySet())
            .orEmpty()
        assertTrue(scheduledAfter.none { it.endsWith("|feed|removed_pending") })
    }

    @Test
    fun failedHtmlOrEmptyAssignmentDownloadKeepsExistingFeedAssignments() = runBlocking {
        val manifestUrl = "https://example.org/manifest.csv"
        val assignUrl = "https://example.org/assign.csv"

        val keptFeed = AssignmentItem(
            id = "feed|stay_1",
            subjectKey = "physics",
            subject = "Physics",
            date = "2026-11-18",
            text = "Should not be deleted on failed download",
            isDone = false,
            createdAt = 100L,
            updatedAt = 100L
        )
        db.assignmentDao().insertAssignment(keptFeed)
        feedPrefs.setManifestUrl(manifestUrl)
        val nextManifest = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            assignment,CLASS_A_2025,2,$assignUrl,
        """.trimIndent()
        val parsedManifest = io.github.introbird.classtrack.domain.feed.ManifestParser.parse(nextManifest)
        val entry = parsedManifest.feedsFor(FeedKind.ASSIGNMENT, "CLASS_A_2025").single()
        feedPrefs.setInstalledVersionForKey(entry.feedKey, 1)

        // Test 1: HTML login page returned for assignment feed
        val htmlDownloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, nextManifest.toByteArray())
                    assignUrl -> FakeHttpsConnection(url, 200, "<!DOCTYPE html><html>Login</html>".toByteArray())
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )
        val orchestratorHtml = FeedSyncOrchestrator(
            context = context,
            downloader = htmlDownloader,
            cache = cache,
            feedPrefs = feedPrefs
        )
        val htmlOutcome = orchestratorHtml.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true
        )
        assertTrue(htmlOutcome is FeedCheckOutcome.Error)
        assertEquals(1, feedPrefs.getInstalledVersionForEntry(entry))
        assertEquals(listOf("feed|stay_1"), db.assignmentDao().getAllAssignments().first().map { it.id })

        // Test 2: 0-byte empty body returned for assignment feed
        val emptyDownloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, nextManifest.toByteArray())
                    assignUrl -> FakeHttpsConnection(url, 200, ByteArray(0))
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )
        val orchestratorEmpty = FeedSyncOrchestrator(
            context = context,
            downloader = emptyDownloader,
            cache = cache,
            feedPrefs = feedPrefs
        )
        val emptyOutcome = orchestratorEmpty.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true
        )
        assertTrue(emptyOutcome is FeedCheckOutcome.Error)
        assertEquals(listOf("feed|stay_1"), db.assignmentDao().getAllAssignments().first().map { it.id })
    }

    @Test
    fun checkHistoryLogsAllTriggersCapsAt30AndSeparatesLastCheckedVsLastUpdated() = runBlocking {
        val manifestUrl = "https://example.org/manifest.csv"
        val assignUrl = "https://example.org/assign.csv"
        feedPrefs.setManifestUrl(manifestUrl)

        var manifestBody = """
            type,col1,col2,col3,col4
            program,CLASS_A_2025,Class A,available,
            assignment,CLASS_A_2025,1,$assignUrl,
        """.trimIndent()
        var assignBody = """
            id,subject,class_date,text,teacher,deadline,posted_by,attachment_urls,batch
            h_task_1,Physics,2026-11-20,Initial task,Dr. Patel,2026-11-25,Dept,,
        """.trimIndent()

        val downloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    manifestUrl -> FakeHttpsConnection(url, 200, manifestBody.toByteArray())
                    assignUrl -> FakeHttpsConnection(url, 200, assignBody.toByteArray())
                    else -> FakeHttpsConnection(url, 404, ByteArray(0))
                }
            }
        )
        val orchestrator = FeedSyncOrchestrator(
            context = context,
            downloader = downloader,
            cache = cache,
            feedPrefs = feedPrefs
        )

        // 1. Background check updates data -> sets BOTH lastCheckTime and lastUpdatedTime
        val bgOutcome = orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = false,
            trigger = io.github.introbird.classtrack.domain.feed.CheckTrigger.BACKGROUND
        )
        assertTrue(bgOutcome is FeedCheckOutcome.AppliedSilently)
        val initialUpdatedAt = feedPrefs.getLastUpdatedTime()
        val initialCheckedAt = feedPrefs.getLastCheckTime()
        assertTrue(initialUpdatedAt > 0L)
        assertTrue(initialCheckedAt > 0L)

        // 2. App opened check returns UpToDate -> advances lastCheckTime, keeps lastUpdatedTime unchanged
        Thread.sleep(5)
        val appOpenOutcome = orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = false,
            trigger = io.github.introbird.classtrack.domain.feed.CheckTrigger.APP_OPENED
        )
        assertTrue(appOpenOutcome is FeedCheckOutcome.UpToDate)
        assertEquals(initialUpdatedAt, feedPrefs.getLastUpdatedTime())
        assertTrue(feedPrefs.getLastCheckTime() >= initialCheckedAt)

        // 3. Pull to refresh and Manual check record their exact labels
        orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = false,
            trigger = io.github.introbird.classtrack.domain.feed.CheckTrigger.PULL_TO_REFRESH
        )
        orchestrator.checkForUpdates(
            programId = "CLASS_A_2025",
            batchCode = "A1",
            isManual = true,
            trigger = io.github.introbird.classtrack.domain.feed.CheckTrigger.SETTINGS_MANUAL
        )

        val historyAfter4 = feedPrefs.getCheckHistory()
        assertEquals(
            listOf("Manual check", "Pull to refresh", "App opened", "Background"),
            historyAfter4.map { it.triggerLabel }
        )

        // 4. Exceed 30 checks -> capped cleanly at 30 newest-first
        repeat(30) { idx ->
            feedPrefs.recordCheckHistoryEntry(
                io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry(
                    checkedAtMillis = 2_000_000_000L + idx,
                    triggerLabel = "Background",
                    outcomeSummary = "Batch check $idx",
                    durationMs = 15L
                )
            )
        }
        val cappedHistory = feedPrefs.getCheckHistory()
        assertEquals(30, cappedHistory.size)
        assertEquals("Batch check 29", cappedHistory.first().outcomeSummary)
    }

    @Test
    fun checkHistoryCodecRoundTripsNewestFirstAndCapsAt30Entries() {
        val entries = (1..35).map { idx ->
            io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry(
                checkedAtMillis = 1_763_600_000_000L - idx * 60_000L,
                triggerLabel = when (idx % 4) {
                    0 -> "Background"
                    1 -> "App opened"
                    2 -> "Pull to refresh"
                    else -> "Manual check"
                },
                outcomeSummary = "Outcome #$idx",
                durationMs = idx * 45L
            )
        }

        val encoded = io.github.introbird.classtrack.domain.feed.FeedCheckHistoryCodec.encode(entries)
        val decoded = io.github.introbird.classtrack.domain.feed.FeedCheckHistoryCodec.decode(encoded)

        assertEquals(FeedConfig.MAX_CHECK_HISTORY_ENTRIES, decoded.size)
        assertEquals(30, decoded.size)
        assertEquals("Outcome #1", decoded.first().outcomeSummary)
        assertEquals("Outcome #30", decoded.last().outcomeSummary)
        assertEquals("App opened", decoded.first().triggerLabel)
        assertEquals(45L, decoded.first().durationMs)
    }

    @Test
    fun checkHistoryCodecIgnoresMalformedOrZeroTimestampEntries() {
        val raw = org.json.JSONArray().apply {
            put(
                org.json.JSONObject().apply {
                    put("checkedAtMillis", 0L)
                    put("triggerLabel", "Background")
                    put("outcomeSummary", "Invalid zero timestamp")
                }
            )
            put(
                org.json.JSONObject().apply {
                    put("checkedAtMillis", 1_763_600_123_000L)
                    put("triggerLabel", "App opened")
                    put("outcomeSummary", "Manifest & 3 feeds checked · Up to date")
                    put("durationMs", 312L)
                }
            )
        }.toString()

        val decoded = io.github.introbird.classtrack.domain.feed.FeedCheckHistoryCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals("App opened", decoded.single().triggerLabel)
        assertEquals("Manifest & 3 feeds checked · Up to date", decoded.single().outcomeSummary)
        assertEquals(312L, decoded.single().durationMs)

        assertTrue(io.github.introbird.classtrack.domain.feed.FeedCheckHistoryCodec.decode("not-valid-json").isEmpty())
    }

    private class FakeHttpsConnection(
        url: URL,
        private val httpStatus: Int,
        private val bodyBytes: ByteArray
    ) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = httpStatus
        override fun getContentLength(): Int = -1
        override fun getInputStream(): InputStream = ByteArrayInputStream(bodyBytes)
    }
}

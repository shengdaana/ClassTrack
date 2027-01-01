package io.github.introbird.classtrack

import android.content.Context
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.BatteryOptimizationHelper
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedCatalogResolver
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.feed.FeedCheckReport
import io.github.introbird.classtrack.domain.feed.FeedCheckOutcome
import io.github.introbird.classtrack.domain.feed.FeedDiagnosticEntry
import io.github.introbird.classtrack.domain.feed.FeedDownloadResult
import io.github.introbird.classtrack.domain.feed.FeedDownloader
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.FeedPullRefreshCoordinator
import io.github.introbird.classtrack.domain.feed.FeedUpdateProposal
import io.github.introbird.classtrack.domain.feed.IgnoredRowNotice
import io.github.introbird.classtrack.domain.feed.ManifestParser
import io.github.introbird.classtrack.domain.feed.ManifestTimetableProgram
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.domain.timetable.VenueCleanupHelper
import io.github.introbird.classtrack.notifications.FeedSyncScheduler
import io.github.introbird.classtrack.widget.WidgetContentSelector
import io.github.introbird.classtrack.widget.WidgetScheduler
import io.github.introbird.classtrack.widget.WidgetThemeRenderer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CombinedPolishDomainAndWidgetTest {

    // GROUP A: Venue cleanup migration + built-in rules check
    @Test
    fun venueCleanupClearsOnlyUneditedBuiltInLectureGalleryVenuesOnce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_venue_cleanup_${System.nanoTime()}", Context.MODE_PRIVATE)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.timetableEventDao()
            val builtInUneditedLg = TimetableEvent(
                id = "bi-1",
                date = "2026-11-10",
                startTime = "08:00",
                endTime = "09:00",
                subject = "Pathology",
                venue = "Lecture Gallery 1/2",
                originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
                isEdited = false
            )
            val builtInEditedLg = TimetableEvent(
                id = "bi-edited",
                date = "2026-11-10",
                startTime = "10:00",
                endTime = "11:00",
                subject = "Pharmacology",
                venue = "Lecture Gallery 3/4",
                originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
                isEdited = true
            )
            val builtInCustomVenue = TimetableEvent(
                id = "bi-other",
                date = "2026-11-10",
                startTime = "12:00",
                endTime = "13:00",
                subject = "Microbiology",
                venue = "Micro Lab",
                originSource = FeedMergeEngine.ORIGIN_LEGACY_BUILTIN,
                isEdited = false
            )
            val feedEvent = TimetableEvent(
                id = "feed-1",
                date = "2026-11-10",
                startTime = "14:00",
                endTime = "15:00",
                subject = "Medicine",
                venue = "Lecture Gallery 1/2",
                originSource = "TIMETABLE_FEED",
                isEdited = false
            )
            dao.insertEvents(listOf(builtInUneditedLg, builtInEditedLg, builtInCustomVenue, feedEvent))

            val ranFirst = VenueCleanupHelper.runIfNeeded(context, prefs, dao)
            assertTrue(ranFirst)
            assertTrue(prefs.getBoolean(VenueCleanupHelper.FLAG_VENUE_CLEANUP_V1, false))

            val stored = dao.getAllEvents().first().associateBy { it.id }
            assertNull(stored.getValue("bi-1").venue)
            assertEquals("Lecture Gallery 3/4", stored.getValue("bi-edited").venue)
            assertEquals("Micro Lab", stored.getValue("bi-other").venue)
            assertEquals("Lecture Gallery 1/2", stored.getValue("feed-1").venue)

            // Re-insert an event with Lecture Gallery and confirm second run is a no-op because flag is set
            dao.insertEvent(builtInUneditedLg.copy(id = "bi-2"))
            val ranSecond = VenueCleanupHelper.runIfNeeded(context, prefs, dao)
            assertFalse(ranSecond)
            assertEquals("Lecture Gallery 1/2", dao.getAllEvents().first().first { it.id == "bi-2" }.venue)
        } finally {
            db.close()
        }
    }

    // GROUP B: Pull-to-refresh 30-second throttle and exact snackbar outcomes
    @Test
    fun pullRefreshCoordinatorThrottles30SecondsAndFormatsExactMessages() {
        val coordinator = FeedPullRefreshCoordinator(throttleWindowMs = 30_000L)
        val outcome = FeedCheckOutcome.AppliedSilently(
            totalChanges = 2,
            summaryText = "2 new announcements",
            newUnreadAnnouncements = 2,
            assignmentChanges = 0
        )
        coordinator.recordCompletedCheck(outcome, finishedAtMs = 1_000L)

        assertEquals(outcome, coordinator.getThrottledOutcome(nowMs = 10_000L))
        assertEquals(outcome, coordinator.getThrottledOutcome(nowMs = 30_999L))
        assertNull(coordinator.getThrottledOutcome(nowMs = 31_000L))

        // Skipped does not overwrite recorded outcome
        coordinator.recordCompletedCheck(FeedCheckOutcome.Skipped, finishedAtMs = 40_000L)
        assertNull(coordinator.getThrottledOutcome(nowMs = 40_500L))

        assertEquals(
            "Updates aren't set up yet",
            FeedPullRefreshCoordinator.present(FeedCheckOutcome.NotConfigured).snackbarMessage
        )
        assertEquals(
            "Up to date",
            FeedPullRefreshCoordinator.present(FeedCheckOutcome.UpToDate).snackbarMessage
        )
        assertEquals(
            "Couldn't reach the server",
            FeedPullRefreshCoordinator.present(FeedCheckOutcome.Error("timeout", isOffline = true)).snackbarMessage
        )
        assertEquals(
            "3 new announcements",
            FeedPullRefreshCoordinator.present(
                FeedCheckOutcome.AppliedSilently(
                    totalChanges = 3,
                    summaryText = "3 announcements",
                    newUnreadAnnouncements = 3
                )
            ).snackbarMessage
        )
        assertEquals(
            "2 assignments updated",
            FeedPullRefreshCoordinator.present(
                FeedCheckOutcome.AppliedSilently(
                    totalChanges = 2,
                    summaryText = "2 assignments",
                    assignmentChanges = 2
                )
            ).snackbarMessage
        )
        val proposal = FeedUpdateProposal(
            programId = "cs_sem4",
            batchCode = "A1",
            manifest = ManifestParser.parse(""),
            manifestRaw = "",
            timetableMergePlan = null,
            targetTimetableVersion = 4
        )
        val confirmPresentation = FeedPullRefreshCoordinator.present(FeedCheckOutcome.NeedsConfirmation(proposal))
        assertEquals("Timetable update ready", confirmPresentation.snackbarMessage)
        assertEquals(proposal, confirmPresentation.proposalToOpen)
    }

    // GROUP D: Per-FA mute exclusion in NotificationTriggerCalculator
    @Test
    fun notificationCalculatorSkipsMutedAssessmentIdsAndHonorsMasterSwitch() {
        val zone = ZoneId.of("UTC")
        val nowMillis = LocalDateTime.of(2026, 11, 2, 7, 0).atZone(zone).toInstant().toEpochMilli()
        val faKeep = TimetableEvent(
            id = "fa-keep",
            date = "2026-11-04",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            topic = FaTopicCodec.encode("FA-1", "Hematology"),
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        val faMute = faKeep.copy(id = "fa-mute", subject = "Pharmacology")

        val planWithMute = NotificationTriggerCalculator.computePlan(
            events = listOf(faKeep, faMute),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 15,
                notifyAssessments = true,
                mutedAssessmentIds = setOf("fa-mute")
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )

        assertEquals(2, planWithMute.triggers.size)
        assertTrue(planWithMute.triggers.all { it.title.contains("Pathology") })
        assertFalse(planWithMute.triggers.any { it.title.contains("Pharmacology") })

        val planMasterOff = NotificationTriggerCalculator.computePlan(
            events = listOf(faKeep),
            assignments = emptyList(),
            prefs = NotificationPreferences(
                notifyClasses = false,
                notifyPersonal = false,
                notifyDeadlines = false,
                leadMinutes = 15,
                notifyAssessments = false,
                mutedAssessmentIds = emptySet()
            ),
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertTrue(planMasterOff.triggers.isEmpty())
    }

    // GROUP E: Widgets (Today 2x2, Due soon 2x2, Exam countdown 2x2, theme colors, status, 30s throttle)
    @Test
    fun widgetSelectorsColorsStatusAndThrottleCoverAllWidgetRequirements() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2026, 11, 20)
        val todayIso = today.toString()
        val tomorrowIso = today.plusDays(1).toString()

        val cls1 = TimetableEvent("t1", todayIso, "08:00", "09:00", "Pathology", eventType = EventType.LECTURE)
        val cls2 = TimetableEvent("t2", todayIso, "09:30", "10:30", "Pharmacology", eventType = EventType.LECTURE)
        val cls3Tomorrow = TimetableEvent("t3", tomorrowIso, "08:00", "09:00", "Anatomy", eventType = EventType.LECTURE)

        val liveData = WidgetContentSelector.selectTodayWidget(
            events = listOf(cls1, cls2, cls3Tomorrow),
            nowDateTime = ZonedDateTime.of(today, LocalTime.of(8, 20), zone)
        )
        assertEquals("Pathology", liveData.title)
        assertEquals("08:00 - 09:00", liveData.subtitle)
        assertTrue(liveData.statusBadge.startsWith("Now · "))
        assertEquals(2, liveData.totalClassesToday)
        assertEquals(0, liveData.doneClassesToday)
        assertEquals(0, liveData.activeSegmentIndex)

        val doneTodayData = WidgetContentSelector.selectTodayWidget(
            events = listOf(cls1, cls2, cls3Tomorrow),
            nowDateTime = ZonedDateTime.of(today, LocalTime.of(16, 0), zone)
        )
        assertEquals("Done for today", doneTodayData.title)
        assertEquals("Tomorrow · Anatomy · 08:00", doneTodayData.subtitle)

        val noClassesData = WidgetContentSelector.selectTodayWidget(
            events = listOf(cls1),
            holidays = listOf(AcademicHoliday("h1", todayIso, "Break", HolidayType.UNIVERSITY)),
            nowDateTime = ZonedDateTime.of(today, LocalTime.of(8, 20), zone)
        )
        assertEquals("No classes today", noClassesData.title)
        assertEquals(0, noClassesData.totalClassesToday)

        // Due soon selector: pending sorted soonest-first, urgent flags on overdue/today, capped at 3 rows
        val dueSoon = WidgetContentSelector.selectDueSoonWidget(
            assignments = listOf(
                AssignmentItem("d1", "path", "Pathology", todayIso, "T1", isDone = false, deadline = today.minusDays(1).toString()),
                AssignmentItem("d2", "anat", "Anatomy", todayIso, "T2", isDone = false, deadline = todayIso),
                AssignmentItem("d3", "pharm", "Pharmacology", todayIso, "T3", isDone = false, deadline = tomorrowIso),
                AssignmentItem("d4", "micro", "Microbiology", todayIso, "T4", isDone = false, deadline = today.plusDays(4).toString()),
                AssignmentItem("d5", "done", "Surgery", todayIso, "Done", isDone = true, deadline = todayIso)
            ),
            today = today
        )
        assertEquals(4, dueSoon.pendingCount)
        assertEquals(3, dueSoon.items.size)
        assertEquals("Overdue", dueSoon.items[0].dueLabel)
        assertTrue(dueSoon.items[0].isUrgent)
        assertEquals("Today", dueSoon.items[1].dueLabel)
        assertTrue(dueSoon.items[1].isUrgent)
        assertEquals("Tomorrow", dueSoon.items[2].dueLabel)
        assertFalse(dueSoon.items[2].isUrgent)
        assertEquals(0, WidgetContentSelector.selectDueSoonWidget(emptyList(), today).pendingCount)

        // Exam countdown selector
        val faFuture = TimetableEvent(
            id = "fa-1",
            date = today.plusDays(5).toString(),
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            topic = FaTopicCodec.encode("FA-2", "Neoplasia"),
            eventType = EventType.EXAM,
            originSource = FaTopicCodec.ORIGIN_FA_FEED
        )
        // Assessments are never treated as cancelled by the exam countdown widget selector.
        val faLegacyCancelled = faFuture.copy(id = "fa-legacy-canc", date = today.plusDays(1).toString(), isCancelled = true)
        val examData = WidgetContentSelector.selectExamCountdownWidget(listOf(faFuture, faLegacyCancelled), today)
        assertTrue(examData.hasAssessment)
        assertEquals("Tomorrow", examData.daysNumberOrWord)
        assertEquals("Pathology · FA-2", examData.title)
        assertTrue(WidgetContentSelector.selectExamCountdownWidget(listOf(faLegacyCancelled), today).hasAssessment)

        // Renderer status & Material You colors + refresh throttle
        assertEquals("Updating…", WidgetThemeRenderer.formatUpdatedStatus(123456L, isUpdating = true))
        val updatedLabel = WidgetThemeRenderer.formatUpdatedStatus(
            ZonedDateTime.of(today, LocalTime.of(9, 15), ZoneId.systemDefault()).toInstant().toEpochMilli(),
            isUpdating = false
        )
        assertTrue(updatedLabel.startsWith("Updated 9:15"))

        assertNotEquals(0, ContextCompat.getColor(context, R.color.widget_primary_bg))
        assertNotEquals(0, ContextCompat.getColor(context, R.color.widget_secondary_bg))
        assertNotEquals(0, ContextCompat.getColor(context, R.color.widget_tertiary_bg))

        assertTrue(WidgetScheduler.isManualRefreshThrottled(nowMillis = 20_000L, lastRefreshMillis = 1_000L))
        assertFalse(WidgetScheduler.isManualRefreshThrottled(nowMillis = 32_000L, lastRefreshMillis = 1_000L))
    }

    // GROUP F: Cross-host redirects, manifest diagnostics, catalog deduplication, frequency & battery helper
    @Test
    fun downloaderFollows5CrossHostHttpsRedirectsAcceptsExecUrlsAndRejectsLoopsOrHttp() {
        val startUrl = "https://script.google.com/macros/s/abc/exec?feed=announcements&token=secret123"
        val hop2 = "https://script.googleusercontent.com/macros/echo?user_content_key=xyz"
        val hop3 = "https://lh3.googleusercontent.com/final-output"

        val multiHopDownloader = FeedDownloader(
            connectionFactory = { url ->
                when (url.toString()) {
                    startUrl -> FakeConnection(url, 302, location = hop2, body = "")
                    hop2 -> FakeConnection(url, 307, location = hop3, body = "")
                    hop3 -> FakeConnection(url, 200, body = "id,date,title,body\na1,2026-11-20,Ok,Body\n")
                    else -> FakeConnection(url, 404, body = "")
                }
            }
        )

        val result = multiHopDownloader.downloadAndValidate(startUrl) { it.contains("a1") }
        assertTrue(result is FeedDownloadResult.Success)
        val success = result as FeedDownloadResult.Success
        assertEquals("lh3.googleusercontent.com", success.metadata.hostOnly)
        assertEquals(200, success.metadata.httpStatus)
        assertEquals(2, success.metadata.redirectCount)
        assertTrue(success.metadata.bytesDownloaded > 0)

        // >5 redirects rejected
        val loopDownloader = FeedDownloader(
            connectionFactory = { url -> FakeConnection(url, 302, location = "https://next.example.org/step", body = "") }
        )
        val tooMany = loopDownloader.downloadAndValidate("https://start.example.org/exec") { true }
        assertTrue(tooMany is FeedDownloadResult.Failure)
        assertTrue((tooMany as FeedDownloadResult.Failure).reason.contains("Too many redirects"))

        // Redirect downgrade to HTTP rejected
        val downgradeDownloader = FeedDownloader(
            connectionFactory = { url -> FakeConnection(url, 301, location = "http://insecure.example.org/csv", body = "") }
        )
        val downgrade = downgradeDownloader.downloadAndValidate("https://start.example.org/exec") { true }
        assertTrue(downgrade is FeedDownloadResult.Failure)
        assertTrue((downgrade as FeedDownloadResult.Failure).reason.contains("non-HTTPS"))
    }

    @Test
    fun manifestWarningsDetectUnknownProgramIdsAndShiftedUrlsAndCatalogResolvesPrograms() {
        val manifestCsv = """
            type,col1,col2,col3,col4
            program,cs_sem4,B.Sc. CS Semester 4,available,
            program,cs_sem6,B.Sc. CS Semester 6,available,
            announcement,*,2,https://example.org/ann.csv,
            timetable,cs_sem4,3,https://example.org/tt-sem4.csv,
            assignment,unknown_prog,1,https://example.org/asg.csv,
            fa,*,1,,https://example.org/shifted-fa.csv
        """.trimIndent()

        val parsed = ManifestParser.parse(manifestCsv)
        assertTrue(parsed.warnings.any { it.contains("unknown_prog") })
        assertTrue(parsed.warnings.any { it.contains("column 5") || it.contains("shifted columns") })
        assertFalse(parsed.warnings.any { it.contains("'*'") })

        val resolved = FeedCatalogResolver.resolvePrograms(parsed)
        assertEquals(2, resolved.size)
        assertEquals(1, resolved.count { it.id.equals("cs_sem4", ignoreCase = true) })
        val sem4 = resolved.first { it.id == "cs_sem4" } as ManifestTimetableProgram
        assertEquals("https://example.org/tt-sem4.csv", sem4.feedUrl)
    }

    @Test
    fun feedCheckReportRoundTripsJsonAndOmitsSensitiveCsvOrQueryTokens() {
        val report = FeedCheckReport(
            checkedAtMillis = 1_763_600_000_000L,
            triggerLabel = "Pull to refresh",
            summaryLine = "Checked manifest (0s, 3.2 KB) · Up to date",
            manifestWarnings = listOf("Feed 'assignment' references unknown program_id 'bad_id'"),
            entries = listOf(
                FeedDiagnosticEntry(
                    feedLabel = "Announcements",
                    feedKind = FeedKind.ANNOUNCEMENT.wireName,
                    hostOnly = "script.googleusercontent.com",
                    httpStatus = 200,
                    redirectCount = 2,
                    bytesDownloaded = 2048,
                    rowsParsed = 4,
                    ignoredRows = listOf(IgnoredRowNotice(rowNumber = 3, reason = "Invalid date")),
                    installedVersion = 2,
                    manifestVersion = 2,
                    outcome = "Updated (4 parsed, 1 ignored)"
                )
            )
        )

        val restored = FeedCheckReport.fromJson(report.toJson())
        assertEquals(report, restored)
        val sharedText = report.toShareableText()
        assertTrue(sharedText.contains("script.googleusercontent.com"))
        assertTrue(sharedText.contains("2 redirects"))
        assertTrue(sharedText.contains("Row 3: Invalid date"))
        assertFalse(sharedText.contains("token="))
    }

    @Test
    fun feedSyncSchedulerAndBatteryHelperWorkForBothFrequencies() {
        val zone = ZoneId.of("UTC")
        val morning0630 = LocalDateTime.of(2026, 11, 20, 6, 30).atZone(zone).toInstant().toEpochMilli()
        val expected0700 = LocalDateTime.of(2026, 11, 20, 7, 0).atZone(zone).toInstant().toEpochMilli()
        val expectedTomorrow0200 = LocalDateTime.of(2026, 11, 21, 2, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals(
            expected0700,
            FeedSyncScheduler.computeNextSyncMillis(morning0630, FeedCheckFrequency.A_FEW_TIMES_A_DAY, zone)
        )
        assertEquals(
            expectedTomorrow0200,
            FeedSyncScheduler.computeNextSyncMillis(morning0630, FeedCheckFrequency.NIGHTLY_ONLY, zone)
        )

        val sevenHours = 7L * 3600_000L
        assertTrue(
            FeedSyncScheduler.isStale(
                lastCheckMillis = morning0630,
                nowMillis = morning0630 + sevenHours,
                frequency = FeedCheckFrequency.A_FEW_TIMES_A_DAY
            )
        )
        assertFalse(
            FeedSyncScheduler.isStale(
                lastCheckMillis = morning0630,
                nowMillis = morning0630 + sevenHours,
                frequency = FeedCheckFrequency.NIGHTLY_ONLY
            )
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val batteryIntent = BatteryOptimizationHelper.buildBatterySettingsIntent(context)
        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, batteryIntent.action)
    }

    private class FakeConnection(
        url: URL,
        private val status: Int,
        private val location: String? = null,
        private val body: String
    ) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = status
        override fun getHeaderField(name: String?): String? =
            if (name.equals("Location", ignoreCase = true)) location else null
        override fun getContentLength(): Int = -1
        override fun getInputStream(): InputStream = ByteArrayInputStream(body.toByteArray())
    }
}

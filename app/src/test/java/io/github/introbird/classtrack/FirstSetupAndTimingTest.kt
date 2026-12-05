package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.feed.FeedCheckReport
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FirstSetupProgressEvent
import io.github.introbird.classtrack.domain.feed.FirstSetupRetrySource
import io.github.introbird.classtrack.domain.feed.FirstSetupStep
import io.github.introbird.classtrack.domain.feed.FirstSetupUiState
import io.github.introbird.classtrack.domain.feed.MultiFeedSyncHelper
import io.github.introbird.classtrack.domain.feed.StageTimingsMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstSetupAndTimingTest {

    @Test
    fun stageTimingsFormatsReadableSummaryAndAppearsInShareableReport() {
        val timings = StageTimingsMs(
            fetchMs = 120L,
            parseMs = 45L,
            mergeMs = 12L,
            dbWriteMs = 18L,
            totalMs = 210L
        )
        assertEquals(
            "Timings: fetch 120ms · parse 45ms · merge 12ms · db 18ms · total 210ms",
            timings.formatSummaryLine()
        )

        val report = FeedCheckReport(
            checkedAtMillis = 0L,
            triggerLabel = "Manual check",
            summaryLine = "Manifest & 3 feeds checked · Up to date",
            timingsMs = timings
        )
        val text = report.toShareableText()
        assertTrue(text.contains("Timings: fetch 120ms · parse 45ms · merge 12ms · db 18ms · total 210ms"))
    }

    @Test
    fun validateHeaderForKindChecksHeadersWithoutFullRowExpansion() {
        assertNotNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.TIMETABLE, "   "))
        assertNotNull(MultiFeedSyncHelper.validateHeaderForKind(FeedKind.TIMETABLE, "<html><body>Not CSV</body></html>"))

        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.TIMETABLE,
                "date,start_time,end_time,subject\n2026-11-30,09:00,10:00,Anatomy"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.PATTERN,
                "id,day,start_time,end_time,subject,start_date,end_date\np1,MON,09:00,10:00,Anatomy,2026-01-01,2026-03-01"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.ROTATION,
                "id,start_date,end_date,batch,department,start_time,end_time\nr1,2026-11-01,2026-11-30,A1,Surgery,09:00,10:00"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.CHANGES,
                "id,date,start_time,end_time,action,subject\nchg1,2026-11-30,09:00,10:00,CANCEL,Anatomy"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.FA,
                "date,start_time,end_time,subject,title\n2026-11-30,09:00,10:00,Pathology,FA-1"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.NOCLASS,
                "date,title,level\n2026-11-30,Foundation Day,university"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.ANNOUNCEMENT,
                "id,date,title,message\nann1,2026-11-30,Exam Notice,Bring ID cards"
            )
        )
        assertNull(
            MultiFeedSyncHelper.validateHeaderForKind(
                FeedKind.ASSIGNMENT,
                "id,subject,class_date,text\nasg1,Pharmacology,2026-11-30,Complete worksheet"
            )
        )
    }

    @Test
    fun firstSetupStateDefaultsAndProgressEventTrackRealSteps() {
        val initial = FirstSetupUiState()
        assertEquals(false, initial.isVisible)
        assertEquals(FirstSetupStep.CHECKING_LINK, initial.currentStep)
        assertEquals(0, initial.downloadedCount)
        assertEquals(0, initial.totalFeedsCount)

        val downloading = FirstSetupProgressEvent(
            step = FirstSetupStep.DOWNLOADING_FEEDS,
            completedFeeds = 2,
            totalFeeds = 5,
            currentFeedName = "Pattern Lectures"
        )
        assertEquals(FirstSetupStep.DOWNLOADING_FEEDS, downloading.step)
        assertEquals(2, downloading.completedFeeds)
        assertEquals(5, downloading.totalFeeds)
        assertEquals("Pattern Lectures", downloading.currentFeedName)

        val failed = FirstSetupUiState(
            isVisible = true,
            currentStep = FirstSetupStep.FAILED,
            errorMessage = "Timed out",
            errorReport = "ClassTrack Feed Check Report",
            retrySource = FirstSetupRetrySource.PROGRAM_LOAD
        )
        assertEquals(FirstSetupRetrySource.PROGRAM_LOAD, failed.retrySource)
        assertEquals("Timed out", failed.errorMessage)
    }
}

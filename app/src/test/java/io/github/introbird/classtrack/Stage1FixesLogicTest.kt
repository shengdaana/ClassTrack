package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.feed.AppOpenCheckThrottle
import io.github.introbird.classtrack.domain.feed.CheckTrigger
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.domain.feed.FeedFailureReasonFormatter
import io.github.introbird.classtrack.domain.notifications.AnnouncementNotificationPlan
import io.github.introbird.classtrack.domain.notifications.AnnouncementNotificationPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage1FixesLogicTest {

    private fun ann(
        id: String,
        title: String = "Title $id",
        body: String = "First line $id\nSecond line $id"
    ) = FeedAnnouncement(
        id = id,
        date = "2026-12-29",
        title = title,
        body = body,
        postedBy = "CR",
        attachments = emptyList(),
        isPinned = false
    )

    @Test
    fun announcementPlanner_emptyReturnsNone() {
        val plan = AnnouncementNotificationPlanner.plan(emptyList(), emptySet())
        assertEquals(AnnouncementNotificationPlan.None, plan)
    }

    @Test
    fun announcementPlanner_oneToThreeReturnsIndividualWithPreviewAndFullText() {
        val one = AnnouncementNotificationPlanner.plan(
            incomingAnnouncements = listOf(ann("a1", "Lab moved", "\n  Room changed to Lab 2  \nBring aprons.")),
            alreadyNotifiedIds = emptySet()
        )
        assertTrue(one is AnnouncementNotificationPlan.Individual)
        val oneItem = (one as AnnouncementNotificationPlan.Individual).items.single()
        assertEquals("a1", oneItem.announcementId)
        assertEquals("Lab moved", oneItem.title)
        assertEquals("Room changed to Lab 2", oneItem.previewLine)
        assertTrue(oneItem.fullText.contains("Bring aprons."))

        val three = AnnouncementNotificationPlanner.plan(
            incomingAnnouncements = listOf(ann("a1"), ann("a2"), ann("a3")),
            alreadyNotifiedIds = emptySet()
        )
        assertTrue(three is AnnouncementNotificationPlan.Individual)
        val items = (three as AnnouncementNotificationPlan.Individual).items
        assertEquals(3, items.size)
        assertEquals(3, items.map { it.notificationId }.toSet().size)
    }

    @Test
    fun announcementPlanner_fourOrMoreReturnsSummary() {
        val plan = AnnouncementNotificationPlanner.plan(
            incomingAnnouncements = listOf(ann("a1"), ann("a2"), ann("a3"), ann("a4")),
            alreadyNotifiedIds = emptySet()
        )
        assertTrue(plan is AnnouncementNotificationPlan.Summary)
        val summary = plan as AnnouncementNotificationPlan.Summary
        assertEquals(4, summary.count)
        assertEquals("4 new announcements", summary.title)
        assertEquals(listOf("a1", "a2", "a3", "a4"), summary.allIds)
    }

    @Test
    fun announcementPlanner_deduplicatesAndSkipsAlreadyNotified() {
        val plan = AnnouncementNotificationPlanner.plan(
            incomingAnnouncements = listOf(ann("a1"), ann("a2"), ann("a2"), ann("a3")),
            alreadyNotifiedIds = setOf("a1", "a3")
        )
        assertTrue(plan is AnnouncementNotificationPlan.Individual)
        assertEquals(listOf("a2"), (plan as AnnouncementNotificationPlan.Individual).allIds)

        val none = AnnouncementNotificationPlanner.plan(
            incomingAnnouncements = listOf(ann("a1")),
            alreadyNotifiedIds = setOf("a1")
        )
        assertEquals(AnnouncementNotificationPlan.None, none)
    }

    @Test
    fun appOpenThrottle_firstRunRunsImmediately() {
        assertTrue(AppOpenCheckThrottle.shouldRunAppOpenCheck(0L, 0L, 1_000_000L))
    }

    @Test
    fun appOpenThrottle_respects60MinSuccessWindow() {
        val start = 10_000_000L
        assertFalse(
            AppOpenCheckThrottle.shouldRunAppOpenCheck(
                lastSuccessMillis = start,
                lastFailureMillis = 0L,
                nowMillis = start + 60L * 60_000L
            )
        )
        assertTrue(
            AppOpenCheckThrottle.shouldRunAppOpenCheck(
                lastSuccessMillis = start,
                lastFailureMillis = 0L,
                nowMillis = start + 60L * 60_000L + 1L
            )
        )
    }

    @Test
    fun shouldRunCheck_pullToRefreshAndManualAlwaysRunAndAppOpenRetriesAfter5MinFailure() {
        val now = 20_000_000L
        val recentSuccess = now - 10L * 60_000L
        val recentFailure = now - 2L * 60_000L

        assertFalse(
            AppOpenCheckThrottle.shouldRunCheck(
                trigger = CheckTrigger.APP_OPENED,
                lastSuccessMillis = recentSuccess,
                lastFailureMillis = 0L,
                nowMillis = now
            )
        )
        assertFalse(
            AppOpenCheckThrottle.shouldRunCheck(
                trigger = CheckTrigger.APP_OPENED,
                lastSuccessMillis = 0L,
                lastFailureMillis = recentFailure,
                nowMillis = now
            )
        )
        assertTrue(
            AppOpenCheckThrottle.shouldRunCheck(
                trigger = CheckTrigger.APP_OPENED,
                lastSuccessMillis = 0L,
                lastFailureMillis = now - 5L * 60_000L,
                nowMillis = now
            )
        )
        assertTrue(
            AppOpenCheckThrottle.shouldRunCheck(
                trigger = CheckTrigger.PULL_TO_REFRESH,
                lastSuccessMillis = recentSuccess,
                lastFailureMillis = recentFailure,
                nowMillis = now
            )
        )
        assertTrue(
            AppOpenCheckThrottle.shouldRunCheck(
                trigger = CheckTrigger.SETTINGS_MANUAL,
                lastSuccessMillis = recentSuccess,
                lastFailureMillis = recentFailure,
                nowMillis = now
            )
        )
    }

    @Test
    fun appOpenThrottle_waits5MinAfterFailureEvenWhenSuccessIsOld() {
        val oldSuccess = 1_000_000L
        val failure = oldSuccess + 120L * 60_000L
        assertFalse(
            AppOpenCheckThrottle.shouldRunAppOpenCheck(
                lastSuccessMillis = oldSuccess,
                lastFailureMillis = failure,
                nowMillis = failure + 4L * 60_000L
            )
        )
        assertTrue(
            AppOpenCheckThrottle.shouldRunAppOpenCheck(
                lastSuccessMillis = oldSuccess,
                lastFailureMillis = failure,
                nowMillis = failure + 5L * 60_000L
            )
        )
    }

    @Test
    fun appOpenThrottle_freshSuccessResetsFailureTimer() {
        val failure = 5_000_000L
        val newerSuccess = failure + 60_000L
        assertFalse(
            AppOpenCheckThrottle.shouldRunAppOpenCheck(
                lastSuccessMillis = newerSuccess,
                lastFailureMillis = failure,
                nowMillis = newerSuccess + 10L * 60_000L
            )
        )
    }

    @Test
    fun failureReasonFormatter_mapsKnownErrorsToPlainEnglish() {
        assertEquals(
            FeedFailureReasonFormatter.REASON_NO_INTERNET,
            FeedFailureReasonFormatter.toPlainReason("UnknownHostException: example.com")
        )
        assertEquals(
            FeedFailureReasonFormatter.REASON_NO_INTERNET,
            FeedFailureReasonFormatter.toPlainReason(null)
        )
        assertEquals(
            FeedFailureReasonFormatter.REASON_TIMED_OUT,
            FeedFailureReasonFormatter.toPlainReason("Connection timed out after 15s")
        )
        assertEquals(
            FeedFailureReasonFormatter.REASON_NOT_A_CSV,
            FeedFailureReasonFormatter.toPlainReason("Received HTML web page instead of CSV")
        )
        assertEquals(
            "Server answered with error 503",
            FeedFailureReasonFormatter.toPlainReason("Server returned HTTP 503")
        )
        assertEquals(
            "Server answered with error 404",
            FeedFailureReasonFormatter.toPlainReason("anything", httpStatus = 404)
        )
        assertEquals(
            "Custom parser note",
            FeedFailureReasonFormatter.toPlainReason("Custom parser note")
        )
    }
}

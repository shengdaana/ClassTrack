package io.github.introbird.classtrack

import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.notifications.ScheduleChangeAlertHelper
import io.github.introbird.classtrack.notifications.FeedSyncScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Random

class GroupDFrequencyAndAlertLogicTest {

    @Test
    fun `check frequency enum includes hourly and two-hourly options and roundtrips cleanly`() {
        val entries = FeedCheckFrequency.entries
        assertTrue(entries.contains(FeedCheckFrequency.EVERY_HOUR))
        assertTrue(entries.contains(FeedCheckFrequency.EVERY_2_HOURS))
        assertTrue(entries.contains(FeedCheckFrequency.A_FEW_TIMES_A_DAY))
        assertTrue(entries.contains(FeedCheckFrequency.NIGHTLY_ONLY))

        entries.forEach { freq ->
            assertEquals(freq, FeedCheckFrequency.fromPrefValue(freq.prefValue))
        }
        assertEquals(FeedCheckFrequency.A_FEW_TIMES_A_DAY, FeedCheckFrequency.fromPrefValue("unknown"))
        assertEquals(FeedCheckFrequency.A_FEW_TIMES_A_DAY, FeedCheckFrequency.fromPrefValue(null))
    }

    @Test
    fun `staleness thresholds and isStale match each frequency`() {
        assertEquals(60L * 60_000L, FeedSyncScheduler.stalenessThresholdMs(FeedCheckFrequency.EVERY_HOUR))
        assertEquals(2L * 60L * 60_000L, FeedSyncScheduler.stalenessThresholdMs(FeedCheckFrequency.EVERY_2_HOURS))
        assertEquals(6L * 3600_000L, FeedSyncScheduler.stalenessThresholdMs(FeedCheckFrequency.A_FEW_TIMES_A_DAY))
        assertEquals(24L * 3600_000L, FeedSyncScheduler.stalenessThresholdMs(FeedCheckFrequency.NIGHTLY_ONLY))

        val now = 1_700_000_000_000L
        assertTrue(FeedSyncScheduler.isStale(0L, now, FeedCheckFrequency.EVERY_HOUR))
        assertFalse(FeedSyncScheduler.isStale(now - 59L * 60_000L, now, FeedCheckFrequency.EVERY_HOUR))
        assertTrue(FeedSyncScheduler.isStale(now - 60L * 60_000L, now, FeedCheckFrequency.EVERY_HOUR))

        assertFalse(FeedSyncScheduler.isStale(now - 119L * 60_000L, now, FeedCheckFrequency.EVERY_2_HOURS))
        assertTrue(FeedSyncScheduler.isStale(now - 120L * 60_000L, now, FeedCheckFrequency.EVERY_2_HOURS))
    }

    @Test
    fun `random jitter stays within 0 to 10 minutes and next sync adds jitter`() {
        val rng = Random(42L)
        repeat(50) {
            val jitter = FeedSyncScheduler.computeRandomJitterMillis(rng)
            assertTrue("Expected non-negative jitter, got $jitter", jitter >= 0L)
            assertTrue(
                "Expected jitter <= ${FeedSyncScheduler.MAX_JITTER_MS}, got $jitter",
                jitter <= FeedSyncScheduler.MAX_JITTER_MS
            )
        }

        val zone = ZoneId.of("UTC")
        val now = LocalDate.of(2026, 9, 10)
            .atTime(9, 15)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val hourlyBase = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = now,
            frequency = FeedCheckFrequency.EVERY_HOUR,
            zoneId = zone,
            jitterMillis = 0L
        )
        assertEquals("2026-09-10T10:00:00Z", Instant.ofEpochMilli(hourlyBase).toString())

        val jitterMs = 4L * 60_000L
        val hourlyWithJitter = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = now,
            frequency = FeedCheckFrequency.EVERY_HOUR,
            zoneId = zone,
            jitterMillis = jitterMs
        )
        assertEquals(hourlyBase + jitterMs, hourlyWithJitter)

        val twoHourlyBase = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = now,
            frequency = FeedCheckFrequency.EVERY_2_HOURS,
            zoneId = zone,
            jitterMillis = 0L
        )
        assertEquals("2026-09-10T10:00:00Z", Instant.ofEpochMilli(twoHourlyBase).toString())

        val multiDailyBase = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = now,
            frequency = FeedCheckFrequency.A_FEW_TIMES_A_DAY,
            zoneId = zone,
            jitterMillis = 0L
        )
        assertEquals("2026-09-10T13:00:00Z", Instant.ofEpochMilli(multiDailyBase).toString())

        val nightlyBase = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = now,
            frequency = FeedCheckFrequency.NIGHTLY_ONLY,
            zoneId = zone,
            jitterMillis = 0L
        )
        assertEquals("2026-09-11T02:00:00Z", Instant.ofEpochMilli(nightlyBase).toString())
    }

    @Test
    fun `schedule change digest filters by 14 day horizon and batch and deduplicates seen fingerprints`() {
        val today = LocalDate.of(2026, 9, 10)
        val inHorizonForH1 = TimetableChange(
            id = "chg|1",
            changeId = "1",
            programId = "PROG",
            feedKey = "changes|url:test",
            date = today.plusDays(2).toString(),
            startTime = "09:00",
            endTime = "10:00",
            action = TimetableChange.ACTION_CANCEL,
            subject = "Pathology",
            batch = "H1"
        )
        val globalInHorizon = TimetableChange(
            id = "chg|2",
            changeId = "2",
            programId = "PROG",
            feedKey = "changes|url:test",
            date = today.plusDays(14).toString(),
            startTime = "14:00",
            endTime = "15:00",
            action = TimetableChange.ACTION_REPLACE,
            subject = "Pharmacology",
            venue = "Hall 2",
            batch = null
        )
        val otherBatch = TimetableChange(
            id = "chg|3",
            changeId = "3",
            programId = "PROG",
            feedKey = "changes|url:test",
            date = today.plusDays(3).toString(),
            startTime = "11:00",
            endTime = "12:00",
            action = TimetableChange.ACTION_ADD,
            subject = "Microbiology",
            batch = "H2"
        )
        val pastChange = TimetableChange(
            id = "chg|4",
            changeId = "4",
            programId = "PROG",
            feedKey = "changes|url:test",
            date = today.minusDays(1).toString(),
            startTime = "08:00",
            endTime = "09:00",
            action = TimetableChange.ACTION_CANCEL,
            subject = "Anatomy",
            batch = null
        )
        val beyondHorizon = TimetableChange(
            id = "chg|5",
            changeId = "5",
            programId = "PROG",
            feedKey = "changes|url:test",
            date = today.plusDays(15).toString(),
            startTime = "10:00",
            endTime = "11:00",
            action = TimetableChange.ACTION_ADD,
            subject = "Physiology",
            batch = null
        )

        val allChanges = listOf(inHorizonForH1, globalInHorizon, otherBatch, pastChange, beyondHorizon)
        val firstDigest = ScheduleChangeAlertHelper.buildDigest(
            changes = allChanges,
            batchCode = "H1",
            alreadyAlertedFingerprints = emptySet(),
            today = today,
            use24Hour = true
        )
        assertNotNull(firstDigest)
        assertEquals(2, firstDigest!!.newChangesCount)
        assertEquals("2 upcoming schedule changes", firstDigest.title)
        assertEquals(inHorizonForH1.date, firstDigest.firstEventDateIso)
        assertTrue(firstDigest.body.contains("Cancelled · Pathology"))
        assertTrue(firstDigest.body.contains("Replaced · Pharmacology"))
        assertFalse(firstDigest.body.contains("Microbiology"))
        assertFalse(firstDigest.body.contains("Anatomy"))
        assertFalse(firstDigest.body.contains("Physiology"))

        // Re-running with recorded fingerprints produces null (no duplicate notification)
        val repeatDigest = ScheduleChangeAlertHelper.buildDigest(
            changes = allChanges,
            batchCode = "H1",
            alreadyAlertedFingerprints = firstDigest.newlyAlertedFingerprints,
            today = today,
            use24Hour = true
        )
        assertNull(repeatDigest)

        // Modifying the change row changes its fingerprint and alerts cleanly for just that update
        val editedChange = inHorizonForH1.copy(startTime = "10:00", endTime = "11:00")
        assertNotEquals(
            ScheduleChangeAlertHelper.fingerprintFor(inHorizonForH1),
            ScheduleChangeAlertHelper.fingerprintFor(editedChange)
        )
        val editedDigest = ScheduleChangeAlertHelper.buildDigest(
            changes = listOf(editedChange, globalInHorizon),
            batchCode = "H1",
            alreadyAlertedFingerprints = firstDigest.newlyAlertedFingerprints,
            today = today,
            use24Hour = true
        )
        assertNotNull(editedDigest)
        assertEquals(1, editedDigest!!.newChangesCount)
        assertEquals("1 upcoming schedule change", editedDigest.title)
    }
}

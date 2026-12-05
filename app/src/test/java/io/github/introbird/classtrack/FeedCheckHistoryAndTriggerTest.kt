package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.feed.CheckTrigger
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.feed.FeedCheckHistoryCodec
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.notifications.FeedSyncScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class FeedCheckHistoryAndTriggerTest {

    @Test
    fun checkTriggerEnumIncludesAllFourUpdateTriggers() {
        assertEquals(
            setOf(
                CheckTrigger.BACKGROUND,
                CheckTrigger.APP_OPENED,
                CheckTrigger.SETTINGS_MANUAL,
                CheckTrigger.PULL_TO_REFRESH
            ),
            CheckTrigger.entries.toSet()
        )
    }

    @Test
    fun checkHistoryConfigAndBlankDecodeDefaults() {
        assertEquals(30, FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
        assertTrue(FeedCheckHistoryCodec.decode(null).isEmpty())
        assertTrue(FeedCheckHistoryCodec.decode("").isEmpty())
        assertTrue(FeedCheckHistoryCodec.decode("   ").isEmpty())
    }

    @Test
    fun hourlyScheduleSkipsTooCloseNextHourWithinSixtySeconds() {
        val zone = ZoneId.of("UTC")
        val nearHourEnd = LocalDate.of(2026, 9, 10)
            .atTime(9, 59, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val next = FeedSyncScheduler.computeNextSyncMillis(
            nowMillis = nearHourEnd,
            frequency = FeedCheckFrequency.EVERY_HOUR,
            zoneId = zone,
            jitterMillis = 0L
        )
        assertEquals("2026-09-10T11:00:00Z", Instant.ofEpochMilli(next).toString())
    }

    @Test
    fun hourlyIsStaleTriggersAfterOneHourThreshold() {
        val lastCheck = 1_763_600_000_000L
        assertFalse(
            FeedSyncScheduler.isStale(
                lastCheckMillis = lastCheck,
                frequency = FeedCheckFrequency.EVERY_HOUR,
                nowMillis = lastCheck + 59 * 60_000L
            )
        )
        assertTrue(
            FeedSyncScheduler.isStale(
                lastCheckMillis = lastCheck,
                frequency = FeedCheckFrequency.EVERY_HOUR,
                nowMillis = lastCheck + 60 * 60_000L
            )
        )
    }
}

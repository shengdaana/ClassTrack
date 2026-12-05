package io.github.introbird.classtrack.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.feed.FeedPreferences
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Random

object FeedSyncScheduler {

    private const val REQUEST_CODE_NIGHTLY_FEED_SYNC = 900_000_002
    const val MAX_JITTER_MS = 10L * 60_000L
    const val HOURLY_STALENESS_THRESHOLD_MS = 60L * 60_000L
    const val TWO_HOURLY_STALENESS_THRESHOLD_MS = 2L * 60L * 60_000L
    const val MULTI_DAILY_STALENESS_THRESHOLD_MS = 6L * 3600_000L
    const val STALENESS_THRESHOLD_MS = 24L * 3600_000L
    private val MULTI_DAILY_HOURS = listOf(2, 7, 13, 19)
    private val TWO_HOURLY_HOURS = listOf(0, 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22)

    fun computeRandomJitterMillis(random: Random = Random()): Long {
        return (random.nextDouble() * MAX_JITTER_MS).toLong().coerceIn(0L, MAX_JITTER_MS)
    }

    fun scheduleNextSync(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = FeedPreferences(appContext)
        val pendingIntent = buildPendingIntent(appContext)

        if (prefs.getResolvedManifestUrl() == null || !prefs.isAutoUpdateEnabled()) {
            alarmManager.cancel(pendingIntent)
            prefs.setNextScheduledSyncMillis(0L)
            return
        }

        val jitter = computeRandomJitterMillis()
        val triggerAt = computeNextSyncMillis(
            nowMillis = nowMillis,
            frequency = prefs.getCheckFrequency(),
            zoneId = zoneId,
            jitterMillis = jitter
        )
        prefs.setNextScheduledSyncMillis(triggerAt)
        try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        } catch (_: SecurityException) {
            // Gracefully ignore if alarms are restricted
        }
    }

    fun scheduleNightlySync(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ) {
        scheduleNextSync(context, nowMillis, zoneId)
    }

    fun computeNextScheduledCheckMillis(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val prefs = FeedPreferences(context.applicationContext)
        if (prefs.getResolvedManifestUrl() == null || !prefs.isAutoUpdateEnabled()) {
            return null
        }
        val stored = prefs.getNextScheduledSyncMillis()
        if (stored > nowMillis) {
            return stored
        }
        return computeNextSyncMillis(
            nowMillis = nowMillis,
            frequency = prefs.getCheckFrequency(),
            zoneId = zoneId,
            jitterMillis = 0L
        )
    }

    fun stalenessThresholdMs(frequency: FeedCheckFrequency): Long {
        return when (frequency) {
            FeedCheckFrequency.EVERY_HOUR -> HOURLY_STALENESS_THRESHOLD_MS
            FeedCheckFrequency.EVERY_2_HOURS -> TWO_HOURLY_STALENESS_THRESHOLD_MS
            FeedCheckFrequency.A_FEW_TIMES_A_DAY -> MULTI_DAILY_STALENESS_THRESHOLD_MS
            FeedCheckFrequency.NIGHTLY_ONLY -> STALENESS_THRESHOLD_MS
        }
    }

    fun isStale(
        lastCheckMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        frequency: FeedCheckFrequency = FeedCheckFrequency.A_FEW_TIMES_A_DAY
    ): Boolean {
        if (lastCheckMillis <= 0L) return true
        return (nowMillis - lastCheckMillis) >= stalenessThresholdMs(frequency)
    }

    fun computeNextSyncMillis(
        nowMillis: Long,
        frequency: FeedCheckFrequency,
        zoneId: ZoneId = ZoneId.systemDefault(),
        jitterMillis: Long = 0L
    ): Long {
        val clampedJitter = jitterMillis.coerceIn(0L, MAX_JITTER_MS)
        val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today = zonedNow.toLocalDate()

        val baseMillis = when (frequency) {
            FeedCheckFrequency.EVERY_HOUR -> {
                val nextHour = zonedNow.truncatedTo(ChronoUnit.HOURS).plusHours(1)
                val nextMs = nextHour.toInstant().toEpochMilli()
                if (nextMs > nowMillis + 60_000L) {
                    nextMs
                } else {
                    nextHour.plusHours(1).toInstant().toEpochMilli()
                }
            }

            FeedCheckFrequency.EVERY_2_HOURS -> {
                val nextToday = TWO_HOURLY_HOURS
                    .map { hour -> today.atTime(hour, 0).atZone(zoneId).toInstant().toEpochMilli() }
                    .firstOrNull { it > nowMillis + 60_000L }
                nextToday ?: today.plusDays(1)
                    .atTime(TWO_HOURLY_HOURS.first(), 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }

            FeedCheckFrequency.A_FEW_TIMES_A_DAY -> {
                val nextToday = MULTI_DAILY_HOURS
                    .map { hour -> today.atTime(hour, 0).atZone(zoneId).toInstant().toEpochMilli() }
                    .firstOrNull { it > nowMillis + 60_000L }
                nextToday ?: today.plusDays(1)
                    .atTime(MULTI_DAILY_HOURS.first(), 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }

            FeedCheckFrequency.NIGHTLY_ONLY -> computeNextNightlySyncMillis(nowMillis, zoneId)
        }
        return baseMillis + clampedJitter
    }

    fun computeNextNightlySyncMillis(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val zonedNow = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val today2Am = zonedNow.toLocalDate()
            .atTime(2, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        return if (today2Am > nowMillis + 60_000L) {
            today2Am
        } else {
            zonedNow.toLocalDate()
                .plusDays(1)
                .atTime(2, 0)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, FeedSyncReceiver::class.java).apply {
            action = FeedSyncReceiver.ACTION_NIGHTLY_FEED_SYNC
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NIGHTLY_FEED_SYNC,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

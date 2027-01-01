package io.github.introbird.classtrack.domain.feed

import android.content.SharedPreferences
import io.github.introbird.classtrack.data.db.TimetableEventDao
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import java.util.Locale

/**
 * Cleans up historical duplicate cancelled feed rows produced when a feed event's ID
 * or fallback slot key changed across updates while an active twin exists at the same
 * (date, startTime, subject).
 */
object DuplicateFeedEventCleaner {

    const val PREF_KEY_CLEANUP_V1 = "duplicate_feed_cleanup_v1"

    fun findDuplicateCancelledFeedEvents(events: List<TimetableEvent>): List<TimetableEvent> {
        if (events.isEmpty()) return emptyList()

        val activeBySignature = HashMap<SlotSignature, MutableList<String>>()
        for (event in events) {
            if (!event.isCancelled) {
                val sig = signatureOf(event)
                activeBySignature.getOrPut(sig) { mutableListOf() }.add(event.id)
            }
        }
        if (activeBySignature.isEmpty()) return emptyList()

        return events.filter { event ->
            if (!event.isCancelled) return@filter false
            if (event.originSource.trim().equals("MANUAL", ignoreCase = true)) return@filter false
            val activeIds = activeBySignature[signatureOf(event)] ?: return@filter false
            activeIds.any { activeId -> activeId != event.id }
        }
    }

    /**
     * Returns feed-originated FA rows that were previously soft-cancelled by older sync logic
     * and have not been locally edited by the student.
     */
    fun findLegacyCancelledFaEvents(events: List<TimetableEvent>): List<TimetableEvent> {
        if (events.isEmpty()) return emptyList()
        return events.filter { event ->
            event.originSource == FaTopicCodec.ORIGIN_FA_FEED &&
                event.isCancelled &&
                !event.isEdited
        }
    }

    suspend fun cleanCancelledFaEvents(eventDao: TimetableEventDao): Int {
        val faEvents = eventDao.getEventsByOriginSource(FaTopicCodec.ORIGIN_FA_FEED)
        val staleCancelled = findLegacyCancelledFaEvents(faEvents)
        if (staleCancelled.isNotEmpty()) {
            eventDao.deleteEvents(staleCancelled)
        }
        return staleCancelled.size
    }

    suspend fun cleanDatabase(eventDao: TimetableEventDao): Int {
        val current = eventDao.getAllEventsList()
        val duplicates = findDuplicateCancelledFeedEvents(current)
        val legacyCancelledFa = findLegacyCancelledFaEvents(current)
        val toDelete = (duplicates + legacyCancelledFa).distinctBy { it.id }
        if (toDelete.isNotEmpty()) {
            eventDao.deleteEvents(toDelete)
        }
        return toDelete.size
    }

    suspend fun runOnceOnUpgradeIfNeeded(
        prefs: SharedPreferences,
        eventDao: TimetableEventDao
    ): Int {
        if (prefs.getBoolean(PREF_KEY_CLEANUP_V1, false)) {
            return 0
        }
        val deletedCount = cleanDatabase(eventDao)
        prefs.edit().putBoolean(PREF_KEY_CLEANUP_V1, true).apply()
        return deletedCount
    }

    private data class SlotSignature(
        val date: String,
        val normalizedStartTime: String,
        val normalizedSubject: String
    )

    private fun signatureOf(event: TimetableEvent): SlotSignature {
        val mins = ConflictDetector.parseMinutes(event.startTime)
        val normalizedStart = if (mins >= 0) {
            String.format(Locale.US, "%02d:%02d", mins / 60, mins % 60)
        } else {
            event.startTime.trim()
        }
        return SlotSignature(
            date = event.date.trim(),
            normalizedStartTime = normalizedStart,
            normalizedSubject = event.subject.trim().lowercase(Locale.ENGLISH)
        )
    }
}

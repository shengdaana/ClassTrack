package io.github.introbird.classtrack.domain.timetable

import android.content.Context
import android.content.SharedPreferences
import io.github.introbird.classtrack.data.db.TimetableEventDao
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.widget.WidgetScheduler

object VenueCleanupHelper {
    const val FLAG_VENUE_CLEANUP_V1 = "venue_cleanup_v1"
    const val LECTURE_GALLERY_PREFIX = "Lecture Gallery"

    suspend fun runIfNeeded(
        context: Context,
        prefs: SharedPreferences,
        eventDao: TimetableEventDao
    ): Boolean {
        if (prefs.getBoolean(FLAG_VENUE_CLEANUP_V1, false)) {
            return false
        }

        val builtInEvents = eventDao.getEventsByOriginSource(FeedMergeEngine.ORIGIN_LEGACY_BUILTIN)
        val toClear = builtInEvents.filter { event ->
            !event.isEdited && event.venue?.startsWith(LECTURE_GALLERY_PREFIX) == true
        }

        if (toClear.isNotEmpty()) {
            eventDao.updateEvents(toClear.map { it.copy(venue = null) })
        }

        prefs.edit().putBoolean(FLAG_VENUE_CLEANUP_V1, true).apply()
        runCatching { WidgetScheduler.refreshAllWidgets(context) }
        return true
    }
}

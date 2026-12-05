package io.github.introbird.classtrack

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsScore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.DuplicateFeedEventCleaner
import io.github.introbird.classtrack.domain.timetable.EventTag
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroupAGeneralPolishTest {

    private fun sampleEvent(
        id: String,
        date: String = "2026-11-25",
        start: String = "09:00",
        end: String = "10:00",
        subject: String = "Pathology",
        topic: String? = null,
        type: EventType = EventType.LECTURE,
        originSource: String = "FEED_TIMETABLE",
        cancelled: Boolean = false
    ) = TimetableEvent(
        id = id,
        date = date,
        startTime = start,
        endTime = end,
        subject = subject,
        topic = topic,
        eventType = type,
        originSource = originSource,
        isCancelled = cancelled
    )

    @Test
    fun duplicateCleanerRunsOnceWithPrefsGuardInRoomDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = context.getSharedPreferences("test_dup_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        try {
            val active = sampleEvent("feed|new", start = "10:00", subject = "Microbiology", cancelled = false)
            val dup = sampleEvent("feed|old", start = "10:00", subject = "Microbiology", cancelled = true)
            db.timetableEventDao().insertEvents(listOf(active, dup))

            val firstCount = DuplicateFeedEventCleaner.runOnceOnUpgradeIfNeeded(prefs, db.timetableEventDao())
            assertEquals(1, firstCount)
            assertTrue(prefs.getBoolean(DuplicateFeedEventCleaner.PREF_KEY_CLEANUP_V1, false))
            assertEquals(listOf("feed|new"), db.timetableEventDao().getAllEventsList().map { it.id })

            // Re-inserting another duplicate later should not run the one-time guard a second time
            val secondDup = sampleEvent("feed|old2", start = "10:00", subject = "Microbiology", cancelled = true)
            db.timetableEventDao().insertEvent(secondDup)
            val secondCount = DuplicateFeedEventCleaner.runOnceOnUpgradeIfNeeded(prefs, db.timetableEventDao())
            assertEquals(0, secondCount)
        } finally {
            db.close()
        }
    }
}

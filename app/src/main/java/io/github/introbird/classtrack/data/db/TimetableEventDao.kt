package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.introbird.classtrack.data.model.TimetableEvent
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableEventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: TimetableEvent)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<TimetableEvent>)

    @Update
    suspend fun updateEvent(event: TimetableEvent)

    @Update
    suspend fun updateEvents(events: List<TimetableEvent>)

    @Delete
    suspend fun deleteEvent(event: TimetableEvent)

    @Delete
    suspend fun deleteEvents(events: List<TimetableEvent>)

    @Query("DELETE FROM timetable_events WHERE id = :eventId")
    suspend fun deleteEventById(eventId: String)

    @Query("DELETE FROM timetable_events WHERE packageTag = :packageTag")
    suspend fun deleteEventsByPackageTag(packageTag: String)

    @Query("SELECT * FROM timetable_events WHERE date = :date ORDER BY startTime ASC")
    fun getEventsByDate(date: String): Flow<List<TimetableEvent>>

    @Query("SELECT * FROM timetable_events WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, startTime ASC")
    fun getEventsByDateRange(startDate: String, endDate: String): Flow<List<TimetableEvent>>

    @Query("SELECT * FROM timetable_events WHERE isCancelled = 0 ORDER BY date ASC, startTime ASC")
    fun getAllActiveEvents(): Flow<List<TimetableEvent>>

    @Query("SELECT * FROM timetable_events ORDER BY date ASC, startTime ASC")
    fun getAllEvents(): Flow<List<TimetableEvent>>

    @Query("SELECT * FROM timetable_events ORDER BY date ASC, startTime ASC")
    suspend fun getAllEventsList(): List<TimetableEvent>

    @Query("SELECT * FROM timetable_events WHERE id = :eventId")
    suspend fun getEventById(eventId: String): TimetableEvent?

    @Query("SELECT * FROM timetable_events WHERE originSource = :originSource")
    suspend fun getEventsByOriginSource(originSource: String): List<TimetableEvent>

    @Query("SELECT COUNT(*) FROM timetable_events WHERE packageTag = :packageTag")
    suspend fun countEventsByPackageTag(packageTag: String): Int

    @Query("SELECT DISTINCT packageTag FROM timetable_events WHERE packageTag IS NOT NULL AND packageTag != ''")
    fun getAllPackageTags(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM timetable_events")
    suspend fun getEventCount(): Int

    @Query("DELETE FROM timetable_events WHERE originSource = :originSource")
    suspend fun deleteEventsByOriginSource(originSource: String)

    @Query("DELETE FROM timetable_events WHERE originSource = :originSource AND isEdited = 0")
    suspend fun deleteUneditedEventsByOriginSource(originSource: String)

    @Query("SELECT * FROM timetable_events WHERE feedKey = :feedKey")
    suspend fun getEventsByFeedKey(feedKey: String): List<TimetableEvent>

    @Query("DELETE FROM timetable_events WHERE feedKey = :feedKey AND isEdited = 0")
    suspend fun deleteUneditedEventsByFeedKey(feedKey: String)

    @Query("DELETE FROM timetable_events")
    suspend fun deleteAllEvents()
}

package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.introbird.classtrack.data.model.TimetableChange
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableChangeDao {
    @Query("SELECT * FROM timetable_changes ORDER BY date ASC, startTime ASC")
    fun getAllChanges(): Flow<List<TimetableChange>>

    @Query("SELECT * FROM timetable_changes ORDER BY date ASC, startTime ASC")
    suspend fun getAllChangesList(): List<TimetableChange>

    @Query("SELECT * FROM timetable_changes WHERE feedKey = :feedKey ORDER BY date ASC, startTime ASC")
    suspend fun getChangesByFeedKey(feedKey: String): List<TimetableChange>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(changes: List<TimetableChange>)

    @Query("DELETE FROM timetable_changes WHERE feedKey = :feedKey")
    suspend fun deleteByFeedKey(feedKey: String)

    @Query("DELETE FROM timetable_changes WHERE feedKey IN (:feedKeys)")
    suspend fun deleteByFeedKeys(feedKeys: List<String>)

    @Query("DELETE FROM timetable_changes")
    suspend fun deleteAll()
}

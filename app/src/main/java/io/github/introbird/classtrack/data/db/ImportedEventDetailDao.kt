package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.introbird.classtrack.data.model.ImportedEventDetail
import kotlinx.coroutines.flow.Flow

@Dao
interface ImportedEventDetailDao {

    @Query("SELECT * FROM imported_event_details ORDER BY date ASC, displaySubject ASC")
    fun observeAll(): Flow<List<ImportedEventDetail>>

    @Query("SELECT * FROM imported_event_details ORDER BY date ASC, displaySubject ASC")
    suspend fun getAllList(): List<ImportedEventDetail>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ImportedEventDetail>)

    @Query("DELETE FROM imported_event_details WHERE normalizedSubject = :normalizedSubject")
    suspend fun deleteBySubject(normalizedSubject: String)

    @Query("DELETE FROM imported_event_details")
    suspend fun deleteAll()
}

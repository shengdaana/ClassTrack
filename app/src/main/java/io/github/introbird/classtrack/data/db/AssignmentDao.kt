package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.introbird.classtrack.data.model.AssignmentItem
import kotlinx.coroutines.flow.Flow

@Dao
interface AssignmentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignment(item: AssignmentItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignments(items: List<AssignmentItem>)

    @Update
    suspend fun updateAssignment(item: AssignmentItem)

    @Update
    suspend fun updateAssignments(items: List<AssignmentItem>)

    @Delete
    suspend fun deleteAssignment(item: AssignmentItem)

    @Delete
    suspend fun deleteAssignments(items: List<AssignmentItem>)

    @Query("SELECT * FROM assignments WHERE subjectKey = :subjectKey AND date = :date ORDER BY createdAt ASC")
    fun getAssignmentsForSubjectAndDate(subjectKey: String, date: String): Flow<List<AssignmentItem>>

    @Query("SELECT * FROM assignments ORDER BY date ASC, createdAt ASC")
    fun getAllAssignments(): Flow<List<AssignmentItem>>
}

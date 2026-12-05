package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.introbird.classtrack.data.model.PersonalReminder
import kotlinx.coroutines.flow.Flow

@Dao
interface PersonalReminderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: PersonalReminder)

    @Update
    suspend fun updateReminder(reminder: PersonalReminder)

    @Delete
    suspend fun deleteReminder(reminder: PersonalReminder)

    @Query("DELETE FROM personal_reminders WHERE id = :reminderId")
    suspend fun deleteReminderById(reminderId: String)

    @Query("DELETE FROM personal_reminders")
    suspend fun deleteAllReminders()

    @Query("SELECT * FROM personal_reminders ORDER BY isDone ASC, date ASC, time ASC")
    fun getAllReminders(): Flow<List<PersonalReminder>>

    @Query("SELECT * FROM personal_reminders ORDER BY date ASC, time ASC")
    suspend fun getAllRemindersList(): List<PersonalReminder>
}

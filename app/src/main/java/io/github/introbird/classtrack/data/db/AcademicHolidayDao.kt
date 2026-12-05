package io.github.introbird.classtrack.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.introbird.classtrack.data.model.AcademicHoliday
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicHolidayDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHoliday(holiday: AcademicHoliday)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHolidays(holidays: List<AcademicHoliday>)

    @Update
    suspend fun updateHoliday(holiday: AcademicHoliday)

    @Delete
    suspend fun deleteHoliday(holiday: AcademicHoliday)

    @Query("SELECT * FROM academic_holidays ORDER BY date ASC")
    fun getAllHolidays(): Flow<List<AcademicHoliday>>

    @Query("SELECT * FROM academic_holidays WHERE date = :date LIMIT 1")
    suspend fun getHolidayByDate(date: String): AcademicHoliday?

    @Query("SELECT * FROM academic_holidays WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    suspend fun getHolidaysByDateRange(startDate: String, endDate: String): List<AcademicHoliday>

    @Query("DELETE FROM academic_holidays WHERE id = :holidayId")
    suspend fun deleteHolidayById(holidayId: String)

    @Query("DELETE FROM academic_holidays WHERE id IN (:holidayIds)")
    suspend fun deleteHolidaysByIds(holidayIds: List<String>)

    @Query("DELETE FROM academic_holidays")
    suspend fun deleteAllHolidays()
}

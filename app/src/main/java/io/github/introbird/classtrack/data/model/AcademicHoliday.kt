package io.github.introbird.classtrack.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "academic_holidays")
data class AcademicHoliday(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),

    val date: String,                      // ISO-8601: YYYY-MM-DD
    val holidayName: String,               // e.g., "Diwali", "Republic Day", "University Closure"
    val holidayType: HolidayType = HolidayType.NATIONAL,
    val isRecurring: Boolean = false,      // true = same date every year
    val notes: String? = null              // e.g., "Annual semester break"
)

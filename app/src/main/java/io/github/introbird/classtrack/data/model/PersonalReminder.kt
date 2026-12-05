package io.github.introbird.classtrack.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "personal_reminders",
    indices = [
        Index(value = ["date"]),
        Index(value = ["time"])
    ]
)
data class PersonalReminder(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String? = null,
    val date: String,                 // ISO-8601: YYYY-MM-DD
    val time: String,                 // 24-hour: HH:mm
    val repeatRule: String = REPEAT_NONE, // "NONE", "DAILY", "WEEKLY"
    @ColumnInfo(defaultValue = "1")
    val isReminderEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "0")
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val REPEAT_NONE = "NONE"
        const val REPEAT_DAILY = "DAILY"
        const val REPEAT_WEEKLY = "WEEKLY"
    }
}

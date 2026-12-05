package io.github.introbird.classtrack.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "timetable_changes",
    indices = [
        Index(value = ["date"]),
        Index(value = ["startTime"]),
        Index(value = ["programId"]),
        Index(value = ["feedKey"])
    ]
)
data class TimetableChange(
    @PrimaryKey
    val id: String,
    val changeId: String,
    val programId: String,
    val feedKey: String,
    val date: String,
    val startTime: String,
    val endTime: String,
    val action: String = ACTION_REPLACE,
    val subject: String? = null,
    val topic: String? = null,
    val faculty: String? = null,
    val venue: String? = null,
    val eventTypeName: String? = null,
    val color: String? = null,
    val batch: String? = null,
    val note: String? = null,
    val tag: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun normalizedAction(): String = when (action.trim().lowercase()) {
        ACTION_CANCEL -> ACTION_CANCEL
        ACTION_ADD -> ACTION_ADD
        else -> ACTION_REPLACE
    }

    fun resolvedEventType(): EventType? {
        val raw = eventTypeName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            EventType.valueOf(raw.uppercase())
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val ACTION_REPLACE = "replace"
        const val ACTION_CANCEL = "cancel"
        const val ACTION_ADD = "add"
    }
}

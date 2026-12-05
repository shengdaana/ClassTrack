package io.github.introbird.classtrack.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "timetable_events",
    indices = [
        Index(value = ["date"]),
        Index(value = ["startTime"]),
        Index(value = ["originSource"]),
        Index(value = ["packageTag"]),
        Index(value = ["seriesId"]),
        Index(value = ["feedKey"])
    ]
)
data class TimetableEvent(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),

    // MANDATORY FIELDS
    val date: String,                      // ISO-8601: YYYY-MM-DD
    val startTime: String,                 // 24-hour: HH:mm (e.g., "09:30")
    val endTime: String,                   // 24-hour: HH:mm (e.g., "10:30")
    val subject: String,                   // e.g., "Physics", "Chemistry Lab"

    // OPTIONAL FIELDS (nullable)
    val topic: String? = null,             // e.g., "Waves & Optics", "Thermodynamics"
    val faculty: String? = null,           // e.g., "Dr. Sharma", "Prof. Patel"
    val venue: String? = null,             // e.g., "Lecture Hall A", "Lab 2"
    val seriesId: String? = null,          // Grouping ID for recurring class series
    val color: String? = null,             // Hex color format (e.g., "#EF9F27")

    // METADATA
    val eventType: EventType = EventType.LECTURE,
    val originSource: String = "MANUAL",   // "MANUAL", "CSV_IMPORT", "FEED_TIMETABLE", etc.
    val packageTag: String? = null,        // For bulk operations (e.g., "CSV_Import_Oct5_2026")
    val isCancelled: Boolean = false,      // Soft-delete: true = strike-through + hidden (optional)
    @ColumnInfo(defaultValue = "0")
    val isEdited: Boolean = false,
    val slotKey: String? = null,
    @ColumnInfo(defaultValue = "NULL")
    val tag: String? = null,
    @ColumnInfo(defaultValue = "NULL")
    val feedKey: String? = null,
    @ColumnInfo(defaultValue = "NULL")
    val examKind: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

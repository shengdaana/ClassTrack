package io.github.introbird.classtrack.data.model

import androidx.room.Entity

/**
 * Overlay-only imported day/subject details (Stage 9b, Room v7).
 * Never replaces master timetable rows or hand-edited classes.
 */
@Entity(
    tableName = "imported_event_details",
    primaryKeys = ["date", "normalizedSubject"]
)
data class ImportedEventDetail(
    val date: String,
    val normalizedSubject: String,
    val displaySubject: String,
    val topic: String? = null,
    val faculty: String? = null,
    val venue: String? = null,
    val importedAt: Long
)

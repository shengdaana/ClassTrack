package io.github.introbird.classtrack.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "assignments",
    indices = [
        Index(value = ["subjectKey"]),
        Index(value = ["date"])
    ]
)
data class AssignmentItem(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val subjectKey: String,
    val subject: String,
    val date: String,
    val text: String,
    val isDone: Boolean = false,
    val teacher: String? = null,
    val deadline: String? = null,
    val attachments: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun normalizeSubjectKey(subject: String): String = subject.trim().lowercase()
    }
}

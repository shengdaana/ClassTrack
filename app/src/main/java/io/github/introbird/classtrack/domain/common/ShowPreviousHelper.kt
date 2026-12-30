package io.github.introbird.classtrack.domain.common

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class PartitionedItems<T>(
    val current: List<T>,
    val previous: List<T>
)

enum class AssessmentUrgency {
    PAST,
    URGENT, // <= 2 days (including Today / Now)
    SOON,   // 3..4 days
    SAFE    // >= 5 days
}

data class AssessmentUrgencyInfo(
    val urgency: AssessmentUrgency,
    val primaryText: String,
    val secondaryText: String?,
    val isRunningNow: Boolean,
    val daysRemaining: Long
)

object AssessmentUrgencyHelper {
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    fun classify(
        eventDateIso: String,
        startTime: String?,
        endTime: String?,
        nowDate: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now()
    ): AssessmentUrgencyInfo? {
        val examDate = try {
            LocalDate.parse(eventDateIso.trim())
        } catch (_: Exception) {
            return null
        }

        val days = ChronoUnit.DAYS.between(nowDate, examDate)
        if (days < 0) {
            return AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.PAST,
                primaryText = "Past",
                secondaryText = null,
                isRunningNow = false,
                daysRemaining = days
            )
        }

        val runningNow = if (days == 0L) {
            isWithinTimeRange(startTime, endTime, nowTime)
        } else {
            false
        }

        return when {
            runningNow -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.URGENT,
                primaryText = "Now",
                secondaryText = null,
                isRunningNow = true,
                daysRemaining = 0L
            )
            days == 0L -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.URGENT,
                primaryText = "Today",
                secondaryText = null,
                isRunningNow = false,
                daysRemaining = 0L
            )
            days == 1L -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.URGENT,
                primaryText = "1",
                secondaryText = "day",
                isRunningNow = false,
                daysRemaining = 1L
            )
            days == 2L -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.URGENT,
                primaryText = "2",
                secondaryText = "days",
                isRunningNow = false,
                daysRemaining = 2L
            )
            days in 3L..4L -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.SOON,
                primaryText = days.toString(),
                secondaryText = "days",
                isRunningNow = false,
                daysRemaining = days
            )
            else -> AssessmentUrgencyInfo(
                urgency = AssessmentUrgency.SAFE,
                primaryText = days.toString(),
                secondaryText = "days",
                isRunningNow = false,
                daysRemaining = days
            )
        }
    }

    private fun isWithinTimeRange(startRaw: String?, endRaw: String?, nowTime: LocalTime): Boolean {
        val start = parseTimeOrNull(startRaw) ?: return false
        val end = parseTimeOrNull(endRaw) ?: return false
        return !nowTime.isBefore(start) && nowTime.isBefore(end)
    }

    private fun parseTimeOrNull(raw: String?): LocalTime? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            LocalTime.parse(clean, timeFormatter)
        } catch (_: Exception) {
            try {
                LocalTime.parse(clean)
            } catch (_: Exception) {
                null
            }
        }
    }
}

object ShowPreviousHelper {
    const val ANNOUNCEMENT_READ_ARCHIVE_DAYS = 30L
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    /**
     * Assessments stay in [PartitionedItems.current] on their exam day and move to
     * [PartitionedItems.previous] after the exam day has passed.
     */
    fun partitionAssessments(
        events: List<TimetableEvent>,
        today: LocalDate
    ): PartitionedItems<TimetableEvent> {
        val current = mutableListOf<TimetableEvent>()
        val previous = mutableListOf<TimetableEvent>()
        for (ev in events) {
            val date = parseDateOrNull(ev.date)
            if (date != null && date.isBefore(today)) {
                previous.add(ev)
            } else {
                current.add(ev)
            }
        }
        return PartitionedItems(current = current, previous = previous)
    }

    /**
     * Assignments with a past deadline move to [PartitionedItems.previous].
     * Assignments without a deadline stay in [PartitionedItems.current].
     */
    fun partitionAssignments(
        assignments: List<AssignmentItem>,
        today: LocalDate
    ): PartitionedItems<AssignmentItem> {
        val current = mutableListOf<AssignmentItem>()
        val previous = mutableListOf<AssignmentItem>()
        for (item in assignments) {
            val deadline = parseDateOrNull(item.deadline)
            if (deadline != null && deadline.isBefore(today)) {
                previous.add(item)
            } else {
                current.add(item)
            }
        }
        return PartitionedItems(current = current, previous = previous)
    }

    /**
     * Personal reminders whose scheduled date/time has passed move to [PartitionedItems.previous].
     */
    fun partitionReminders(
        reminders: List<PersonalReminder>,
        nowDate: LocalDate,
        nowTime: LocalTime
    ): PartitionedItems<PersonalReminder> {
        val current = mutableListOf<PersonalReminder>()
        val previous = mutableListOf<PersonalReminder>()
        for (reminder in reminders) {
            val date = parseDateOrNull(reminder.date)
            val isPast = when {
                date == null -> false
                date.isBefore(nowDate) -> true
                date.isEqual(nowDate) -> {
                    val time = parseTimeOrNull(reminder.time)
                    time != null && time.isBefore(nowTime)
                }
                else -> false
            }
            if (isPast) {
                previous.add(reminder)
            } else {
                current.add(reminder)
            }
        }
        return PartitionedItems(current = current, previous = previous)
    }

    /**
     * Announcements that are expired OR (read AND older than [ANNOUNCEMENT_READ_ARCHIVE_DAYS] days)
     * move to [PartitionedItems.previous]. Nothing is deleted.
     */
    fun partitionAnnouncements(
        announcements: List<FeedAnnouncement>,
        readIds: Set<String>,
        today: LocalDate
    ): PartitionedItems<FeedAnnouncement> {
        val archiveCutoff = today.minusDays(ANNOUNCEMENT_READ_ARCHIVE_DAYS)
        val current = mutableListOf<FeedAnnouncement>()
        val previous = mutableListOf<FeedAnnouncement>()
        for (ann in announcements) {
            val expiresDate = parseDateOrNull(ann.expires)
            val postedDate = parseDateOrNull(ann.date)
            val isExpired = expiresDate != null && expiresDate.isBefore(today)
            val isReadAndOld = ann.id in readIds && postedDate != null && postedDate.isBefore(archiveCutoff)
            if (isExpired || isReadAndOld) {
                previous.add(ann)
            } else {
                current.add(ann)
            }
        }
        return PartitionedItems(current = current, previous = previous)
    }

    private fun parseDateOrNull(raw: String?): LocalDate? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            LocalDate.parse(clean)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimeOrNull(raw: String?): LocalTime? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            LocalTime.parse(clean, timeFormatter)
        } catch (_: Exception) {
            try {
                LocalTime.parse(clean)
            } catch (_: Exception) {
                null
            }
        }
    }
}

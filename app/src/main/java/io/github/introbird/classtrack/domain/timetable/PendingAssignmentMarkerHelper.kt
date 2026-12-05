package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.TimetableEvent

data class MonthDayAssignments(
    val givenToday: List<AssignmentItem>,
    val dueToday: List<AssignmentItem>
) {
    val isEmpty: Boolean
        get() = givenToday.isEmpty() && dueToday.isEmpty()
}

object PendingAssignmentMarkerHelper {

    fun buildPendingCountMap(assignments: List<AssignmentItem>): Map<Pair<String, String>, Int> {
        val counts = mutableMapOf<Pair<String, String>, Int>()
        for (item in assignments) {
            if (!item.isDone) {
                val key = item.subjectKey to item.date
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
        return counts
    }

    fun countPendingForEvent(
        event: TimetableEvent,
        pendingCounts: Map<Pair<String, String>, Int>
    ): Int {
        val key = AssignmentItem.normalizeSubjectKey(event.subject) to event.date
        return pendingCounts[key] ?: 0
    }

    fun buildPendingDates(assignments: List<AssignmentItem>): Set<String> {
        val dates = mutableSetOf<String>()
        for (item in assignments) {
            if (item.isDone) continue
            val createdDate = item.date.trim()
            if (createdDate.isNotEmpty()) {
                dates.add(createdDate)
            }
            val deadlineDate = item.deadline?.trim().orEmpty()
            if (deadlineDate.isNotEmpty()) {
                dates.add(deadlineDate)
            }
        }
        return dates
    }

    fun assignmentsForMonthDay(
        assignments: List<AssignmentItem>,
        dateIso: String
    ): MonthDayAssignments {
        val target = dateIso.trim()
        val comparator = compareBy<AssignmentItem> { it.isDone }.thenBy { it.createdAt }
        val givenToday = assignments
            .filter { it.date.trim() == target }
            .sortedWith(comparator)
        val dueToday = assignments
            .filter { it.deadline?.trim() == target }
            .sortedWith(comparator)
        return MonthDayAssignments(
            givenToday = givenToday,
            dueToday = dueToday
        )
    }
}

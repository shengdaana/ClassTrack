package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent
import java.time.LocalDate
import java.time.YearMonth

data class PostingRange(
    val subject: String,
    val startDate: LocalDate,
    val endDate: LocalDate
) {
    fun contains(date: LocalDate): Boolean = !date.isBefore(startDate) && !date.isAfter(endDate)
}

data class DayPostingOverlay(
    val primary: PostingRange,
    val extraCount: Int,
    val isChangeDay: Boolean
)

data class PostingMonthOverlay(
    val ranges: List<PostingRange>,
    val byDate: Map<LocalDate, DayPostingOverlay>,
    val unrecognizedRows: List<String>
)

object PostingRangeCalculator {

    fun isPostingEvent(event: TimetableEvent): Boolean {
        val cleanSubject = event.subject.trim()
        return cleanSubject.endsWith("Posting", ignoreCase = true)
    }

    fun isRotationOrigin(event: TimetableEvent): Boolean {
        return event.originSource.contains("rotation", ignoreCase = true)
    }

    /**
     * Derives contiguous posting ranges from non-cancelled timetable events ending in "Posting"
     * and rotation events. Overlaps pick the first matching posting (sorted alphabetically)
     * with [DayPostingOverlay.extraCount] set to the number of additional overlapping postings.
     */
    fun buildMonthOverlay(
        month: YearMonth,
        allEvents: List<TimetableEvent>
    ): PostingMonthOverlay {
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()

        val datesBySubject = linkedMapOf<String, MutableSet<LocalDate>>()
        val unrecognized = mutableListOf<String>()

        for (event in allEvents) {
            if (event.isCancelled) continue
            val isPosting = isPostingEvent(event)
            val isRotation = isRotationOrigin(event)
            if (!isPosting && !isRotation) continue

            val date = try {
                LocalDate.parse(event.date.trim())
            } catch (_: Exception) {
                unrecognized.add("${event.subject} (${event.date})")
                continue
            }

            if (!isPosting && isRotation) {
                unrecognized.add(event.subject.trim().ifEmpty { event.id })
                continue
            }

            val cleanName = event.subject.trim()
            val existingKey = datesBySubject.keys.firstOrNull { it.equals(cleanName, ignoreCase = true) } ?: cleanName
            datesBySubject.getOrPut(existingKey) { mutableSetOf() }.add(date)
        }

        val allRanges = mutableListOf<PostingRange>()
        for ((subject, dates) in datesBySubject) {
            val sorted = dates.sorted()
            var start = sorted.first()
            var end = start
            for (i in 1 until sorted.size) {
                val next = sorted[i]
                if (next == end.plusDays(1)) {
                    end = next
                } else {
                    allRanges.add(PostingRange(subject = subject, startDate = start, endDate = end))
                    start = next
                    end = next
                }
            }
            allRanges.add(PostingRange(subject = subject, startDate = start, endDate = end))
        }

        val monthRanges = allRanges
            .filter { !it.endDate.isBefore(monthStart) && !it.startDate.isAfter(monthEnd) }
            .sortedWith(compareBy({ it.startDate }, { it.subject.lowercase() }))

        val rangeStartsByDate = monthRanges.groupBy { it.startDate }
        val byDate = linkedMapOf<LocalDate, DayPostingOverlay>()

        var cursor = monthStart
        while (!cursor.isAfter(monthEnd)) {
            val matches = monthRanges
                .filter { it.contains(cursor) }
                .sortedBy { it.subject.lowercase() }
            if (matches.isNotEmpty()) {
                val prevMatches = byDate[cursor.minusDays(1)]
                val startsHere = rangeStartsByDate[cursor].orEmpty()
                val isChangeDay = startsHere.any { started ->
                    prevMatches != null && !prevMatches.primary.subject.equals(started.subject, ignoreCase = true)
                } || (startsHere.isNotEmpty() && cursor != monthStart && hasRecentDifferentPosting(allRanges, cursor, startsHere.first().subject))

                byDate[cursor] = DayPostingOverlay(
                    primary = matches.first(),
                    extraCount = matches.size - 1,
                    isChangeDay = isChangeDay
                )
            }
            cursor = cursor.plusDays(1)
        }

        return PostingMonthOverlay(
            ranges = monthRanges,
            byDate = byDate,
            unrecognizedRows = unrecognized.distinct()
        )
    }

    private fun hasRecentDifferentPosting(
        allRanges: List<PostingRange>,
        startDate: LocalDate,
        subject: String
    ): Boolean {
        val windowStart = startDate.minusDays(3)
        val windowEnd = startDate.minusDays(1)
        return allRanges.any { range ->
            !range.subject.equals(subject, ignoreCase = true) &&
                !range.endDate.isBefore(windowStart) &&
                !range.endDate.isAfter(windowEnd)
        }
    }
}

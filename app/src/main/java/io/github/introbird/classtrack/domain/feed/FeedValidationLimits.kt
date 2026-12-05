package io.github.introbird.classtrack.domain.feed

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object FeedValidationLimits {
    const val MAX_EXPANDED_EVENTS = 5000
    const val MAX_SPAN_DAYS = 800L

    fun validateBounds(dates: Collection<LocalDate>, expandedCount: Int): String? {
        if (expandedCount > MAX_EXPANDED_EVENTS) {
            return "Feed expands to $expandedCount items (maximum allowed is $MAX_EXPANDED_EVENTS)."
        }
        if (dates.isNotEmpty()) {
            val minDate = dates.minOrNull()
            val maxDate = dates.maxOrNull()
            if (minDate != null && maxDate != null) {
                val spanDays = ChronoUnit.DAYS.between(minDate, maxDate)
                if (spanDays > MAX_SPAN_DAYS) {
                    return "Feed spans $spanDays days (maximum allowed is $MAX_SPAN_DAYS days)."
                }
            }
        }
        return null
    }

    fun validateDateStrings(dateStrings: Collection<String>, expandedCount: Int): String? {
        if (expandedCount > MAX_EXPANDED_EVENTS) {
            return "Feed expands to $expandedCount items (maximum allowed is $MAX_EXPANDED_EVENTS)."
        }
        val parsed = dateStrings.mapNotNull { raw ->
            try {
                LocalDate.parse(raw.trim())
            } catch (_: Exception) {
                null
            }
        }
        return validateBounds(parsed, expandedCount)
    }
}

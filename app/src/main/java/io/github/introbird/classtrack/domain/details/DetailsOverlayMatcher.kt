package io.github.introbird.classtrack.domain.details

import io.github.introbird.classtrack.data.model.ImportedEventDetail
import io.github.introbird.classtrack.data.model.TimetableEvent
import java.time.DayOfWeek
import java.time.LocalDate

data class DetailsImportReport(
    val matchedTopicsAdded: Int,
    val unmatchedRows: List<String>,
    val skippedHolidaysOrSundays: Int,
    val skippedInvalidRows: Int,
    val savedDetails: List<ImportedEventDetail>
) {
    val summaryLine: String
        get() = if (unmatchedRows.isEmpty()) {
            "$matchedTopicsAdded details added"
        } else {
            "$matchedTopicsAdded details added, ${unmatchedRows.size} had no matching class"
        }
}

/**
 * Pure Kotlin overlay matcher for imported day/subject details.
 * - Master timetable always wins
 * - Blank-only fill for topic, faculty, venue
 * - Hand-edited & cancelled classes are never touched
 * - Sundays & holidays are quietly skipped
 * - Unmatched rows are reported without creating ghost cards
 */
object DetailsOverlayMatcher {

    fun matchAndBuild(
        parsedRows: List<ParsedDetailRow>,
        masterEvents: List<TimetableEvent>,
        holidayDates: Set<String>,
        skippedInvalidRows: Int = 0,
        importedAtMillis: Long = System.currentTimeMillis()
    ): DetailsImportReport {
        val activeMasterKeys = masterEvents
            .filter { !it.isCancelled }
            .map { it.date.trim() to SubjectNormalizer.normalize(it.subject) }
            .toSet()

        val saved = LinkedHashMap<Pair<String, String>, ImportedEventDetail>()
        val unmatched = mutableListOf<String>()
        var skippedOffDays = 0

        for (row in parsedRows) {
            val isSunday = try {
                LocalDate.parse(row.date).dayOfWeek == DayOfWeek.SUNDAY
            } catch (_: Exception) {
                false
            }
            if (isSunday || row.date in holidayDates) {
                skippedOffDays++
                continue
            }

            val key = row.date to row.normalizedSubject
            if (key !in activeMasterKeys) {
                unmatched.add("${row.date} · ${row.subject}")
                continue
            }

            saved[key] = ImportedEventDetail(
                date = row.date,
                normalizedSubject = row.normalizedSubject,
                displaySubject = row.subject,
                topic = row.topic,
                faculty = row.faculty,
                venue = row.venue,
                importedAt = importedAtMillis
            )
        }

        return DetailsImportReport(
            matchedTopicsAdded = saved.size,
            unmatchedRows = unmatched,
            skippedHolidaysOrSundays = skippedOffDays,
            skippedInvalidRows = skippedInvalidRows,
            savedDetails = saved.values.toList()
        )
    }

    /**
     * Applies imported details as a non-destructive blank-only overlay in memory.
     */
    fun applyOverlay(
        events: List<TimetableEvent>,
        details: List<ImportedEventDetail>,
        holidayDates: Set<String> = emptySet()
    ): List<TimetableEvent> {
        if (details.isEmpty()) return events
        val byKey = details.associateBy { it.date.trim() to it.normalizedSubject }
        return events.map { event ->
            if (event.isCancelled || event.isEdited) return@map event
            if (event.date.trim() in holidayDates) return@map event
            val key = event.date.trim() to SubjectNormalizer.normalize(event.subject)
            val detail = byKey[key] ?: return@map event

            val mergedTopic = if (event.topic.isNullOrBlank()) detail.topic ?: event.topic else event.topic
            val mergedFaculty = if (event.faculty.isNullOrBlank()) detail.faculty ?: event.faculty else event.faculty
            val mergedVenue = if (event.venue.isNullOrBlank()) detail.venue ?: event.venue else event.venue

            if (mergedTopic == event.topic && mergedFaculty == event.faculty && mergedVenue == event.venue) {
                event
            } else {
                event.copy(
                    topic = mergedTopic,
                    faculty = mergedFaculty,
                    venue = mergedVenue
                )
            }
        }
    }
}

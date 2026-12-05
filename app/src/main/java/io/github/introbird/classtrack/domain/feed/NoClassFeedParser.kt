package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.HolidayType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class NoClassLevel(val priority: Int, val wireName: String, val displayLabel: String) {
    UNIVERSITY(priority = 3, wireName = "university", displayLabel = "University closure"),
    COLLEGE(priority = 2, wireName = "college", displayLabel = "College closure"),
    EXAM(priority = 1, wireName = "exam", displayLabel = "Exam block");

    companion object {
        fun fromRaw(raw: String?): NoClassLevel {
            return when (raw?.trim()?.lowercase()) {
                "college" -> COLLEGE
                "exam", "exams", "assessment" -> EXAM
                else -> UNIVERSITY
            }
        }
    }
}

data class NoClassDayEntry(
    val holiday: AcademicHoliday,
    val level: NoClassLevel
)

data class NoClassParseResult(
    val holidays: List<AcademicHoliday>,
    val errors: List<String>,
    val entries: List<NoClassDayEntry> = holidays.map { NoClassDayEntry(it, NoClassLevel.UNIVERSITY) },
    val limitError: String? = null
)

object NoClassFeedParser {

    const val FEED_HOLIDAY_ID_PREFIX = "feed-nc|"

    fun isFeedNoClassHoliday(holiday: AcademicHoliday): Boolean {
        return holiday.id.startsWith(FEED_HOLIDAY_ID_PREFIX)
    }

    fun isValidNoClassCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headers = buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasStart = (headers["startdate"] ?: headers["start"] ?: headers["date"]) != null
        val hasTitle = (headers["title"] ?: headers["name"] ?: headers["holidayname"]) != null
        if (!hasStart || !hasTitle) return false
        val parsed = parse(clean)
        return parsed.limitError == null
    }

    fun parse(
        csvContent: String,
        feedLabel: String? = null
    ): NoClassParseResult {
        val entries = mutableListOf<NoClassDayEntry>()
        val errors = mutableListOf<String>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return NoClassParseResult(emptyList(), errors, emptyList())
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = buildHeaderMap(headerRow)

        val idIdx = headers["id"]
        val startIdx = headers["startdate"] ?: headers["start"] ?: headers["date"]
        val endIdx = headers["enddate"] ?: headers["end"]
        val titleIdx = headers["title"] ?: headers["name"] ?: headers["holidayname"]
        val notesIdx = headers["notes"] ?: headers["note"] ?: headers["reason"]
        val levelIdx = headers["type"] ?: headers["level"] ?: headers["category"]

        if (startIdx == null || titleIdx == null) {
            return NoClassParseResult(
                holidays = emptyList(),
                errors = listOf("Missing required columns (startDate, title)."),
                entries = emptyList()
            )
        }

        val cleanLabel = feedLabel?.trim()?.takeIf { it.isNotEmpty() }
        val allDates = mutableListOf<LocalDate>()

        for (i in 1 until rawLines.size) {
            val cols = ManifestParser.parseCsvLine(rawLines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val rawStart = col(startIdx)
            val rawEnd = col(endIdx) ?: rawStart
            val title = col(titleIdx)
            if (rawStart.isNullOrBlank() || title.isNullOrBlank()) {
                errors.add("Line ${i + 1}: startDate and title are required.")
                continue
            }

            val startDate = parseDateOrNull(rawStart)
            val endDate = parseDateOrNull(rawEnd) ?: startDate
            if (startDate == null || endDate == null) {
                errors.add("Line ${i + 1}: invalid date range '$rawStart'..'$rawEnd'.")
                continue
            }

            val (orderedStart, orderedEnd) = if (endDate.isBefore(startDate)) {
                endDate to startDate
            } else {
                startDate to endDate
            }

            val span = ChronoUnit.DAYS.between(orderedStart, orderedEnd)
            if (span > FeedValidationLimits.MAX_SPAN_DAYS) {
                val msg = "No-class entry spans $span days (maximum allowed is ${FeedValidationLimits.MAX_SPAN_DAYS} days)."
                return NoClassParseResult(emptyList(), errors + msg, emptyList(), limitError = msg)
            }

            val rowId = col(idIdx)?.takeIf { it.isNotBlank() } ?: "row_$i"
            val notes = col(notesIdx)
            val level = NoClassLevel.fromRaw(col(levelIdx))
            val resolvedNotes = when {
                !notes.isNullOrBlank() -> notes
                level != NoClassLevel.UNIVERSITY -> level.displayLabel
                else -> null
            }

            var cursor = orderedStart
            while (!cursor.isAfter(orderedEnd)) {
                allDates.add(cursor)
                val dateIso = cursor.toString()
                val entryId = if (cleanLabel != null) {
                    "$FEED_HOLIDAY_ID_PREFIX$cleanLabel|$rowId|$dateIso"
                } else {
                    "$FEED_HOLIDAY_ID_PREFIX$rowId|$dateIso"
                }
                entries.add(
                    NoClassDayEntry(
                        holiday = AcademicHoliday(
                            id = entryId,
                            date = dateIso,
                            holidayName = title.trim(),
                            holidayType = HolidayType.UNIVERSITY,
                            isRecurring = false,
                            notes = resolvedNotes
                        ),
                        level = level
                    )
                )
                if (entries.size > FeedValidationLimits.MAX_EXPANDED_EVENTS) {
                    val msg = "No-class feed expands beyond ${FeedValidationLimits.MAX_EXPANDED_EVENTS} days."
                    return NoClassParseResult(emptyList(), errors + msg, emptyList(), limitError = msg)
                }
                cursor = cursor.plusDays(1)
            }
        }

        val limitError = FeedValidationLimits.validateBounds(allDates, entries.size)
        if (limitError != null) {
            return NoClassParseResult(emptyList(), errors + limitError, emptyList(), limitError = limitError)
        }

        val resolvedEntries = resolvePrecedence(entries)
        return NoClassParseResult(
            holidays = resolvedEntries.map { it.holiday },
            errors = errors,
            entries = resolvedEntries
        )
    }

    fun mergeByPrecedence(results: List<NoClassParseResult>): List<AcademicHoliday> {
        val allEntries = results.flatMap { it.entries }
        return resolvePrecedence(allEntries).map { it.holiday }
    }

    private fun resolvePrecedence(entries: List<NoClassDayEntry>): List<NoClassDayEntry> {
        if (entries.isEmpty()) return emptyList()
        val chosenByDate = LinkedHashMap<String, NoClassDayEntry>()
        for (entry in entries) {
            val dateKey = entry.holiday.date.trim()
            val existing = chosenByDate[dateKey]
            if (existing == null || entry.level.priority > existing.level.priority) {
                chosenByDate[dateKey] = entry
            }
        }
        return chosenByDate.values.toList()
    }

    private fun buildHeaderMap(headerRow: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, name ->
            val key = name.lowercase().replace(" ", "").replace("_", "").replace("-", "")
            map[key] = index
        }
        return map
    }

    private fun parseDateOrNull(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return try {
            LocalDate.parse(raw.trim())
        } catch (_: Exception) {
            null
        }
    }
}

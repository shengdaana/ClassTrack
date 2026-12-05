package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.TimetableChange
import java.time.LocalDate

data class ChangesFeedParseResult(
    val changes: List<TimetableChange>,
    val totalDataRows: Int,
    val errors: List<String>,
    val limitError: String? = null
)

object ChangesFeedParser {

    private val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")

    fun isValidChangesCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headers = FeedTimetableParser.buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasId = headers["id"] != null
        val hasDate = headers["date"] != null
        val hasStart = (headers["starttime"] ?: headers["start"]) != null
        val hasEnd = (headers["endtime"] ?: headers["end"]) != null
        val hasAction = (headers["action"] ?: headers["changeaction"] ?: headers["mode"]) != null
        if (!hasId || !hasDate || !hasStart || !hasEnd || !hasAction) return false
        val parsed = parse(
            csvContent = clean,
            programId = "",
            feedKey = "changes|validation"
        )
        return parsed.limitError == null &&
            !(parsed.totalDataRows > 0 && parsed.changes.isEmpty() && parsed.errors.isNotEmpty())
    }

    fun parse(
        csvContent: String,
        programId: String,
        feedKey: String,
        now: Long = System.currentTimeMillis()
    ): ChangesFeedParseResult {
        val changes = mutableListOf<TimetableChange>()
        val errors = mutableListOf<String>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return ChangesFeedParseResult(changes, 0, errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = FeedTimetableParser.buildHeaderMap(headerRow)

        val idIdx = headers["id"]
        val dateIdx = headers["date"]
        val startIdx = headers["starttime"] ?: headers["start"]
        val endIdx = headers["endtime"] ?: headers["end"]
        val actionIdx = headers["action"] ?: headers["changeaction"] ?: headers["mode"]

        val subjectIdx = headers["subject"] ?: headers["course"] ?: headers["title"]
        val topicIdx = headers["topic"]
        val facultyIdx = headers["faculty"] ?: headers["teacher"] ?: headers["professor"]
        val venueIdx = headers["venue"] ?: headers["room"] ?: headers["location"]
        val eventTypeIdx = headers["eventtype"] ?: headers["type"]
        val colorIdx = headers["color"] ?: headers["colour"] ?: headers["hex"]
        val batchIdx = headers["batch"] ?: headers["batches"]
        val noteIdx = headers["note"] ?: headers["notes"] ?: headers["reason"]
        val tagIdx = headers["tag"] ?: headers["category"]

        if (idIdx == null || dateIdx == null || startIdx == null || endIdx == null || actionIdx == null) {
            return ChangesFeedParseResult(
                changes = emptyList(),
                totalDataRows = 0,
                errors = listOf("Missing required changes columns (id, date, startTime, endTime, action).")
            )
        }

        var dataRows = 0
        val parsedDates = mutableListOf<LocalDate>()

        for (i in 1 until rawLines.size) {
            val cols = ManifestParser.parseCsvLine(rawLines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue
            dataRows++

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val rawId = col(idIdx)
            val rawDate = col(dateIdx)
            val rawStart = col(startIdx)
            val rawEnd = col(endIdx)
            val rawAction = col(actionIdx)

            if (rawId.isNullOrBlank() || rawDate.isNullOrBlank() || rawStart.isNullOrBlank() || rawEnd.isNullOrBlank()) {
                errors.add("Line ${i + 1}: id, date, startTime, and endTime are required.")
                continue
            }

            val parsedDate = try {
                LocalDate.parse(rawDate.trim())
            } catch (_: Exception) {
                errors.add("Line ${i + 1}: invalid date '$rawDate' (expected YYYY-MM-DD).")
                continue
            }

            val normStart = FeedTimetableParser.parseAndFormatTime(rawStart)
            val normEnd = FeedTimetableParser.parseAndFormatTime(rawEnd)
            if (normStart == null || normEnd == null) {
                errors.add("Line ${i + 1}: invalid startTime/endTime '$rawStart'–'$rawEnd'.")
                continue
            }

            val normalizedAction = when (rawAction?.trim()?.lowercase()) {
                null, "", TimetableChange.ACTION_REPLACE -> TimetableChange.ACTION_REPLACE
                TimetableChange.ACTION_CANCEL -> TimetableChange.ACTION_CANCEL
                TimetableChange.ACTION_ADD -> TimetableChange.ACTION_ADD
                else -> {
                    errors.add("Line ${i + 1}: unsupported change action '$rawAction' (expected replace, cancel, or add).")
                    continue
                }
            }

            val subject = col(subjectIdx)
            if (normalizedAction == TimetableChange.ACTION_ADD && subject.isNullOrBlank()) {
                errors.add("Line ${i + 1}: subject is required when action is 'add'.")
                continue
            }

            val rawColor = col(colorIdx)
            val validatedColor = if (rawColor != null && HEX_COLOR_REGEX.matches(rawColor)) rawColor.uppercase() else null
            val parsedType = col(eventTypeIdx)?.let { FeedTimetableParser.parseEventType(it).name }

            parsedDates.add(parsedDate)
            changes.add(
                TimetableChange(
                    id = "$feedKey|$rawId",
                    changeId = rawId,
                    programId = programId,
                    feedKey = feedKey,
                    date = parsedDate.toString(),
                    startTime = normStart,
                    endTime = normEnd,
                    action = normalizedAction,
                    subject = subject,
                    topic = col(topicIdx),
                    faculty = col(facultyIdx),
                    venue = col(venueIdx),
                    eventTypeName = parsedType,
                    color = validatedColor,
                    batch = col(batchIdx),
                    note = col(noteIdx),
                    tag = col(tagIdx),
                    updatedAt = now
                )
            )
        }

        val limitError = FeedValidationLimits.validateBounds(parsedDates, changes.size)
        if (limitError != null) {
            return ChangesFeedParseResult(
                changes = emptyList(),
                totalDataRows = dataRows,
                errors = errors + limitError,
                limitError = limitError
            )
        }

        return ChangesFeedParseResult(
            changes = changes,
            totalDataRows = dataRows,
            errors = errors
        )
    }
}

package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.csv.CsvParser
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class FeedTimetableParseResult(
    val events: List<TimetableEvent>,
    val totalDataRows: Int,
    val errors: List<CsvParser.ParseError>,
    val limitError: String? = null
)

object FeedTimetableParser {

    const val ORIGIN_FEED_TIMETABLE = "FEED_TIMETABLE"
    private val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")
    private val BATCH_SPLIT_REGEX = Regex("[,;|\\s]+")

    fun isValidFeedCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headerIndices = buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasDate = headerIndices["date"] != null
        val hasStart = (headerIndices["starttime"] ?: headerIndices["start"]) != null
        val hasEnd = (headerIndices["endtime"] ?: headerIndices["end"]) != null
        val hasSubject = (headerIndices["subject"] ?: headerIndices["course"] ?: headerIndices["title"]) != null
        if (!hasDate || !hasStart || !hasEnd || !hasSubject) return false
        val parsed = parse(csvContent = clean, programId = "", batchCode = null)
        return parsed.limitError == null
    }

    fun parse(
        csvContent: String,
        programId: String,
        batchCode: String?,
        originSource: String = ORIGIN_FEED_TIMETABLE,
        feedLabel: String? = null,
        feedKey: String? = null,
        now: Long = System.currentTimeMillis()
    ): FeedTimetableParseResult {
        val events = mutableListOf<TimetableEvent>()
        val errors = mutableListOf<CsvParser.ParseError>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return FeedTimetableParseResult(events, totalDataRows = 0, errors = errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headerIndices = buildHeaderMap(headerRow)

        val idIdx = headerIndices["id"] ?: headerIndices["slotid"] ?: headerIndices["eventid"]
        val dateIdx = headerIndices["date"]
        val startIdx = headerIndices["starttime"] ?: headerIndices["start"]
        val endIdx = headerIndices["endtime"] ?: headerIndices["end"]
        val subjectIdx = headerIndices["subject"] ?: headerIndices["course"] ?: headerIndices["title"]
        val topicIdx = headerIndices["topic"]
        val facultyIdx = headerIndices["faculty"] ?: headerIndices["teacher"] ?: headerIndices["professor"]
        val venueIdx = headerIndices["venue"] ?: headerIndices["room"] ?: headerIndices["location"]
        val typeIdx = headerIndices["eventtype"] ?: headerIndices["type"]
        val seriesIdx = headerIndices["seriesid"] ?: headerIndices["series"]
        val colorIdx = headerIndices["color"] ?: headerIndices["colour"] ?: headerIndices["hex"]
        val batchIdx = headerIndices["batch"] ?: headerIndices["batches"]
        val tagIdx = headerIndices["tag"] ?: headerIndices["category"]

        if (dateIdx == null || startIdx == null || endIdx == null || subjectIdx == null) {
            errors.add(
                CsvParser.ParseError(
                    lineNumber = 1,
                    row = headerRow.mapIndexed { i, s -> "col_$i" to s }.toMap(),
                    errorMessage = "Missing required columns (date, startTime, endTime, subject)."
                )
            )
            return FeedTimetableParseResult(events, totalDataRows = 0, errors = errors)
        }

        var dataRows = 0
        val allParsedDates = mutableListOf<LocalDate>()
        for (i in 1 until rawLines.size) {
            val cols = ManifestParser.parseCsvLine(rawLines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue
            dataRows++

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val rawDate = col(dateIdx)
            val startTime = col(startIdx)
            val endTime = col(endIdx)
            val subject = col(subjectIdx)

            val rowMap = headerRow.mapIndexed { idx, h -> h to (cols.getOrNull(idx) ?: "") }.toMap()
            if (rawDate.isNullOrBlank() || startTime.isNullOrBlank() || endTime.isNullOrBlank() || subject.isNullOrBlank()) {
                errors.add(
                    CsvParser.ParseError(
                        lineNumber = i + 1,
                        row = rowMap,
                        errorMessage = "Missing mandatory field (date, startTime, endTime, subject)."
                    )
                )
                continue
            }

            val localDate = try {
                LocalDate.parse(rawDate.trim())
            } catch (_: Exception) {
                errors.add(
                    CsvParser.ParseError(
                        lineNumber = i + 1,
                        row = rowMap,
                        errorMessage = "Invalid date '$rawDate' (expected YYYY-MM-DD)."
                    )
                )
                continue
            }
            allParsedDates.add(localDate)

            val normStart = parseAndFormatTime(startTime)
            val normEnd = parseAndFormatTime(endTime)
            if (normStart == null || normEnd == null) {
                errors.add(
                    CsvParser.ParseError(
                        lineNumber = i + 1,
                        row = rowMap,
                        errorMessage = "Invalid time '$startTime'–'$endTime' (expected HH:mm)."
                    )
                )
                continue
            }

            val rowBatch = col(batchIdx)
            if (!matchesBatch(rowBatch, batchCode)) {
                continue
            }

            val parsedDate = localDate.toString()
            val seriesId = col(seriesIdx)
            val rawId = col(idIdx)
            val slotKey = buildSlotKey(
                id = rawId,
                seriesId = seriesId,
                date = parsedDate,
                startTime = normStart,
                subject = subject,
                feedLabel = feedLabel
            )

            val rawColor = col(colorIdx)
            val validatedColor = if (rawColor != null && HEX_COLOR_REGEX.matches(rawColor)) {
                rawColor.uppercase()
            } else {
                null
            }

            val topic = col(topicIdx)
            val resolvedTag = EventTagHelper.resolveTag(
                subject = subject.trim(),
                topic = topic,
                explicitTag = col(tagIdx)
            )?.wireName

            events.add(
                TimetableEvent(
                    id = UUID.randomUUID().toString(),
                    date = parsedDate,
                    startTime = normStart,
                    endTime = normEnd,
                    subject = subject.trim(),
                    topic = topic,
                    faculty = col(facultyIdx),
                    venue = col(venueIdx),
                    seriesId = seriesId,
                    slotKey = slotKey,
                    color = validatedColor,
                    eventType = parseEventType(col(typeIdx)),
                    originSource = originSource,
                    packageTag = programId,
                    isEdited = false,
                    isCancelled = false,
                    tag = resolvedTag,
                    feedKey = feedKey,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        val limitError = FeedValidationLimits.validateBounds(
            dates = allParsedDates,
            expandedCount = events.size
        )
        if (limitError != null) {
            return FeedTimetableParseResult(
                events = emptyList(),
                totalDataRows = dataRows,
                errors = errors + CsvParser.ParseError(1, emptyMap(), limitError),
                limitError = limitError
            )
        }

        return FeedTimetableParseResult(
            events = events,
            totalDataRows = dataRows,
            errors = errors
        )
    }

    fun matchesBatch(rowBatchRaw: String?, targetBatchCode: String?): Boolean {
        val cleanRow = rowBatchRaw?.trim().orEmpty()
        if (cleanRow.isEmpty() || cleanRow.equals("all", ignoreCase = true) || cleanRow == "*") {
            return true
        }
        val cleanTarget = targetBatchCode?.trim()?.uppercase().orEmpty()
        if (cleanTarget.isEmpty()) {
            return true
        }
        val targetLetter = cleanTarget.firstOrNull { it.isLetter() }?.toString()
        val tokens = cleanRow.split(BATCH_SPLIT_REGEX)
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }

        if (tokens.any { it == "ALL" || it == "*" }) return true
        if (tokens.any { it == cleanTarget }) return true
        if (targetLetter != null && tokens.any { it == targetLetter }) return true
        return false
    }

    fun buildSlotKey(
        id: String?,
        seriesId: String?,
        date: String,
        startTime: String,
        subject: String,
        feedLabel: String? = null
    ): String {
        val cleanLabel = feedLabel?.trim()?.takeIf { it.isNotEmpty() }
        val cleanId = id?.trim()
        if (!cleanId.isNullOrEmpty()) {
            return if (cleanLabel != null) "feed|$cleanLabel|$cleanId" else "feed|$cleanId"
        }
        val prefix = seriesId?.trim()?.takeIf { it.isNotEmpty() } ?: subject.trim()
        return if (cleanLabel != null) {
            "feed|$cleanLabel|$prefix|$date|$startTime"
        } else {
            "$prefix|$date|$startTime"
        }
    }

    fun buildHeaderMap(headerRow: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, name ->
            val key = name.lowercase().replace(" ", "").replace("_", "").replace("-", "")
            map[key] = index
        }
        return map
    }

    fun parseEventType(typeStr: String?): EventType {
        if (typeStr.isNullOrBlank()) return EventType.LECTURE
        val clean = typeStr.trim().uppercase()
        return try {
            EventType.valueOf(clean)
        } catch (_: Exception) {
            when {
                clean.contains("PRAC") || clean.contains("LAB") -> EventType.PRACTICAL
                clean.contains("SEM") || clean.contains("TUTORIAL") -> EventType.SEMINAR
                clean.contains("EXAM") || clean.contains("TEST") || clean.contains("ASSESS") || clean == "FA" -> EventType.EXAM
                clean.contains("HOLI") || clean.contains("BREAK") -> EventType.HOLIDAY
                clean.contains("PERS") || clean.contains("DUTY") -> EventType.PERSONAL
                else -> EventType.LECTURE
            }
        }
    }

    fun parseAndFormatTime(rawTime: String?): String? {
        val clean = rawTime?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = clean.split(":")
        if (parts.size < 2) return null
        val hour = parts[0].trim().toIntOrNull() ?: return null
        val minute = parts[1].trim().toIntOrNull() ?: return null
        return try {
            LocalTime.of(hour, minute)
            "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
        } catch (_: Exception) {
            null
        }
    }
}

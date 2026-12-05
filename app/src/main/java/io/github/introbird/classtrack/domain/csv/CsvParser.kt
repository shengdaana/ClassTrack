package io.github.introbird.classtrack.domain.csv

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import java.util.UUID

class CsvParser {

    data class ParseResult(
        val events: List<TimetableEvent>,
        val errors: List<ParseError>
    )

    data class ParseError(
        val lineNumber: Int,
        val row: Map<String, String>,
        val errorMessage: String
    )

    fun parseCSV(csvContent: String, packageTag: String? = null): ParseResult {
        val events = mutableListOf<TimetableEvent>()
        val errors = mutableListOf<ParseError>()

        val cleanContent = if (csvContent.startsWith("\uFEFF")) csvContent.substring(1) else csvContent
        val rawLines = cleanContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        if (rawLines.isEmpty()) {
            return ParseResult(events, errors)
        }

        val headerRow = parseCsvLine(rawLines[0])
        val headerIndices = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, name ->
            val normalized = normalizeHeader(name)
            headerIndices[normalized] = index
        }

        // Required headers check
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

        if (dateIdx == null || startIdx == null || endIdx == null || subjectIdx == null) {
            errors.add(
                ParseError(
                    lineNumber = 1,
                    row = headerRow.mapIndexed { i, s -> "col_$i" to s }.toMap(),
                    errorMessage = "Missing required columns. Header must include: date, startTime, endTime, subject (topic, faculty, venue, eventType are optional)."
                )
            )
            return ParseResult(events, errors)
        }

        val hexColorRegex = Regex("^#[0-9a-fA-F]{6}$")

        for (i in 1 until rawLines.size) {
            val line = rawLines[i]
            val lineNumber = i + 1
            val cols = parseCsvLine(line)

            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) {
                continue
            }

            fun getCol(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                val v = cols[idx].trim()
                return if (v.isEmpty()) null else v
            }

            val date = getCol(dateIdx)
            val startTime = getCol(startIdx)
            val endTime = getCol(endIdx)
            val subject = getCol(subjectIdx)

            val rowMap = headerRow.mapIndexed { idx, h ->
                h to (cols.getOrNull(idx) ?: "")
            }.toMap()

            if (date.isNullOrBlank() || startTime.isNullOrBlank() || endTime.isNullOrBlank() || subject.isNullOrBlank()) {
                errors.add(
                    ParseError(
                        lineNumber = lineNumber,
                        row = rowMap,
                        errorMessage = "Mandatory field missing (date, startTime, endTime, and subject are required)"
                    )
                )
                continue
            }

            // Normalize time format to HH:mm (e.g. "9:00" -> "09:00")
            val normStartTime = formatTime(startTime)
            val normEndTime = formatTime(endTime)

            val eventTypeStr = getCol(typeIdx)
            val eventType = parseEventType(eventTypeStr)

            val rawSeriesId = getCol(seriesIdx)
            val seriesId = rawSeriesId?.trim()?.ifEmpty { null }

            val rawColor = getCol(colorIdx)?.trim()
            val validatedColor = if (rawColor != null && hexColorRegex.matches(rawColor)) {
                rawColor.uppercase()
            } else {
                null
            }

            val event = TimetableEvent(
                id = UUID.randomUUID().toString(),
                date = date.trim(),
                startTime = normStartTime,
                endTime = normEndTime,
                subject = subject.trim(),
                topic = getCol(topicIdx),
                faculty = getCol(facultyIdx),
                venue = getCol(venueIdx),
                seriesId = seriesId,
                color = validatedColor,
                eventType = eventType,
                originSource = "CSV_IMPORT",
                packageTag = packageTag,
                isCancelled = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )

            events.add(event)
        }

        return ParseResult(events, errors)
    }

    private fun normalizeHeader(header: String): String {
        return header.lowercase().replace(" ", "").replace("_", "").replace("-", "")
    }

    private fun parseEventType(typeStr: String?): EventType {
        if (typeStr.isNullOrBlank()) return EventType.LECTURE
        val clean = typeStr.trim().uppercase()
        return try {
            EventType.valueOf(clean)
        } catch (_: Exception) {
            when {
                clean.contains("PRAC") || clean.contains("LAB") -> EventType.PRACTICAL
                clean.contains("SEM") || clean.contains("TUTORIAL") -> EventType.SEMINAR
                clean.contains("EXAM") || clean.contains("TEST") || clean.contains("ASSESS") -> EventType.EXAM
                clean.contains("HOLI") || clean.contains("BREAK") -> EventType.HOLIDAY
                else -> EventType.LECTURE
            }
        }
    }

    private fun formatTime(time: String): String {
        val t = time.trim()
        val parts = t.split(":")
        return if (parts.size >= 2) {
            val h = parts[0].trim().padStart(2, '0')
            val m = parts[1].trim().padStart(2, '0')
            "$h:$m"
        } else {
            t
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < line.length) {
            val c = line[i]
            when {
                c == '\"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '\"') {
                        sb.append('\"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    tokens.add(sb.toString().trim())
                    sb.clear()
                }
                else -> {
                    sb.append(c)
                }
            }
            i++
        }
        tokens.add(sb.toString().trim())
        return tokens
    }
}

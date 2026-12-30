package io.github.introbird.classtrack.domain.details

import io.github.introbird.classtrack.data.model.ImportedEventDetail
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ParsedDetailRow(
    val date: String,
    val subject: String,
    val normalizedSubject: String,
    val topic: String?,
    val faculty: String?,
    val venue: String?
)

data class DetailsCsvParseResult(
    val rows: List<ParsedDetailRow>,
    val skippedInvalidRows: Int,
    val errorMessage: String? = null
)

/**
 * Pure Kotlin CSV parser & exporter for "Add details with AI".
 * Enforces max 2,000 rows and max 1 MB input; skips invalid rows gracefully.
 */
object DetailsCsvParser {
    const val MAX_ROWS = 2_000
    const val MAX_BYTES = 1 * 1024 * 1024

    private val DMY_SLASH = DateTimeFormatter.ofPattern("d/M/yyyy")
    private val DMY_DASH = DateTimeFormatter.ofPattern("d-M-yyyy")

    fun parse(rawCsv: String): DetailsCsvParseResult {
        val byteLen = rawCsv.toByteArray(Charsets.UTF_8).size
        if (byteLen > MAX_BYTES) {
            return DetailsCsvParseResult(
                rows = emptyList(),
                skippedInvalidRows = 0,
                errorMessage = "File is larger than 1 MB. Split it into smaller months and try again."
            )
        }
        val cleaned = rawCsv.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return DetailsCsvParseResult(
                rows = emptyList(),
                skippedInvalidRows = 0,
                errorMessage = "No CSV rows found."
            )
        }

        val allLines = parseCsvLines(cleaned)
        if (allLines.isEmpty()) {
            return DetailsCsvParseResult(
                rows = emptyList(),
                skippedInvalidRows = 0,
                errorMessage = "No CSV rows found."
            )
        }

        val header = allLines.first().map { it.trim().lowercase() }
        val dateIdx = header.indexOfFirst { it == "date" || it == "day" }
        val subjectIdx = header.indexOfFirst { it == "subject" || it == "course" || it == "class" }
        val topicIdx = header.indexOfFirst { it == "topic" || it == "title" || it == "lecture" }
        val facultyIdx = header.indexOfFirst { it == "faculty" || it == "teacher" || it == "professor" }
        val venueIdx = header.indexOfFirst { it == "venue" || it == "room" || it == "hall" || it == "location" }

        if (dateIdx < 0 || subjectIdx < 0) {
            return DetailsCsvParseResult(
                rows = emptyList(),
                skippedInvalidRows = 0,
                errorMessage = "Header must include at least 'date' and 'subject' columns."
            )
        }

        val dataLines = allLines.drop(1)
        if (dataLines.size > MAX_ROWS) {
            return DetailsCsvParseResult(
                rows = emptyList(),
                skippedInvalidRows = 0,
                errorMessage = "Too many rows (max $MAX_ROWS). Split into smaller batches and try again."
            )
        }

        val parsedRows = mutableListOf<ParsedDetailRow>()
        var skipped = 0

        for (cols in dataLines) {
            if (cols.all { it.isBlank() }) continue
            val rawDate = cols.getOrNull(dateIdx)?.trim().orEmpty()
            val rawSubject = cols.getOrNull(subjectIdx)?.trim().orEmpty()
            val isoDate = parseDateIso(rawDate)
            val normSubject = SubjectNormalizer.normalize(rawSubject)

            if (isoDate == null || normSubject.isEmpty()) {
                skipped++
                continue
            }

            val topic = topicIdx.takeIf { it >= 0 }?.let { cols.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
            val faculty = facultyIdx.takeIf { it >= 0 }?.let { cols.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }
            val venue = venueIdx.takeIf { it >= 0 }?.let { cols.getOrNull(it)?.trim() }?.takeIf { it.isNotEmpty() }

            if (topic == null && faculty == null && venue == null) {
                skipped++
                continue
            }

            parsedRows.add(
                ParsedDetailRow(
                    date = isoDate,
                    subject = rawSubject,
                    normalizedSubject = normSubject,
                    topic = topic,
                    faculty = faculty,
                    venue = venue
                )
            )
        }

        return DetailsCsvParseResult(
            rows = parsedRows,
            skippedInvalidRows = skipped
        )
    }

    fun exportToCsv(details: List<ImportedEventDetail>): String {
        val sb = StringBuilder()
        sb.appendLine("date,subject,topic,faculty,venue")
        for (item in details.sortedWith(compareBy({ it.date }, { it.displaySubject }))) {
            sb.append(csvEscape(item.date)).append(',')
                .append(csvEscape(item.displaySubject)).append(',')
                .append(csvEscape(item.topic.orEmpty())).append(',')
                .append(csvEscape(item.faculty.orEmpty())).append(',')
                .append(csvEscape(item.venue.orEmpty()))
                .appendLine()
        }
        return sb.toString()
    }

    internal fun parseDateIso(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed).toString()
        } catch (_: Exception) {
            try {
                LocalDate.parse(trimmed, DMY_SLASH).toString()
            } catch (_: Exception) {
                try {
                    LocalDate.parse(trimmed, DMY_DASH).toString()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun csvEscape(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    internal fun parseCsvLines(input: String): List<List<String>> {
        val result = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            currentField.append('"')
                            i += 2
                            continue
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    // ignore CR, handle LF
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    result.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            result.add(currentRow.toList())
        }
        return result
    }
}

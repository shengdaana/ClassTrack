package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.csv.CsvParser
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import java.time.LocalDate
import java.util.UUID

object FaTopicCodec {
    const val ORIGIN_FA_FEED = "FA_FEED"
    const val SERIES_FA_REPLACES = "fa_replaces"

    fun encode(title: String?, syllabus: String?): String? {
        val cleanTitle = title?.trim().orEmpty()
        val cleanSyllabus = syllabus?.trim().orEmpty()
        return when {
            cleanTitle.isNotEmpty() && cleanSyllabus.isNotEmpty() -> "$cleanTitle\n$cleanSyllabus"
            cleanTitle.isNotEmpty() -> cleanTitle
            cleanSyllabus.isNotEmpty() -> cleanSyllabus
            else -> null
        }
    }

    fun decode(topic: String?): Pair<String, String> {
        val raw = topic?.trim().orEmpty()
        if (raw.isEmpty()) return "" to ""
        val newlineIdx = raw.indexOf('\n')
        return if (newlineIdx == -1) {
            raw to ""
        } else {
            val title = raw.substring(0, newlineIdx).trim()
            val syllabus = raw.substring(newlineIdx + 1).trim()
            title to syllabus
        }
    }

    fun isFaEvent(event: TimetableEvent): Boolean {
        return event.originSource == ORIGIN_FA_FEED
    }

    fun isReplacingFa(event: TimetableEvent): Boolean {
        return isFaEvent(event) && event.seriesId == SERIES_FA_REPLACES
    }
}

data class FaFeedParseResult(
    val events: List<TimetableEvent>,
    val totalDataRows: Int,
    val errors: List<CsvParser.ParseError>,
    val limitError: String? = null
)

object FaFeedParser {

    fun isValidFaCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headers = buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val validHeaders = headers["date"] != null &&
            (headers["starttime"] ?: headers["start"]) != null &&
            (headers["endtime"] ?: headers["end"]) != null &&
            (headers["subject"] ?: headers["course"]) != null
        if (!validHeaders) return false
        val parsed = parse(csvContent = clean, programId = "", batchCode = null)
        return parsed.limitError == null
    }

    fun parse(
        csvContent: String,
        programId: String,
        batchCode: String?,
        feedLabel: String? = null,
        feedKey: String? = null,
        now: Long = System.currentTimeMillis()
    ): FaFeedParseResult {
        val events = mutableListOf<TimetableEvent>()
        val errors = mutableListOf<CsvParser.ParseError>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return FaFeedParseResult(events, 0, errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = buildHeaderMap(headerRow)

        val idIdx = headers["id"] ?: headers["faid"]
        val dateIdx = headers["date"]
        val startIdx = headers["starttime"] ?: headers["start"]
        val endIdx = headers["endtime"] ?: headers["end"]
        val subjectIdx = headers["subject"] ?: headers["course"]
        val titleIdx = headers["title"] ?: headers["topic"] ?: headers["name"]
        val syllabusIdx = headers["syllabus"] ?: headers["portions"] ?: headers["portion"] ?: headers["details"]
        val venueIdx = headers["venue"] ?: headers["room"] ?: headers["location"]
        val batchIdx = headers["batch"] ?: headers["batches"]
        val replacesIdx = headers["replaces"] ?: headers["replace"]
        val tagIdx = headers["tag"] ?: headers["category"]
        val kindIdx = headers["kind"] ?: headers["examkind"] ?: headers["assessmenttype"] ?: headers["examtype"]

        if (dateIdx == null || startIdx == null || endIdx == null || subjectIdx == null) {
            errors.add(
                CsvParser.ParseError(
                    lineNumber = 1,
                    row = headerRow.mapIndexed { i, s -> "col_$i" to s }.toMap(),
                    errorMessage = "Missing required FA columns (date, startTime, endTime, subject)."
                )
            )
            return FaFeedParseResult(events, 0, errors)
        }

        var dataRows = 0
        val parsedDates = mutableListOf<LocalDate>()
        val cleanLabel = feedLabel?.trim()?.takeIf { it.isNotEmpty() }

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
                        errorMessage = "Missing mandatory FA field."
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
                        errorMessage = "Invalid FA date '$rawDate'."
                    )
                )
                continue
            }
            parsedDates.add(localDate)

            val normStart = FeedTimetableParser.parseAndFormatTime(startTime)
            val normEnd = FeedTimetableParser.parseAndFormatTime(endTime)
            if (normStart == null || normEnd == null) {
                errors.add(
                    CsvParser.ParseError(
                        lineNumber = i + 1,
                        row = rowMap,
                        errorMessage = "Invalid FA time '$startTime'–'$endTime'."
                    )
                )
                continue
            }

            if (!FeedTimetableParser.matchesBatch(col(batchIdx), batchCode)) {
                continue
            }

            val parsedDate = localDate.toString()
            val rawId = col(idIdx)
            val title = col(titleIdx) ?: "Formative Assessment"
            val syllabus = col(syllabusIdx)
            val resolvedKind = col(kindIdx)?.trim()?.take(12)?.ifEmpty { null }
            val replaces = parseBooleanFlag(col(replacesIdx))
            val resolvedTag = EventTagHelper.resolveTag(
                subject = subject.trim(),
                topic = title,
                explicitTag = col(tagIdx)
            )?.wireName

            val slotKey = if (!rawId.isNullOrBlank()) {
                if (cleanLabel != null) "feed|$cleanLabel|fa|${rawId.trim()}" else "fa|${rawId.trim()}"
            } else {
                if (cleanLabel != null) "feed|$cleanLabel|fa|${subject.trim()}|$parsedDate|$normStart"
                else "fa|${subject.trim()}|$parsedDate|$normStart"
            }

            events.add(
                TimetableEvent(
                    id = UUID.randomUUID().toString(),
                    date = parsedDate,
                    startTime = normStart,
                    endTime = normEnd,
                    subject = subject.trim(),
                    topic = FaTopicCodec.encode(title, syllabus),
                    faculty = null,
                    venue = col(venueIdx),
                    seriesId = if (replaces) FaTopicCodec.SERIES_FA_REPLACES else null,
                    slotKey = slotKey,
                    color = null,
                    eventType = EventType.EXAM,
                    originSource = FaTopicCodec.ORIGIN_FA_FEED,
                    packageTag = programId,
                    isEdited = false,
                    isCancelled = false,
                    tag = resolvedTag,
                    feedKey = feedKey,
                    examKind = resolvedKind,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        val limitError = FeedValidationLimits.validateBounds(parsedDates, events.size)
        if (limitError != null) {
            return FaFeedParseResult(
                events = emptyList(),
                totalDataRows = dataRows,
                errors = errors + CsvParser.ParseError(1, emptyMap(), limitError),
                limitError = limitError
            )
        }

        return FaFeedParseResult(
            events = events,
            totalDataRows = dataRows,
            errors = errors
        )
    }

    private fun buildHeaderMap(headerRow: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, name ->
            val key = name.lowercase().replace(" ", "").replace("_", "").replace("-", "")
            map[key] = index
        }
        return map
    }

    private fun parseBooleanFlag(raw: String?): Boolean {
        return when (raw?.trim()?.lowercase()) {
            "yes", "true", "1", "y" -> true
            else -> false
        }
    }
}

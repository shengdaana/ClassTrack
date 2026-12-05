package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.csv.CsvParser
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

object RotationExpander {

    private val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")
    private val DEFAULT_DAYS = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY
    )

    fun isValidRotationCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headers = FeedTimetableParser.buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasId = headers["id"] != null
        val hasStartDate = headers["startdate"] != null
        val hasEndDate = headers["enddate"] != null
        val hasBatch = (headers["batch"] ?: headers["batches"]) != null
        val hasDepartment = (headers["department"] ?: headers["dept"] ?: headers["subject"]) != null
        val hasStartTime = (headers["starttime"] ?: headers["start"]) != null
        val hasEndTime = (headers["endtime"] ?: headers["end"]) != null
        if (!hasId || !hasStartDate || !hasEndDate || !hasBatch || !hasDepartment || !hasStartTime || !hasEndTime) {
            return false
        }
        val parsed = parse(csvContent = clean, programId = "", batchCode = null)
        return parsed.limitError == null &&
            !(parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty())
    }

    fun formatPostingSubject(department: String): String {
        val clean = department.trim()
        return if (clean.endsWith("Posting", ignoreCase = true)) {
            clean
        } else {
            "$clean Posting"
        }
    }

    fun parse(
        csvContent: String,
        programId: String,
        batchCode: String?,
        originSource: String = FeedTimetableParser.ORIGIN_FEED_TIMETABLE,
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
            return FeedTimetableParseResult(events, 0, errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = FeedTimetableParser.buildHeaderMap(headerRow)

        val idIdx = headers["id"]
        val startDateIdx = headers["startdate"]
        val endDateIdx = headers["enddate"]
        val batchIdx = headers["batch"] ?: headers["batches"]
        val departmentIdx = headers["department"] ?: headers["dept"] ?: headers["subject"]
        val startTimeIdx = headers["starttime"] ?: headers["start"]
        val endTimeIdx = headers["endtime"] ?: headers["end"]

        val daysIdx = headers["days"] ?: headers["weekday"] ?: headers["weekdays"]
        val topicIdx = headers["topic"]
        val facultyIdx = headers["faculty"] ?: headers["teacher"] ?: headers["professor"]
        val venueIdx = headers["venue"] ?: headers["room"] ?: headers["location"]
        val colorIdx = headers["color"] ?: headers["colour"] ?: headers["hex"]
        val tagIdx = headers["tag"] ?: headers["category"]

        if (idIdx == null || startDateIdx == null || endDateIdx == null ||
            batchIdx == null || departmentIdx == null || startTimeIdx == null || endTimeIdx == null
        ) {
            errors.add(
                CsvParser.ParseError(
                    lineNumber = 1,
                    row = headerRow.mapIndexed { i, s -> "col_$i" to s }.toMap(),
                    errorMessage = "Missing required rotation columns (id, startDate, endDate, batch, department, startTime, endTime)."
                )
            )
            return FeedTimetableParseResult(events, 0, errors)
        }

        var dataRows = 0
        val allDatesSeen = mutableListOf<LocalDate>()

        for (i in 1 until rawLines.size) {
            val cols = ManifestParser.parseCsvLine(rawLines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue
            dataRows++

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val rawId = col(idIdx)
            val rawStartDate = col(startDateIdx)
            val rawEndDate = col(endDateIdx)
            val rowBatch = col(batchIdx)
            val department = col(departmentIdx)
            val rawStartTime = col(startTimeIdx)
            val rawEndTime = col(endTimeIdx)
            val rowMap = headerRow.mapIndexed { idx, h -> h to (cols.getOrNull(idx) ?: "") }.toMap()

            if (rawId.isNullOrBlank() || rawStartDate.isNullOrBlank() || rawEndDate.isNullOrBlank() ||
                department.isNullOrBlank() || rawStartTime.isNullOrBlank() || rawEndTime.isNullOrBlank()
            ) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Missing mandatory rotation field."))
                continue
            }

            val startDate = parseDate(rawStartDate)
            val endDate = parseDate(rawEndDate)
            if (startDate == null || endDate == null) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Invalid startDate/endDate (expected YYYY-MM-DD)."))
                continue
            }
            if (endDate.isBefore(startDate)) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "endDate '$rawEndDate' is before startDate '$rawStartDate'."))
                continue
            }
            val rowSpan = ChronoUnit.DAYS.between(startDate, endDate)
            if (rowSpan > FeedValidationLimits.MAX_SPAN_DAYS) {
                val msg = "Rotation '$rawId' spans $rowSpan days (maximum allowed is ${FeedValidationLimits.MAX_SPAN_DAYS} days)."
                return FeedTimetableParseResult(
                    events = emptyList(),
                    totalDataRows = dataRows,
                    errors = errors + CsvParser.ParseError(i + 1, rowMap, msg),
                    limitError = msg
                )
            }

            val normStart = FeedTimetableParser.parseAndFormatTime(rawStartTime)
            val normEnd = FeedTimetableParser.parseAndFormatTime(rawEndTime)
            if (normStart == null || normEnd == null) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Invalid startTime/endTime (expected HH:mm)."))
                continue
            }

            val activeDays = col(daysIdx)?.let { PatternExpander.parseWeekdays(it) }?.takeIf { it.isNotEmpty() }
                ?: DEFAULT_DAYS

            allDatesSeen.add(startDate)
            allDatesSeen.add(endDate)

            if (!FeedTimetableParser.matchesBatch(rowBatch, batchCode)) {
                continue
            }

            val subject = formatPostingSubject(department)
            val seriesId = "posting|$subject"
            val topic = col(topicIdx)
            val faculty = col(facultyIdx)
            val venue = col(venueIdx)
            val rawColor = col(colorIdx)
            val validatedColor = if (rawColor != null && HEX_COLOR_REGEX.matches(rawColor)) rawColor.uppercase() else null
            val resolvedTag = EventTagHelper.resolveTag(
                subject = subject,
                topic = topic,
                explicitTag = col(tagIdx)
            )?.wireName

            var cursor: LocalDate = startDate
            while (!cursor.isAfter(endDate)) {
                if (cursor.dayOfWeek in activeDays) {
                    val dateIso = cursor.toString()
                    val generatedId = "$rawId|$dateIso"
                    val slotKey = FeedTimetableParser.buildSlotKey(
                        id = generatedId,
                        seriesId = seriesId,
                        date = dateIso,
                        startTime = normStart,
                        subject = subject,
                        feedLabel = feedLabel
                    )
                    events.add(
                        TimetableEvent(
                            id = UUID.randomUUID().toString(),
                            date = dateIso,
                            startTime = normStart,
                            endTime = normEnd,
                            subject = subject,
                            topic = topic,
                            faculty = faculty,
                            venue = venue,
                            seriesId = seriesId,
                            slotKey = slotKey,
                            color = validatedColor,
                            eventType = EventType.PRACTICAL,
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
                    if (events.size > FeedValidationLimits.MAX_EXPANDED_EVENTS) {
                        val msg = "Rotation feed expands beyond ${FeedValidationLimits.MAX_EXPANDED_EVENTS} events."
                        return FeedTimetableParseResult(
                            events = emptyList(),
                            totalDataRows = dataRows,
                            errors = errors + CsvParser.ParseError(i + 1, rowMap, msg),
                            limitError = msg
                        )
                    }
                }
                cursor = cursor.plusDays(1)
            }
        }

        val limitError = FeedValidationLimits.validateBounds(allDatesSeen, events.size)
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

    private fun parseDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return try {
            LocalDate.parse(raw.trim())
        } catch (_: Exception) {
            null
        }
    }
}

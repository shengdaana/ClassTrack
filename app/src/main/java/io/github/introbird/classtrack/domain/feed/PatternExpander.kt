package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.csv.CsvParser
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

object PatternExpander {

    private val HEX_COLOR_REGEX = Regex("^#[0-9a-fA-F]{6}$")
    private val TOKEN_SPLIT_REGEX = Regex("[|;,]+")

    fun isValidPatternCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false
        val headers = FeedTimetableParser.buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasId = headers["id"] != null
        val hasWeekday = (headers["weekday"] ?: headers["weekdays"] ?: headers["day"] ?: headers["days"]) != null
        val hasStart = (headers["starttime"] ?: headers["start"]) != null
        val hasEnd = (headers["endtime"] ?: headers["end"]) != null
        val hasSubject = (headers["subject"] ?: headers["course"] ?: headers["title"]) != null
        val hasStartDate = headers["startdate"] != null
        val hasEndDate = headers["enddate"] != null
        if (!hasId || !hasWeekday || !hasStart || !hasEnd || !hasSubject || !hasStartDate || !hasEndDate) {
            return false
        }
        val parsed = parse(csvContent = clean, programId = "", batchCode = null)
        return parsed.limitError == null &&
            !(parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty())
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
        val weekdayIdx = headers["weekday"] ?: headers["weekdays"] ?: headers["day"] ?: headers["days"]
        val startIdx = headers["starttime"] ?: headers["start"]
        val endIdx = headers["endtime"] ?: headers["end"]
        val subjectIdx = headers["subject"] ?: headers["course"] ?: headers["title"]
        val startDateIdx = headers["startdate"]
        val endDateIdx = headers["enddate"]

        val topicIdx = headers["topic"]
        val facultyIdx = headers["faculty"] ?: headers["teacher"] ?: headers["professor"]
        val venueIdx = headers["venue"] ?: headers["room"] ?: headers["location"]
        val typeIdx = headers["eventtype"] ?: headers["type"]
        val seriesIdx = headers["seriesid"] ?: headers["series"]
        val colorIdx = headers["color"] ?: headers["colour"] ?: headers["hex"]
        val batchIdx = headers["batch"] ?: headers["batches"]
        val everyNWeeksIdx = headers["everynweeks"] ?: headers["intervalweeks"] ?: headers["weeksinterval"]
        val weeksOnIdx = headers["weekson"] ?: headers["activeweeks"]
        val skipDatesIdx = headers["skipdates"] ?: headers["skip"] ?: headers["excludedates"]
        val tagIdx = headers["tag"] ?: headers["category"]

        if (idIdx == null || weekdayIdx == null || startIdx == null || endIdx == null ||
            subjectIdx == null || startDateIdx == null || endDateIdx == null
        ) {
            errors.add(
                CsvParser.ParseError(
                    lineNumber = 1,
                    row = headerRow.mapIndexed { i, s -> "col_$i" to s }.toMap(),
                    errorMessage = "Missing required pattern columns (id, weekday, startTime, endTime, subject, startDate, endDate)."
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
            val rawWeekdays = col(weekdayIdx)
            val rawStart = col(startIdx)
            val rawEnd = col(endIdx)
            val subject = col(subjectIdx)
            val rawStartDate = col(startDateIdx)
            val rawEndDate = col(endDateIdx)
            val rowMap = headerRow.mapIndexed { idx, h -> h to (cols.getOrNull(idx) ?: "") }.toMap()

            if (rawId.isNullOrBlank() || rawWeekdays.isNullOrBlank() || rawStart.isNullOrBlank() ||
                rawEnd.isNullOrBlank() || subject.isNullOrBlank() || rawStartDate.isNullOrBlank() || rawEndDate.isNullOrBlank()
            ) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Missing mandatory pattern field."))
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
            val rowSpanDays = ChronoUnit.DAYS.between(startDate, endDate)
            if (rowSpanDays > FeedValidationLimits.MAX_SPAN_DAYS) {
                val msg = "Pattern '$rawId' spans $rowSpanDays days (maximum allowed is ${FeedValidationLimits.MAX_SPAN_DAYS} days)."
                return FeedTimetableParseResult(
                    events = emptyList(),
                    totalDataRows = dataRows,
                    errors = errors + CsvParser.ParseError(i + 1, rowMap, msg),
                    limitError = msg
                )
            }

            val weekdays = parseWeekdays(rawWeekdays)
            if (weekdays.isEmpty()) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Invalid weekday '$rawWeekdays' (expected MON..SUN)."))
                continue
            }

            val normStart = FeedTimetableParser.parseAndFormatTime(rawStart)
            val normEnd = FeedTimetableParser.parseAndFormatTime(rawEnd)
            if (normStart == null || normEnd == null) {
                errors.add(CsvParser.ParseError(i + 1, rowMap, "Invalid startTime/endTime (expected HH:mm)."))
                continue
            }

            val everyNWeeks = col(everyNWeeksIdx)?.toIntOrNull()?.takeIf { it >= 1 } ?: 1
            val weeksOn = col(weeksOnIdx)?.toIntOrNull()?.takeIf { it >= 1 } ?: 1
            val skipDates = parseSkipDates(col(skipDatesIdx))

            allDatesSeen.add(startDate)
            allDatesSeen.add(endDate)

            if (!FeedTimetableParser.matchesBatch(col(batchIdx), batchCode)) {
                continue
            }

            val topic = col(topicIdx)
            val faculty = col(facultyIdx)
            val venue = col(venueIdx)
            val eventType = FeedTimetableParser.parseEventType(col(typeIdx))
            val seriesId = col(seriesIdx) ?: "pattern|$rawId"
            val rawColor = col(colorIdx)
            val validatedColor = if (rawColor != null && HEX_COLOR_REGEX.matches(rawColor)) rawColor.uppercase() else null
            val resolvedTag = EventTagHelper.resolveTag(
                subject = subject,
                topic = topic,
                explicitTag = col(tagIdx)
            )?.wireName

            val week0Monday = startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            var cursor: LocalDate = startDate
            while (!cursor.isAfter(endDate)) {
                val dateIso = cursor.toString()
                if (cursor.dayOfWeek in weekdays && dateIso !in skipDates) {
                    val weekStart = cursor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val weekIndex = ChronoUnit.WEEKS.between(week0Monday, weekStart).coerceAtLeast(0L)
                    if ((weekIndex % everyNWeeks) < weeksOn) {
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
                                eventType = eventType,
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
                            val msg = "Pattern feed expands beyond ${FeedValidationLimits.MAX_EXPANDED_EVENTS} events."
                            return FeedTimetableParseResult(
                                events = emptyList(),
                                totalDataRows = dataRows,
                                errors = errors + CsvParser.ParseError(i + 1, rowMap, msg),
                                limitError = msg
                            )
                        }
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

    fun parseWeekdays(raw: String?): Set<DayOfWeek> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(TOKEN_SPLIT_REGEX)
            .asSequence()
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .mapNotNull { token ->
                when (token) {
                    "MON", "MONDAY" -> DayOfWeek.MONDAY
                    "TUE", "TUES", "TUESDAY" -> DayOfWeek.TUESDAY
                    "WED", "WEDNESDAY" -> DayOfWeek.WEDNESDAY
                    "THU", "THUR", "THURS", "THURSDAY" -> DayOfWeek.THURSDAY
                    "FRI", "FRIDAY" -> DayOfWeek.FRIDAY
                    "SAT", "SATURDAY" -> DayOfWeek.SATURDAY
                    "SUN", "SUNDAY" -> DayOfWeek.SUNDAY
                    else -> null
                }
            }
            .toSet()
    }

    private fun parseSkipDates(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(TOKEN_SPLIT_REGEX)
            .asSequence()
            .mapNotNull { parseDate(it)?.toString() }
            .toSet()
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

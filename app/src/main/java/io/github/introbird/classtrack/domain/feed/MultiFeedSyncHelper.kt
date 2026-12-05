package io.github.introbird.classtrack.domain.feed

object MultiFeedSyncHelper {

    fun validateHeaderForKind(kind: FeedKind, csvContent: String): String? {
        if (csvContent.isBlank()) return "Downloaded file is empty."
        val clean = ManifestParser.stripBom(csvContent)
        val firstLine = clean.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?: return "Downloaded file is empty."
        val headers = FeedTimetableParser.buildHeaderMap(ManifestParser.parseCsvLine(firstLine))
        return when (kind) {
            FeedKind.TIMETABLE -> {
                val ok = headers["date"] != null &&
                    (headers["starttime"] ?: headers["start"]) != null &&
                    (headers["endtime"] ?: headers["end"]) != null &&
                    (headers["subject"] ?: headers["course"] ?: headers["title"]) != null
                if (!ok) "Invalid timetable CSV format." else null
            }
            FeedKind.PATTERN -> {
                val ok = headers["id"] != null &&
                    (headers["weekday"] ?: headers["weekdays"] ?: headers["day"] ?: headers["days"]) != null &&
                    (headers["starttime"] ?: headers["start"]) != null &&
                    (headers["endtime"] ?: headers["end"]) != null &&
                    (headers["subject"] ?: headers["course"] ?: headers["title"]) != null &&
                    headers["startdate"] != null &&
                    headers["enddate"] != null
                if (!ok) "Invalid pattern CSV format." else null
            }
            FeedKind.ROTATION -> {
                val ok = headers["id"] != null &&
                    headers["startdate"] != null &&
                    headers["enddate"] != null &&
                    (headers["batch"] ?: headers["batches"]) != null &&
                    (headers["department"] ?: headers["dept"] ?: headers["subject"]) != null &&
                    (headers["starttime"] ?: headers["start"]) != null &&
                    (headers["endtime"] ?: headers["end"]) != null
                if (!ok) "Invalid rotation CSV format." else null
            }
            FeedKind.CHANGES -> {
                val ok = headers["id"] != null &&
                    headers["date"] != null &&
                    (headers["starttime"] ?: headers["start"]) != null &&
                    (headers["endtime"] ?: headers["end"]) != null &&
                    (headers["action"] ?: headers["changeaction"] ?: headers["mode"]) != null
                if (!ok) "Invalid changes CSV format." else null
            }
            FeedKind.FA -> {
                val ok = headers["date"] != null &&
                    (headers["starttime"] ?: headers["start"]) != null &&
                    (headers["endtime"] ?: headers["end"]) != null &&
                    (headers["subject"] ?: headers["course"]) != null
                if (!ok) "Invalid FA CSV format." else null
            }
            FeedKind.NOCLASS -> {
                val ok = (headers["startdate"] ?: headers["start"] ?: headers["date"]) != null &&
                    (headers["title"] ?: headers["name"] ?: headers["holidayname"]) != null
                if (!ok) "Invalid no-class CSV format." else null
            }
            FeedKind.ANNOUNCEMENT -> {
                val ok = headers["id"] != null &&
                    headers["date"] != null &&
                    headers["title"] != null &&
                    (headers["body"] ?: headers["message"] ?: headers["content"]) != null
                if (!ok) "Invalid announcement CSV format." else null
            }
            FeedKind.ASSIGNMENT -> {
                val ok = headers["id"] != null &&
                    (headers["subject"] ?: headers["course"]) != null &&
                    (headers["classdate"] ?: headers["date"]) != null &&
                    (headers["text"] ?: headers["task"] ?: headers["description"]) != null
                if (!ok) "Invalid assignment CSV format." else null
            }
        }
    }

    fun validateCsvForKind(kind: FeedKind, csvContent: String): String? {
        validateHeaderForKind(kind, csvContent)?.let { return it }
        return when (kind) {
            FeedKind.TIMETABLE -> FeedTimetableParser.parse(csvContent = csvContent, programId = "", batchCode = null).limitError
            FeedKind.PATTERN -> PatternExpander.parse(csvContent = csvContent, programId = "", batchCode = null).limitError
            FeedKind.ROTATION -> RotationExpander.parse(csvContent = csvContent, programId = "", batchCode = null).limitError
            FeedKind.CHANGES -> ChangesFeedParser.parse(csvContent = csvContent, programId = "", feedKey = "validate").limitError
            FeedKind.FA -> FaFeedParser.parse(csvContent = csvContent, programId = "", batchCode = null).limitError
            FeedKind.NOCLASS -> NoClassFeedParser.parse(csvContent).limitError
            FeedKind.ANNOUNCEMENT -> AnnouncementFeedParser.parse(csvContent = csvContent, batchCode = null).limitError
            FeedKind.ASSIGNMENT -> AssignmentFeedParser.parse(csvContent = csvContent, batchCode = null).limitError
        }
    }

    fun parseScheduleEntry(
        entry: ManifestFeedEntry,
        rawCsv: String,
        programId: String,
        batchCode: String?,
        now: Long
    ): FeedTimetableParseResult {
        return when (entry.kind) {
            FeedKind.PATTERN -> PatternExpander.parse(
                csvContent = rawCsv,
                programId = programId,
                batchCode = batchCode,
                feedLabel = entry.cleanLabel,
                feedKey = entry.feedKey,
                now = now
            )
            FeedKind.ROTATION -> RotationExpander.parse(
                csvContent = rawCsv,
                programId = programId,
                batchCode = batchCode,
                feedLabel = entry.cleanLabel,
                feedKey = entry.feedKey,
                now = now
            )
            else -> FeedTimetableParser.parse(
                csvContent = rawCsv,
                programId = programId,
                batchCode = batchCode,
                feedLabel = entry.cleanLabel,
                feedKey = entry.feedKey,
                now = now
            )
        }
    }

    fun isScheduleKind(kind: FeedKind): Boolean {
        return kind == FeedKind.TIMETABLE || kind == FeedKind.PATTERN || kind == FeedKind.ROTATION
    }

    fun kindFromFeedKey(feedKey: String): FeedKind? {
        val wire = feedKey.substringBefore('|').trim()
        return FeedKind.fromWireName(wire)
    }
}

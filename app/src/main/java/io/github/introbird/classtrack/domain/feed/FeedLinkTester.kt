package io.github.introbird.classtrack.domain.feed

enum class CsvDetectedType(val displayLabel: String) {
    MANIFEST("Manifest"),
    BATCH("Batches"),
    TIMETABLE("Timetable"),
    PATTERN("Pattern"),
    ROTATION("Rotation"),
    CHANGES("Schedule changes"),
    FA("Assessments (FA)"),
    NOCLASS("No-class days"),
    ANNOUNCEMENT("Announcements"),
    ASSIGNMENT("Assignments"),
    UNKNOWN("Unknown");

    fun toFeedKindOrNull(): FeedKind? = when (this) {
        TIMETABLE -> FeedKind.TIMETABLE
        PATTERN -> FeedKind.PATTERN
        ROTATION -> FeedKind.ROTATION
        CHANGES -> FeedKind.CHANGES
        FA -> FeedKind.FA
        NOCLASS -> FeedKind.NOCLASS
        ANNOUNCEMENT -> FeedKind.ANNOUNCEMENT
        ASSIGNMENT -> FeedKind.ASSIGNMENT
        MANIFEST, BATCH, UNKNOWN -> null
    }
}

data class CsvInspectionSummary(
    val detectedType: CsvDetectedType,
    val dataRowCount: Int,
    val expandedCount: Int,
    val warnings: List<String> = emptyList(),
    val error: String? = null,
    val summaryText: String = ""
)

data class FeedLinkTestReport(
    val url: String,
    val normalizedUrl: String,
    val hostOnly: String,
    val httpStatus: Int? = null,
    val redirectCount: Int = 0,
    val bytesDownloaded: Int = 0,
    val isSuccess: Boolean,
    val detectedType: CsvDetectedType = CsvDetectedType.UNKNOWN,
    val dataRowCount: Int = 0,
    val expandedCount: Int = 0,
    val summaryText: String = "",
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null
)

object FeedLinkTester {

    private val GOOGLE_SHEET_ID_REGEX = Regex("""https://docs\.google\.com/spreadsheets/d/([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val GOOGLE_GID_REGEX = Regex("""[?#&]gid=(\d+)""")

    fun normalizeSheetUrlIfPossible(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return trimmed
        val idMatch = GOOGLE_SHEET_ID_REGEX.find(trimmed) ?: return trimmed
        if (trimmed.contains("/export", ignoreCase = true) || trimmed.contains("output=csv", ignoreCase = true)) {
            return trimmed
        }
        val docId = idMatch.groupValues[1]
        val gidMatch = GOOGLE_GID_REGEX.find(trimmed)
        val gidPart = if (gidMatch != null) "&gid=${gidMatch.groupValues[1]}" else ""
        return "https://docs.google.com/spreadsheets/d/$docId/export?format=csv$gidPart"
    }

    fun isGoogleSheetsHtmlViewUrl(rawUrl: String): Boolean {
        val clean = rawUrl.trim().lowercase()
        return clean.contains("docs.google.com/spreadsheets/d/") &&
            !clean.contains("/export") &&
            !clean.contains("output=csv")
    }

    fun detectType(csvContent: String, fileNameHint: String? = null): CsvDetectedType {
        val clean = ManifestParser.stripBom(csvContent)
        val lines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (lines.isEmpty()) return CsvDetectedType.UNKNOWN

        val firstCols = ManifestParser.parseCsvLine(lines[0])
        val headers = FeedTimetableParser.buildHeaderMap(firstCols)

        // Manifest detection (explicit header or recognizable manifest row types)
        val firstCell = firstCols.firstOrNull()?.trim()?.lowercase().orEmpty()
        val manifestHeaderNames = setOf("type", "row_type", "kind", "record_type")
        val manifestRowTypes = setOf(
            "program", "batch", "timetable", "pattern", "patterns",
            "rotation", "rotations", "posting", "postings", "changes", "change",
            "fa", "noclass", "no_class", "no-class", "announcement", "announcements",
            "assignment", "assignments"
        )
        if ((firstCell in manifestHeaderNames && firstCols.size >= 4 && headers["subject"] == null && headers["date"] == null) ||
            (firstCell in manifestRowTypes && firstCols.size >= 3 && headers["date"] == null && headers["subject"] == null)
        ) {
            // Distinguish standalone manifest from batch CSV
            if (lines.size == 1 && firstCell in manifestHeaderNames) return CsvDetectedType.MANIFEST
            val sampleLines = lines.take(10)
            val looksManifest = sampleLines.any { line ->
                val t = ManifestParser.parseCsvLine(line).firstOrNull()?.trim()?.lowercase().orEmpty()
                t in manifestRowTypes
            }
            if (looksManifest) return CsvDetectedType.MANIFEST
        }

        // Batch CSV detection
        val hasBatchCode = (headers["code"] ?: headers["batchcode"] ?: headers["batch"]) != null
        val hasRollCols = headers["rollfrom"] != null || headers["rollto"] != null || headers["letter"] != null
        if (hasBatchCode && hasRollCols && headers["subject"] == null && headers["date"] == null && headers["startdate"] == null) {
            return CsvDetectedType.BATCH
        }

        // Specific feed types (more specific column sets before general timetable)
        if (headers["id"] != null &&
            (headers["weekday"] ?: headers["weekdays"] ?: headers["day"] ?: headers["days"]) != null &&
            (headers["starttime"] ?: headers["start"]) != null &&
            (headers["endtime"] ?: headers["end"]) != null &&
            (headers["subject"] ?: headers["course"] ?: headers["title"]) != null &&
            headers["startdate"] != null &&
            headers["enddate"] != null
        ) {
            return CsvDetectedType.PATTERN
        }

        if (headers["id"] != null &&
            headers["startdate"] != null &&
            headers["enddate"] != null &&
            (headers["batch"] ?: headers["batches"]) != null &&
            (headers["department"] ?: headers["dept"]) != null &&
            (headers["starttime"] ?: headers["start"]) != null &&
            (headers["endtime"] ?: headers["end"]) != null
        ) {
            return CsvDetectedType.ROTATION
        }

        if (headers["id"] != null &&
            headers["date"] != null &&
            (headers["starttime"] ?: headers["start"]) != null &&
            (headers["endtime"] ?: headers["end"]) != null &&
            (headers["action"] ?: headers["changeaction"] ?: headers["mode"]) != null
        ) {
            return CsvDetectedType.CHANGES
        }

        if (headers["id"] != null &&
            headers["date"] != null &&
            headers["title"] != null &&
            (headers["body"] ?: headers["message"] ?: headers["content"]) != null
        ) {
            return CsvDetectedType.ANNOUNCEMENT
        }

        if (headers["id"] != null &&
            (headers["subject"] ?: headers["course"]) != null &&
            (headers["classdate"] ?: headers["date"]) != null &&
            (headers["text"] ?: headers["task"] ?: headers["description"]) != null
        ) {
            return CsvDetectedType.ASSIGNMENT
        }

        if ((headers["startdate"] ?: headers["start"] ?: headers["date"]) != null &&
            (headers["title"] ?: headers["name"] ?: headers["holidayname"]) != null &&
            (headers["subject"] ?: headers["course"]) == null &&
            (headers["starttime"] ?: headers["start"]) == null
        ) {
            return CsvDetectedType.NOCLASS
        }

        val hasDate = headers["date"] != null
        val hasStart = (headers["starttime"] ?: headers["start"]) != null
        val hasEnd = (headers["endtime"] ?: headers["end"]) != null
        val hasSubject = (headers["subject"] ?: headers["course"] ?: headers["title"]) != null
        if (hasDate && hasStart && hasEnd && hasSubject) {
            val isFaByCols = headers["replaces"] != null ||
                headers["syllabus"] != null ||
                headers["portions"] != null ||
                fileNameHint?.contains("fa", ignoreCase = true) == true &&
                headers["teacher"] == null &&
                headers["faculty"] == null
            return if (isFaByCols) CsvDetectedType.FA else CsvDetectedType.TIMETABLE
        }

        // Legacy export format check
        if ((headers["date"] != null || headers["day"] != null) && hasSubject) {
            return CsvDetectedType.TIMETABLE
        }

        return CsvDetectedType.UNKNOWN
    }

    fun inspectCsvContent(
        csvContent: String,
        forcedType: CsvDetectedType? = null,
        fileNameHint: String? = null
    ): CsvInspectionSummary {
        if (csvContent.toByteArray(Charsets.UTF_8).size > FeedConfig.MAX_DOWNLOAD_BYTES) {
            return CsvInspectionSummary(
                detectedType = forcedType ?: CsvDetectedType.UNKNOWN,
                dataRowCount = 0,
                expandedCount = 0,
                error = "File exceeds the 2 MB limit."
            )
        }
        val detected = forcedType ?: detectType(csvContent, fileNameHint)
        return when (detected) {
            CsvDetectedType.MANIFEST -> {
                val parsed = ManifestParser.parse(csvContent)
                val rows = parsed.programs.size + parsed.batches.size + parsed.feeds.size
                val error = if (rows == 0 && parsed.errors.isNotEmpty()) {
                    parsed.errors.first()
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.MANIFEST,
                    dataRowCount = rows,
                    expandedCount = parsed.feeds.size,
                    warnings = (parsed.warnings + parsed.errors).distinct().take(5),
                    error = error,
                    summaryText = "${parsed.programs.size} programs · ${parsed.batches.size} batches · ${parsed.feeds.size} feeds"
                )
            }

            CsvDetectedType.BATCH -> {
                val parsed = OfflineCsvBatchImporter.parseBatchCsv(csvContent)
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.BATCH,
                    dataRowCount = parsed.batches.size,
                    expandedCount = parsed.batches.size,
                    warnings = parsed.errors.take(5),
                    error = if (parsed.batches.isEmpty()) parsed.errors.firstOrNull() ?: "No valid batch rows found." else null,
                    summaryText = "${parsed.batches.size} batches parsed"
                )
            }

            CsvDetectedType.TIMETABLE -> {
                val parsed = FeedTimetableParser.parse(csvContent, programId = "", batchCode = null)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first().errorMessage
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.TIMETABLE,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.events.size,
                    warnings = parsed.errors.take(5).map { "Row ${it.lineNumber}: ${it.errorMessage}" },
                    error = err,
                    summaryText = "${parsed.events.size} events from ${parsed.totalDataRows} rows"
                )
            }

            CsvDetectedType.PATTERN -> {
                val parsed = PatternExpander.parse(csvContent, programId = "", batchCode = null)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first().errorMessage
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.PATTERN,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.events.size,
                    warnings = parsed.errors.take(5).map { "Row ${it.lineNumber}: ${it.errorMessage}" },
                    error = err,
                    summaryText = "Expands to ${parsed.events.size} classes from ${parsed.totalDataRows} patterns"
                )
            }

            CsvDetectedType.ROTATION -> {
                val parsed = RotationExpander.parse(csvContent, programId = "", batchCode = null)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first().errorMessage
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.ROTATION,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.events.size,
                    warnings = parsed.errors.take(5).map { "Row ${it.lineNumber}: ${it.errorMessage}" },
                    error = err,
                    summaryText = "Expands to ${parsed.events.size} sessions from ${parsed.totalDataRows} rotations"
                )
            }

            CsvDetectedType.CHANGES -> {
                val parsed = ChangesFeedParser.parse(csvContent, programId = "", feedKey = "offline|changes")
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.changes.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first()
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.CHANGES,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.changes.size,
                    warnings = parsed.errors.take(5),
                    error = err,
                    summaryText = "${parsed.changes.size} schedule changes"
                )
            }

            CsvDetectedType.FA -> {
                val parsed = FaFeedParser.parse(csvContent, programId = "", batchCode = null)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.events.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first().errorMessage
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.FA,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.events.size,
                    warnings = parsed.errors.take(5).map { "Row ${it.lineNumber}: ${it.errorMessage}" },
                    error = err,
                    summaryText = "${parsed.events.size} assessments"
                )
            }

            CsvDetectedType.NOCLASS -> {
                val parsed = NoClassFeedParser.parse(csvContent)
                val err = parsed.limitError ?: if (parsed.holidays.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first()
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.NOCLASS,
                    dataRowCount = parsed.entries.size,
                    expandedCount = parsed.holidays.size,
                    warnings = parsed.errors.take(5),
                    error = err,
                    summaryText = "${parsed.holidays.size} no-class days"
                )
            }

            CsvDetectedType.ANNOUNCEMENT -> {
                val parsed = AnnouncementFeedParser.parse(csvContent)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.announcements.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first()
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.ANNOUNCEMENT,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.announcements.size,
                    warnings = parsed.errors.take(5),
                    error = err,
                    summaryText = "${parsed.announcements.size} announcements"
                )
            }

            CsvDetectedType.ASSIGNMENT -> {
                val parsed = AssignmentFeedParser.parse(csvContent)
                val err = parsed.limitError ?: if (parsed.totalDataRows > 0 && parsed.entries.isEmpty() && parsed.errors.isNotEmpty()) {
                    parsed.errors.first()
                } else {
                    null
                }
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.ASSIGNMENT,
                    dataRowCount = parsed.totalDataRows,
                    expandedCount = parsed.entries.size,
                    warnings = parsed.errors.take(5),
                    error = err,
                    summaryText = "${parsed.entries.size} assignments"
                )
            }

            CsvDetectedType.UNKNOWN -> {
                CsvInspectionSummary(
                    detectedType = CsvDetectedType.UNKNOWN,
                    dataRowCount = 0,
                    expandedCount = 0,
                    error = "Could not recognize CSV columns. Pick a type manually or check headers."
                )
            }
        }
    }

    fun testRemoteUrl(
        rawUrl: String,
        downloader: FeedDownloader = FeedDownloader()
    ): FeedLinkTestReport {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return FeedLinkTestReport(
                url = trimmed,
                normalizedUrl = trimmed,
                hostOnly = "",
                isSuccess = false,
                errorMessage = "Paste an HTTPS link to test."
            )
        }
        val normalized = normalizeSheetUrlIfPossible(trimmed)
        val host = FeedDownloader.extractHostOnly(normalized)

        var inspection: CsvInspectionSummary? = null
        val result = downloader.downloadAndCheck(normalized) { content ->
            val summary = inspectCsvContent(content)
            inspection = summary
            summary.error
        }

        return when (result) {
            is FeedDownloadResult.Success -> {
                val sum = inspection ?: inspectCsvContent(result.content)
                FeedLinkTestReport(
                    url = trimmed,
                    normalizedUrl = normalized,
                    hostOnly = result.metadata.hostOnly.ifBlank { host },
                    httpStatus = result.metadata.httpStatus,
                    redirectCount = result.metadata.redirectCount,
                    bytesDownloaded = result.metadata.bytesDownloaded,
                    isSuccess = true,
                    detectedType = sum.detectedType,
                    dataRowCount = sum.dataRowCount,
                    expandedCount = sum.expandedCount,
                    summaryText = sum.summaryText,
                    warnings = sum.warnings
                )
            }

            is FeedDownloadResult.Failure -> {
                val sum = inspection
                val extraHint = if (isGoogleSheetsHtmlViewUrl(trimmed) && result.reason.contains("web page", ignoreCase = true)) {
                    " Make sure the sheet is shared as 'Anyone with the link can view' and ends in /export?format=csv."
                } else {
                    ""
                }
                FeedLinkTestReport(
                    url = trimmed,
                    normalizedUrl = normalized,
                    hostOnly = result.metadata.hostOnly.ifBlank { host },
                    httpStatus = result.metadata.httpStatus,
                    redirectCount = result.metadata.redirectCount,
                    bytesDownloaded = result.metadata.bytesDownloaded,
                    isSuccess = false,
                    detectedType = sum?.detectedType ?: CsvDetectedType.UNKNOWN,
                    dataRowCount = sum?.dataRowCount ?: 0,
                    expandedCount = sum?.expandedCount ?: 0,
                    summaryText = sum?.summaryText.orEmpty(),
                    warnings = sum?.warnings.orEmpty(),
                    errorMessage = result.reason + extraHint
                )
            }
        }
    }
}

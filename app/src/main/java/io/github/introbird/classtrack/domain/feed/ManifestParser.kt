package io.github.introbird.classtrack.domain.feed

enum class FeedKind(val wireName: String) {
    TIMETABLE("timetable"),
    PATTERN("pattern"),
    ROTATION("rotation"),
    CHANGES("changes"),
    FA("fa"),
    NOCLASS("noclass"),
    ANNOUNCEMENT("announcement"),
    ASSIGNMENT("assignment");

    companion object {
        fun fromWireName(raw: String?): FeedKind? {
            return when (raw?.trim()?.lowercase()) {
                "timetable" -> TIMETABLE
                "pattern", "patterns" -> PATTERN
                "rotation", "rotations", "posting", "postings" -> ROTATION
                "changes", "change" -> CHANGES
                "fa" -> FA
                "noclass", "no_class", "no-class" -> NOCLASS
                "announcement", "announcements" -> ANNOUNCEMENT
                "assignment", "assignments" -> ASSIGNMENT
                else -> null
            }
        }
    }
}

data class ManifestProgram(
    val programId: String,
    val title: String,
    val status: String
) {
    val isAvailable: Boolean
        get() = status.trim().equals("available", ignoreCase = true) ||
            status.trim().equals("active", ignoreCase = true) ||
            status.trim().equals("ready", ignoreCase = true)
}

data class ManifestBatch(
    val programId: String,
    val batchCode: String,
    val letter: Char,
    val rollFrom: Int?,
    val rollTo: Int?
)

data class ManifestFeedEntry(
    val kind: FeedKind,
    val programId: String,
    val version: Int,
    val url: String,
    val label: String? = null
) {
    val cleanLabel: String?
        get() = label?.trim()?.takeIf { it.isNotEmpty() }

    val feedKey: String
        get() = buildFeedKey(kind = kind, label = cleanLabel, url = url)

    val displayName: String
        get() {
            val base = when (kind) {
                FeedKind.TIMETABLE -> "Timetable"
                FeedKind.PATTERN -> "Pattern"
                FeedKind.ROTATION -> "Rotation"
                FeedKind.CHANGES -> "Schedule changes"
                FeedKind.FA -> "Assessments (FA)"
                FeedKind.NOCLASS -> "No-class days"
                FeedKind.ANNOUNCEMENT -> "Announcements"
                FeedKind.ASSIGNMENT -> "Assignments"
            }
            val lbl = cleanLabel
            return if (lbl != null) "$base · $lbl" else base
        }

    companion object {
        fun buildFeedKey(kind: FeedKind, label: String?, url: String): String {
            val clean = label?.trim()?.takeIf { it.isNotEmpty() }
            return if (clean != null) {
                "${kind.wireName}|label:${clean.lowercase()}"
            } else {
                "${kind.wireName}|url:${url.trim()}"
            }
        }
    }
}

data class ParsedManifest(
    val programs: List<ManifestProgram>,
    val batches: List<ManifestBatch>,
    val feeds: List<ManifestFeedEntry>,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
) {
    fun feedFor(kind: FeedKind, programId: String): ManifestFeedEntry? {
        val exact = feeds.firstOrNull {
            it.kind == kind && it.programId.equals(programId, ignoreCase = true)
        }
        if (exact != null) return exact
        return feeds.firstOrNull {
            it.kind == kind && isGlobalProgram(it.programId)
        }
    }

    fun feedsFor(kind: FeedKind, programId: String): List<ManifestFeedEntry> {
        return feeds
            .filter {
                it.kind == kind &&
                    (it.programId.equals(programId, ignoreCase = true) || isGlobalProgram(it.programId))
            }
            .distinctBy { it.feedKey }
    }

    fun allRelevantFeedsFor(programId: String): List<ManifestFeedEntry> {
        return feeds
            .filter {
                it.programId.equals(programId, ignoreCase = true) || isGlobalProgram(it.programId)
            }
            .distinctBy { it.feedKey }
    }

    fun batchesForProgram(programId: String): List<ManifestBatch> {
        return batches.filter { it.programId.equals(programId, ignoreCase = true) }
    }

    companion object {
        fun isGlobalProgram(programId: String): Boolean {
            val trimmed = programId.trim()
            return trimmed.isBlank() || trimmed == "*" || trimmed.equals("all", ignoreCase = true)
        }
    }
}

object ManifestParser {

    fun parse(csvContent: String): ParsedManifest {
        val clean = stripBom(csvContent)
        val lines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (lines.isEmpty()) {
            return ParsedManifest(emptyList(), emptyList(), emptyList(), listOf("Manifest is empty"))
        }

        val programs = mutableListOf<ManifestProgram>()
        val batches = mutableListOf<ManifestBatch>()
        val feeds = mutableListOf<ManifestFeedEntry>()
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        lines.forEachIndexed { index, rawLine ->
            val cols = parseCsvLine(rawLine)
            if (cols.isEmpty()) return@forEachIndexed
            val rowType = cols[0].trim().lowercase()

            // Skip header row if present
            if (index == 0 && rowType in setOf("type", "row_type", "kind", "record_type")) {
                return@forEachIndexed
            }

            when (rowType) {
                "program" -> {
                    val programId = cols.getOrNull(1)?.trim().orEmpty()
                    val title = cols.getOrNull(2)?.trim().orEmpty()
                    val status = cols.getOrNull(3)?.trim()?.ifEmpty { "available" } ?: "available"
                    if (programId.isBlank() || title.isBlank()) {
                        errors.add("Line ${index + 1}: program row requires program_id and title")
                    } else {
                        programs.add(ManifestProgram(programId = programId, title = title, status = status))
                    }
                }

                "batch" -> {
                    val programId = cols.getOrNull(1)?.trim().orEmpty()
                    val batchCode = cols.getOrNull(2)?.trim()?.uppercase().orEmpty()
                    val letterChar = cols.getOrNull(3)?.trim()?.uppercase()?.firstOrNull()
                        ?: batchCode.firstOrNull { it.isLetter() }
                    val rollFrom = cols.getOrNull(4)?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
                    val rollTo = cols.getOrNull(5)?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
                    if (programId.isBlank() || batchCode.isBlank() || letterChar == null) {
                        errors.add("Line ${index + 1}: batch row requires program_id, batch_code, and letter")
                    } else {
                        batches.add(
                            ManifestBatch(
                                programId = programId,
                                batchCode = batchCode,
                                letter = letterChar,
                                rollFrom = rollFrom,
                                rollTo = rollTo
                            )
                        )
                    }
                }

                "timetable", "pattern", "patterns", "rotation", "rotations", "posting", "postings",
                "changes", "change", "fa", "noclass", "no_class", "no-class",
                "announcement", "announcements", "assignment", "assignments" -> {
                    val kind = FeedKind.fromWireName(rowType)
                    val programId = cols.getOrNull(1)?.trim().orEmpty()
                    val version = cols.getOrNull(2)?.trim()?.toIntOrNull()
                    val url = cols.getOrNull(3)?.trim().orEmpty()
                    val rawLabel = cols.getOrNull(4)?.trim()?.ifEmpty { null }
                    val shiftedUrlCol = if (url.isBlank() || !url.startsWith("https://", ignoreCase = true)) {
                        (4 until cols.size).firstOrNull { idx ->
                            cols[idx].trim().startsWith("https://", ignoreCase = true)
                        }
                    } else {
                        null
                    }
                    if (shiftedUrlCol != null) {
                        val hint = "Line ${index + 1}: $rowType url is missing or invalid in column 4, " +
                            "but https:// link was found in column ${shiftedUrlCol + 1} (check for extra commas or shifted columns)"
                        warnings.add(hint)
                        errors.add(hint)
                    } else if (kind == null || version == null || version < 0 || url.isBlank()) {
                        errors.add("Line ${index + 1}: $rowType row requires valid version and url")
                    } else if (!url.startsWith("https://", ignoreCase = true)) {
                        errors.add("Line ${index + 1}: $rowType url must use https://")
                    } else {
                        feeds.add(
                            ManifestFeedEntry(
                                kind = kind,
                                programId = programId,
                                version = version,
                                url = url,
                                label = rawLabel
                            )
                        )
                    }
                }

                else -> {
                    errors.add("Line ${index + 1}: unknown manifest type '$rowType'")
                }
            }
        }

        if (programs.isNotEmpty()) {
            val declaredIds = programs.map { it.programId.trim().lowercase() }.toSet()
            feeds.forEach { entry ->
                if (!ParsedManifest.isGlobalProgram(entry.programId) &&
                    entry.programId.trim().lowercase() !in declaredIds
                ) {
                    warnings.add(
                        "Feed '${entry.displayName}' references unknown program_id '${entry.programId}'"
                    )
                }
            }
        }

        return ParsedManifest(
            programs = programs,
            batches = batches,
            feeds = feeds,
            errors = errors,
            warnings = warnings
        )
    }

    fun stripBom(content: String): String {
        return if (content.startsWith("\uFEFF")) content.substring(1) else content
    }

    fun parseCsvLine(line: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    tokens.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        tokens.add(sb.toString().trim())
        return tokens
    }
}

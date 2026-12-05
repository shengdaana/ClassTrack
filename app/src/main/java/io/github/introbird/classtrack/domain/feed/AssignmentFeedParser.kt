package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachment
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import java.time.LocalDate

data class FeedAssignmentEntry(
    val rawId: String,
    val itemId: String,
    val subject: String,
    val subjectKey: String,
    val classDate: String,
    val text: String,
    val teacher: String?,
    val deadline: String?,
    val postedBy: String,
    val attachmentsEncoded: String,
    val batch: String? = null
) {
    fun toAssignmentItem(now: Long): AssignmentItem {
        return AssignmentItem(
            id = itemId,
            subjectKey = subjectKey,
            subject = subject,
            date = classDate,
            text = text,
            isDone = false,
            teacher = teacher,
            deadline = deadline,
            attachments = attachmentsEncoded,
            createdAt = now,
            updatedAt = now
        )
    }
}

data class AssignmentFeedParseResult(
    val entries: List<FeedAssignmentEntry>,
    val totalDataRows: Int,
    val errors: List<String>,
    val limitError: String? = null
) {
    val isValidPayload: Boolean
        get() = limitError == null &&
            !(totalDataRows == 0 && entries.isEmpty() && errors.isNotEmpty()) &&
            !(totalDataRows > 0 && entries.isEmpty() && errors.isNotEmpty())
}

object AssignmentFeedParser {

    const val FEED_ID_PREFIX = "feed|"

    fun isFeedAssignment(item: AssignmentItem): Boolean {
        return item.id.startsWith(FEED_ID_PREFIX)
    }

    fun isFeedAssignmentId(id: String): Boolean {
        return id.startsWith(FEED_ID_PREFIX)
    }

    fun isValidAssignmentCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false

        val headers = buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasId = headers["id"] != null
        val hasSubject = (headers["subject"] ?: headers["course"]) != null
        val hasClassDate = (headers["classdate"] ?: headers["date"]) != null
        val hasText = (headers["text"] ?: headers["task"] ?: headers["description"]) != null
        if (!hasId || !hasSubject || !hasClassDate || !hasText) return false

        val parsed = parse(csvContent = clean, batchCode = null)
        return parsed.isValidPayload
    }

    fun parse(
        csvContent: String,
        batchCode: String? = null,
        feedLabel: String? = null
    ): AssignmentFeedParseResult {
        val entries = mutableListOf<FeedAssignmentEntry>()
        val errors = mutableListOf<String>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return AssignmentFeedParseResult(entries, totalDataRows = 0, errors = errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = buildHeaderMap(headerRow)

        val idIdx = headers["id"]
        val subjectIdx = headers["subject"] ?: headers["course"]
        val classDateIdx = headers["classdate"] ?: headers["date"]
        val textIdx = headers["text"] ?: headers["task"] ?: headers["description"]
        val teacherIdx = headers["teacher"] ?: headers["faculty"] ?: headers["professor"]
        val deadlineIdx = headers["deadline"] ?: headers["duedate"]
        val postedByIdx = headers["postedby"] ?: headers["author"]
        val attachmentsIdx = headers["attachmenturls"] ?: headers["attachments"] ?: headers["links"]
        val attachmentLabelsIdx = headers["attachmentlabels"] ?: headers["linklabels"]
        val batchIdx = headers["batch"] ?: headers["batches"]

        if (idIdx == null || subjectIdx == null || classDateIdx == null || textIdx == null) {
            return AssignmentFeedParseResult(
                entries = emptyList(),
                totalDataRows = 0,
                errors = listOf("Missing required assignment columns (id, subject, class_date, text).")
            )
        }

        val cleanLabel = feedLabel?.trim()?.takeIf { it.isNotEmpty() }
        var dataRows = 0
        val seenDates = mutableListOf<LocalDate>()

        for (i in 1 until rawLines.size) {
            val cols = ManifestParser.parseCsvLine(rawLines[i])
            if (cols.isEmpty() || (cols.size == 1 && cols[0].isBlank())) continue
            dataRows++

            fun col(idx: Int?): String? {
                if (idx == null || idx >= cols.size) return null
                return cols[idx].trim().ifEmpty { null }
            }

            val rawId = col(idIdx)
            val subject = col(subjectIdx)
            val rawClassDate = col(classDateIdx)
            val text = col(textIdx)

            if (rawId.isNullOrBlank() || subject.isNullOrBlank() || rawClassDate.isNullOrBlank() || text.isNullOrBlank()) {
                errors.add("Line ${i + 1}: id, subject, class_date, and text are required.")
                continue
            }

            val parsedClassDate = parseDateOrNull(rawClassDate)
            if (parsedClassDate == null) {
                errors.add("Line ${i + 1}: invalid class_date '$rawClassDate' (expected YYYY-MM-DD).")
                continue
            }

            val rawDeadline = col(deadlineIdx)
            val parsedDeadline = if (rawDeadline != null) {
                parseDateOrNull(rawDeadline) ?: run {
                    errors.add("Line ${i + 1}: invalid deadline '$rawDeadline' (expected YYYY-MM-DD).")
                    continue
                }
            } else {
                null
            }

            seenDates.add(parsedClassDate)
            val rowBatch = col(batchIdx)
            if (!FeedTimetableParser.matchesBatch(rowBatch, batchCode)) {
                continue
            }

            val teacher = col(teacherIdx)
            val postedBy = col(postedByIdx) ?: teacher ?: "Faculty"
            val links = AnnouncementFeedParser.parseAttachmentLinks(
                raw = col(attachmentsIdx),
                rawLabels = col(attachmentLabelsIdx)
            )
            val attachmentsEncoded = AssignmentAttachmentHelper.encode(
                links.map { link ->
                    AssignmentAttachment(uri = link.url, displayName = link.displayName)
                }
            )
            val itemId = if (cleanLabel != null) {
                "$FEED_ID_PREFIX$cleanLabel|$rawId"
            } else {
                "$FEED_ID_PREFIX$rawId"
            }

            entries.add(
                FeedAssignmentEntry(
                    rawId = rawId,
                    itemId = itemId,
                    subject = subject,
                    subjectKey = AssignmentItem.normalizeSubjectKey(subject),
                    classDate = parsedClassDate.toString(),
                    text = text,
                    teacher = teacher,
                    deadline = parsedDeadline?.toString(),
                    postedBy = postedBy,
                    attachmentsEncoded = attachmentsEncoded,
                    batch = rowBatch
                )
            )
        }

        val limitError = FeedValidationLimits.validateBounds(seenDates, entries.size)
        if (limitError != null) {
            return AssignmentFeedParseResult(
                entries = emptyList(),
                totalDataRows = dataRows,
                errors = errors + limitError,
                limitError = limitError
            )
        }

        return AssignmentFeedParseResult(
            entries = entries,
            totalDataRows = dataRows,
            errors = errors
        )
    }

    fun extractPostedByMap(rawCsvFiles: List<String>): Map<String, String> {
        if (rawCsvFiles.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (raw in rawCsvFiles) {
            val parsed = parse(csvContent = raw, batchCode = null)
            for (entry in parsed.entries) {
                result[entry.itemId] = entry.postedBy
            }
        }
        return result
    }

    fun extractPostedByMapWithLabels(labelledCsvFiles: List<Pair<String?, String>>): Map<String, String> {
        if (labelledCsvFiles.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for ((label, raw) in labelledCsvFiles) {
            val parsed = parse(csvContent = raw, batchCode = null, feedLabel = label)
            for (entry in parsed.entries) {
                result[entry.itemId] = entry.postedBy
            }
        }
        return result
    }

    private fun buildHeaderMap(headerRow: List<String>): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        headerRow.forEachIndexed { index, name ->
            val key = name.lowercase().replace(" ", "").replace("_", "").replace("-", "")
            map[key] = index
        }
        return map
    }

    private fun parseDateOrNull(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return try {
            LocalDate.parse(raw.trim())
        } catch (_: Exception) {
            null
        }
    }
}

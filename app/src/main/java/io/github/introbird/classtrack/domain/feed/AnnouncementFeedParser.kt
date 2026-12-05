package io.github.introbird.classtrack.domain.feed

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate

data class AnnouncementLink(
    val url: String,
    val displayName: String
)

data class FeedAnnouncement(
    val id: String,
    val date: String,
    val title: String,
    val body: String,
    val postedBy: String,
    val attachments: List<AnnouncementLink>,
    val isPinned: Boolean,
    val expires: String? = null,
    val batch: String? = null
)

data class AnnouncementFeedParseResult(
    val announcements: List<FeedAnnouncement>,
    val totalDataRows: Int,
    val errors: List<String>,
    val limitError: String? = null
)

object AnnouncementFeedParser {

    fun isValidAnnouncementCsv(csvContent: String): Boolean {
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (rawLines.isEmpty()) return false

        val headers = buildHeaderMap(ManifestParser.parseCsvLine(rawLines[0]))
        val hasId = headers["id"] != null
        val hasDate = headers["date"] != null
        val hasTitle = headers["title"] != null
        val hasBody = (headers["body"] ?: headers["message"] ?: headers["content"]) != null
        if (!hasId || !hasDate || !hasTitle || !hasBody) return false

        val parsed = parse(csvContent = clean, batchCode = null)
        return parsed.limitError == null &&
            !(parsed.totalDataRows > 0 && parsed.announcements.isEmpty() && parsed.errors.isNotEmpty())
    }

    fun parse(
        csvContent: String,
        batchCode: String? = null,
        feedLabel: String? = null
    ): AnnouncementFeedParseResult {
        val announcements = mutableListOf<FeedAnnouncement>()
        val errors = mutableListOf<String>()
        val clean = ManifestParser.stripBom(csvContent)
        val rawLines = clean.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()

        if (rawLines.isEmpty()) {
            return AnnouncementFeedParseResult(announcements, totalDataRows = 0, errors = errors)
        }

        val headerRow = ManifestParser.parseCsvLine(rawLines[0])
        val headers = buildHeaderMap(headerRow)

        val idIdx = headers["id"]
        val dateIdx = headers["date"]
        val titleIdx = headers["title"]
        val bodyIdx = headers["body"] ?: headers["message"] ?: headers["content"]
        val postedByIdx = headers["postedby"] ?: headers["author"] ?: headers["sender"]
        val attachmentsIdx = headers["attachmenturls"] ?: headers["attachments"] ?: headers["links"]
        val attachmentLabelsIdx = headers["attachmentlabels"] ?: headers["linklabels"]
        val pinnedIdx = headers["pinned"] ?: headers["pin"]
        val expiresIdx = headers["expires"] ?: headers["expiry"] ?: headers["expireson"] ?: headers["expirydate"]
        val batchIdx = headers["batch"] ?: headers["batches"]

        if (idIdx == null || dateIdx == null || titleIdx == null || bodyIdx == null) {
            return AnnouncementFeedParseResult(
                announcements = emptyList(),
                totalDataRows = 0,
                errors = listOf("Missing required announcement columns (id, date, title, body).")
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
            val rawDate = col(dateIdx)
            val title = col(titleIdx)
            val body = col(bodyIdx)

            if (rawId.isNullOrBlank() || rawDate.isNullOrBlank() || title.isNullOrBlank() || body.isNullOrBlank()) {
                errors.add("Line ${i + 1}: id, date, title, and body are required.")
                continue
            }

            val parsedDate = parseDateOrNull(rawDate)
            if (parsedDate == null) {
                errors.add("Line ${i + 1}: invalid date '$rawDate' (expected YYYY-MM-DD).")
                continue
            }

            val rawExpires = col(expiresIdx)
            val parsedExpires = if (rawExpires != null) {
                parseDateOrNull(rawExpires) ?: run {
                    errors.add("Line ${i + 1}: invalid expires date '$rawExpires' (expected YYYY-MM-DD).")
                    continue
                }
            } else {
                null
            }

            seenDates.add(parsedDate)
            val rowBatch = col(batchIdx)
            if (!FeedTimetableParser.matchesBatch(rowBatch, batchCode)) {
                continue
            }

            val finalId = if (cleanLabel != null) "$cleanLabel|$rawId" else rawId
            val postedBy = col(postedByIdx) ?: "Department"
            val isPinned = parseBooleanFlag(col(pinnedIdx))
            val links = parseAttachmentLinks(
                raw = col(attachmentsIdx),
                rawLabels = col(attachmentLabelsIdx)
            )

            announcements.add(
                FeedAnnouncement(
                    id = finalId,
                    date = parsedDate.toString(),
                    title = title,
                    body = body,
                    postedBy = postedBy,
                    attachments = links,
                    isPinned = isPinned,
                    expires = parsedExpires?.toString(),
                    batch = rowBatch
                )
            )
        }

        val limitError = FeedValidationLimits.validateBounds(seenDates, announcements.size)
        if (limitError != null) {
            return AnnouncementFeedParseResult(
                announcements = emptyList(),
                totalDataRows = dataRows,
                errors = errors + limitError,
                limitError = limitError
            )
        }

        return AnnouncementFeedParseResult(
            announcements = announcements,
            totalDataRows = dataRows,
            errors = errors
        )
    }

    fun isExpired(announcement: FeedAnnouncement, today: LocalDate = LocalDate.now()): Boolean {
        val raw = announcement.expires?.trim().takeIf { !it.isNullOrEmpty() } ?: return false
        val expiresDate = parseDateOrNull(raw) ?: return false
        return expiresDate.isBefore(today)
    }

    fun filterAndSort(
        announcements: List<FeedAnnouncement>,
        batchCode: String?,
        today: LocalDate = LocalDate.now()
    ): List<FeedAnnouncement> {
        return announcements
            .asSequence()
            .filter { FeedTimetableParser.matchesBatch(it.batch, batchCode) }
            .filterNot { isExpired(it, today) }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<FeedAnnouncement> { it.isPinned }
                    .thenByDescending { it.date }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id }
            )
            .toList()
    }

    fun unreadCount(
        activeAnnouncements: List<FeedAnnouncement>,
        readIds: Set<String>
    ): Int {
        return activeAnnouncements.count { it.id !in readIds }
    }

    const val MAX_ATTACHMENT_LABEL_LENGTH = 40

    fun parseAttachmentLinks(raw: String?, rawLabels: String? = null): List<AnnouncementLink> {
        if (raw.isNullOrBlank()) return emptyList()
        val rawUrls = raw.split("|")
        val rawLabelList = rawLabels?.split("|").orEmpty()
        return rawUrls.asSequence()
            .mapIndexedNotNull { index, candidate ->
                val url = candidate.trim()
                if (!url.startsWith("https://", ignoreCase = true)) {
                    null
                } else {
                    val customLabel = rawLabelList.getOrNull(index)
                        ?.replace('\t', ' ')
                        ?.replace('\n', ' ')
                        ?.replace('\r', ' ')
                        ?.trim()
                        ?.take(MAX_ATTACHMENT_LABEL_LENGTH)
                        ?.trimEnd()
                        ?.takeIf { it.isNotEmpty() }
                    url to (customLabel ?: shortenUrlDisplayName(url))
                }
            }
            .distinctBy { it.first }
            .take(5)
            .map { (url, displayName) -> AnnouncementLink(url = url, displayName = displayName) }
            .toList()
    }

    fun extractUrlHost(rawUrl: String): String? {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return null
        return try {
            val uri = URI(clean)
            uri.host?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            clean.substringAfter("://", "")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .lowercase()
                .removePrefix("www.")
                .takeIf { it.isNotBlank() }
        }
    }

    fun shortenUrlDisplayName(rawUrl: String): String {
        return try {
            val uri = URI(rawUrl.trim())
            val host = uri.host?.lowercase()?.removePrefix("www.").orEmpty()
            val rawPath = uri.rawPath.orEmpty().trimEnd('/')
            val decodedPath = decodePathPreservingPlus(rawPath)
            val segments = decodedPath.split('/').filter { it.isNotBlank() }

            if (host.isBlank()) {
                return trimWithEllipsis(rawUrl.trim(), MAX_ATTACHMENT_LABEL_LENGTH).ifBlank { "Link" }
            }

            when {
                host == "drive.google.com" -> {
                    when {
                        segments.size >= 2 && segments[0] == "drive" && segments[1] == "folders" ->
                            "drive.google.com · Folder"
                        else -> "drive.google.com"
                    }
                }
                host == "docs.google.com" -> {
                    when (segments.firstOrNull()) {
                        "spreadsheets" -> "docs.google.com · Sheet"
                        "document" -> "docs.google.com · Doc"
                        "presentation" -> "docs.google.com · Slides"
                        "forms" -> "docs.google.com · Form"
                        else -> "docs.google.com"
                    }
                }
                host in setOf("t.me", "telegram.me", "telegram.dog") -> {
                    if (segments.isEmpty()) {
                        host
                    } else {
                        val cleanedSegments = if (segments.size >= 3 && segments[0] == "s") {
                            segments.drop(1)
                        } else {
                            segments
                        }
                        trimWithEllipsis("$host/${cleanedSegments.joinToString("/")}", MAX_ATTACHMENT_LABEL_LENGTH)
                    }
                }
                segments.isEmpty() -> trimWithEllipsis(host, MAX_ATTACHMENT_LABEL_LENGTH)
                else -> {
                    val cleanedSegments = if (
                        segments.size >= 2 &&
                        segments.last().lowercase() in setOf("view", "edit", "preview")
                    ) {
                        segments.dropLast(1)
                    } else {
                        segments
                    }
                    val full = "$host/${cleanedSegments.joinToString("/")}"
                    trimWithEllipsis(full, MAX_ATTACHMENT_LABEL_LENGTH)
                }
            }
        } catch (_: Exception) {
            val fallback = rawUrl.trim()
                .substringAfter("://")
                .substringBefore('?')
                .substringBefore('#')
                .trimEnd('/')
            trimWithEllipsis(fallback, MAX_ATTACHMENT_LABEL_LENGTH).ifBlank { "Link" }
        }
    }

    private fun decodePathPreservingPlus(rawPath: String): String {
        if (rawPath.isEmpty()) return ""
        return try {
            URLDecoder.decode(rawPath.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            rawPath
        }
    }

    private fun trimWithEllipsis(value: String, maxLength: Int): String {
        if (value.length <= maxLength) return value
        if (maxLength <= 3) return value.take(maxLength)
        return value.take(maxLength - 3).trimEnd() + "..."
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

    private fun parseBooleanFlag(raw: String?): Boolean {
        return when (raw?.trim()?.lowercase()) {
            "yes", "true", "1", "y", "pinned" -> true
            else -> false
        }
    }
}

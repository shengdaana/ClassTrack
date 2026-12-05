package io.github.introbird.classtrack.domain.assignments

enum class AttachmentFileCategory {
    PDF,
    IMAGE,
    DOCUMENT,
    SPREADSHEET,
    PRESENTATION,
    OTHER
}

data class AssignmentAttachment(
    val uri: String,
    val displayName: String
)

object AssignmentAttachmentHelper {

    const val MAX_ATTACHMENTS = 5
    private const val FIELD_SEPARATOR = "\t"
    private const val LINE_SEPARATOR = "\n"

    fun decode(raw: String?): List<AssignmentAttachment> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val tabIndex = line.indexOf(FIELD_SEPARATOR)
                if (tabIndex <= 0) {
                    null
                } else {
                    val uri = line.substring(0, tabIndex).trim()
                    val name = line.substring(tabIndex + 1).trim()
                    if (uri.isEmpty() || name.isEmpty()) {
                        null
                    } else {
                        AssignmentAttachment(uri = uri, displayName = name)
                    }
                }
            }
            .distinctBy { it.uri }
            .take(MAX_ATTACHMENTS)
            .toList()
    }

    fun encode(items: List<AssignmentAttachment>): String {
        if (items.isEmpty()) return ""
        return items
            .asSequence()
            .mapNotNull { item ->
                val cleanUri = sanitizeField(item.uri)
                val cleanName = sanitizeField(item.displayName).ifEmpty { "Attachment" }
                if (cleanUri.isEmpty()) null else "$cleanUri$FIELD_SEPARATOR$cleanName"
            }
            .distinctBy { it.substringBefore(FIELD_SEPARATOR) }
            .take(MAX_ATTACHMENTS)
            .joinToString(LINE_SEPARATOR)
    }

    fun add(raw: String?, attachment: AssignmentAttachment): List<AssignmentAttachment> {
        val current = decode(raw)
        val cleanUri = sanitizeField(attachment.uri)
        if (cleanUri.isEmpty()) return current
        val cleanName = sanitizeField(attachment.displayName).ifEmpty { "Attachment" }
        val filtered = current.filterNot { it.uri == cleanUri }
        if (filtered.size >= MAX_ATTACHMENTS && current.none { it.uri == cleanUri }) {
            return current
        }
        return (filtered + AssignmentAttachment(uri = cleanUri, displayName = cleanName))
            .take(MAX_ATTACHMENTS)
    }

    fun remove(raw: String?, uriToRemove: String): List<AssignmentAttachment> {
        val current = decode(raw)
        return current.filterNot { it.uri == uriToRemove }
    }

    fun canAddMore(items: List<AssignmentAttachment>): Boolean = items.size < MAX_ATTACHMENTS

    fun categorizeFile(displayName: String, mimeType: String? = null): AttachmentFileCategory {
        val lowerMime = mimeType?.lowercase().orEmpty()
        val ext = displayName.substringAfterLast('.', "").lowercase()
        return when {
            lowerMime == "application/pdf" || ext == "pdf" -> AttachmentFileCategory.PDF
            lowerMime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "gif", "heic", "bmp") ->
                AttachmentFileCategory.IMAGE
            lowerMime.contains("spreadsheet") || lowerMime.contains("excel") || ext in setOf("xls", "xlsx", "csv", "ods") ->
                AttachmentFileCategory.SPREADSHEET
            lowerMime.contains("presentation") || lowerMime.contains("powerpoint") || ext in setOf("ppt", "pptx", "odp") ->
                AttachmentFileCategory.PRESENTATION
            lowerMime.startsWith("text/") || lowerMime.contains("word") || lowerMime.contains("document") ||
                ext in setOf("doc", "docx", "txt", "rtf", "odt", "md") -> AttachmentFileCategory.DOCUMENT
            else -> AttachmentFileCategory.OTHER
        }
    }

    private fun sanitizeField(value: String): String {
        return value
            .replace('\t', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ')
            .trim()
    }
}

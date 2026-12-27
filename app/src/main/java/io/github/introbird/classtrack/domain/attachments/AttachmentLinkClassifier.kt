package io.github.introbird.classtrack.domain.attachments

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

sealed class AttachmentLinkClassification {
    data class Downloadable(
        val originalUrl: String,
        val downloadUrl: String,
        val fileTypeHint: String? = null
    ) : AttachmentLinkClassification()

    data class OpenOnly(
        val originalUrl: String
    ) : AttachmentLinkClassification()
}

object AttachmentLinkClassifier {

    const val MAX_DOWNLOAD_BYTES: Long = 50L * 1024L * 1024L // 50 MB
    const val MAX_REDIRECTS: Int = 5
    const val MAX_FILENAME_LENGTH: Int = 80
    const val HASH_PREFIX_LENGTH: Int = 10

    const val ERROR_HTML_RESPONSE =
        "Couldn't download. Ask your teacher to share the file with 'Anyone with the link'."
    const val ERROR_TOO_LARGE =
        "This file is too large to download here. Use Open."
    const val ERROR_NO_APP_FOR_FILE =
        "Couldn't open this file. No app found for it."
    const val ERROR_NETWORK =
        "Couldn't download. Check your internet connection and try again."
    const val ERROR_UNSAFE_REDIRECT =
        "Couldn't download safely from this link. Use Open instead."
    const val ERROR_GENERIC =
        "Couldn't download this file. Try again or use Open."

    val SUPPORTED_DIRECT_EXTENSIONS: Set<String> = setOf(
        "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
        "jpg", "jpeg", "png", "webp", "txt"
    )

    private val GOOGLE_TRUSTED_HOSTS: Set<String> = setOf(
        "drive.google.com",
        "docs.google.com"
    )

    private val DRIVE_FILE_PATH_REGEX = Regex("^/file/d/([A-Za-z0-9_-]+)(?:/|$)")
    private val DOCS_DOC_PATH_REGEX = Regex("^/document/d/([A-Za-z0-9_-]+)(?:/|$)")
    private val DOCS_SHEET_PATH_REGEX = Regex("^/spreadsheets/d/([A-Za-z0-9_-]+)(?:/|$)")
    private val DOCS_SLIDES_PATH_REGEX = Regex("^/presentation/d/([A-Za-z0-9_-]+)(?:/|$)")
    private val CONTENT_DISPOSITION_UTF8_REGEX =
        Regex("""filename\*\s*=\s*(?:[A-Za-z0-9_-]+)?''([^;]+)""", RegexOption.IGNORE_CASE)
    private val CONTENT_DISPOSITION_PLAIN_REGEX =
        Regex("""filename\s*=\s*(?:"([^"]*)"|([^;\s]+))""", RegexOption.IGNORE_CASE)
    private val SAFE_EXTENSION_REGEX = Regex("^[a-z0-9]{1,8}$")

    fun classify(rawUrl: String): AttachmentLinkClassification {
        val clean = rawUrl.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) {
            return AttachmentLinkClassification.OpenOnly(clean)
        }

        val uri = try {
            URI(clean)
        } catch (_: Exception) {
            return AttachmentLinkClassification.OpenOnly(clean)
        }

        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return AttachmentLinkClassification.OpenOnly(clean)
        }

        val host = uri.host?.lowercase(Locale.ENGLISH)?.trim().orEmpty()
        if (host.isEmpty()) {
            return AttachmentLinkClassification.OpenOnly(clean)
        }
        val path = uri.rawPath.orEmpty()
        val queryParams = parseQueryParams(uri.rawQuery)

        // Google Drive files (exclude folders and other Drive paths)
        if (host == "drive.google.com") {
            val fileIdFromPath = DRIVE_FILE_PATH_REGEX.find(path)?.groupValues?.get(1)
            val fileId = when {
                !fileIdFromPath.isNullOrBlank() -> fileIdFromPath
                path.equals("/open", ignoreCase = true) || path.equals("/uc", ignoreCase = true) ->
                    queryParams["id"]?.takeIf { it.matches(Regex("^[A-Za-z0-9_-]+$")) }
                else -> null
            }
            if (fileId != null) {
                return AttachmentLinkClassification.Downloadable(
                    originalUrl = clean,
                    downloadUrl = "https://drive.google.com/uc?export=download&id=$fileId",
                    fileTypeHint = null
                )
            }
            return AttachmentLinkClassification.OpenOnly(clean)
        }

        // Google Docs / Sheets / Slides
        if (host == "docs.google.com") {
            DOCS_DOC_PATH_REGEX.find(path)?.groupValues?.get(1)?.let { id ->
                return AttachmentLinkClassification.Downloadable(
                    originalUrl = clean,
                    downloadUrl = "https://docs.google.com/document/d/$id/export?format=pdf",
                    fileTypeHint = "pdf"
                )
            }
            DOCS_SHEET_PATH_REGEX.find(path)?.groupValues?.get(1)?.let { id ->
                return AttachmentLinkClassification.Downloadable(
                    originalUrl = clean,
                    downloadUrl = "https://docs.google.com/spreadsheets/d/$id/export?format=pdf",
                    fileTypeHint = "pdf"
                )
            }
            DOCS_SLIDES_PATH_REGEX.find(path)?.groupValues?.get(1)?.let { id ->
                return AttachmentLinkClassification.Downloadable(
                    originalUrl = clean,
                    downloadUrl = "https://docs.google.com/presentation/d/$id/export/pdf",
                    fileTypeHint = "pdf"
                )
            }
            return AttachmentLinkClassification.OpenOnly(clean)
        }

        // Direct HTTPS file links by path extension
        val decodedPath = try {
            URLDecoder.decode(path, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            path
        }
        val lastSegment = decodedPath.substringAfterLast('/')
        val ext = lastSegment.substringAfterLast('.', "").lowercase(Locale.ENGLISH)
        if (ext.isNotEmpty() && lastSegment.contains('.') && ext in SUPPORTED_DIRECT_EXTENSIONS) {
            return AttachmentLinkClassification.Downloadable(
                originalUrl = clean,
                downloadUrl = clean,
                fileTypeHint = ext
            )
        }

        return AttachmentLinkClassification.OpenOnly(clean)
    }

    fun isAllowedRedirectTarget(
        redirectUrl: String,
        originalHost: String
    ): Boolean {
        val uri = try {
            URI(redirectUrl.trim())
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val targetHost = uri.host?.lowercase(Locale.ENGLISH)?.trim().orEmpty()
        if (targetHost.isEmpty()) return false
        val cleanOrigin = originalHost.lowercase(Locale.ENGLISH).trim()

        return targetHost in GOOGLE_TRUSTED_HOSTS ||
            isGoogleUserContentSubdomain(targetHost) ||
            (cleanOrigin.isNotEmpty() && targetHost == cleanOrigin)
    }

    private fun isGoogleUserContentSubdomain(host: String): Boolean {
        return host.endsWith(".googleusercontent.com") &&
            host.length > ".googleusercontent.com".length
    }

    fun isHtmlContentType(contentType: String?): Boolean {
        val clean = contentType?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
        if (clean.isEmpty()) return false
        val mimeOnly = clean.substringBefore(';').trim()
        return mimeOnly == "text/html" || mimeOnly == "application/xhtml+xml"
    }

    fun isWithinSizeLimit(byteCount: Long, maxBytes: Long = MAX_DOWNLOAD_BYTES): Boolean {
        return byteCount <= maxBytes
    }

    fun shortUrlHash(downloadUrl: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(downloadUrl.trim().toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(HASH_PREFIX_LENGTH)
        for (i in 0 until (HASH_PREFIX_LENGTH / 2)) {
            val b = digest[i].toInt() and 0xFF
            sb.append(String.format(Locale.ENGLISH, "%02x", b))
        }
        return sb.toString()
    }

    fun extractContentDispositionFilename(header: String?): String? {
        if (header.isNullOrBlank()) return null
        CONTENT_DISPOSITION_UTF8_REGEX.find(header)?.groupValues?.getOrNull(1)?.let { encoded ->
            val decoded = runCatching {
                URLDecoder.decode(encoded.trim(), StandardCharsets.UTF_8.name())
            }.getOrNull()
            if (!decoded.isNullOrBlank()) return decoded
        }
        CONTENT_DISPOSITION_PLAIN_REGEX.find(header)?.let { match ->
            val quoted = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val unquoted = match.groupValues.getOrNull(2)?.trim().orEmpty()
            val raw = quoted.ifEmpty { unquoted }
            if (raw.isNotEmpty()) return raw
        }
        return null
    }

    fun buildDeterministicFileName(
        downloadUrl: String,
        contentDisposition: String? = null,
        linkText: String? = null,
        extensionHint: String? = null,
        contentType: String? = null,
        maxLength: Int = MAX_FILENAME_LENGTH
    ): String {
        val hash = shortUrlHash(downloadUrl)
        val suffixHash = "_$hash"

        val fromHeader = extractContentDispositionFilename(contentDisposition)
        val fromLinkText = linkText?.trim()?.takeIf { it.isNotEmpty() }
        val fromUrlPath = extractLastPathSegment(downloadUrl)

        val candidateRaw = fromHeader ?: fromLinkText ?: fromUrlPath ?: "attachment"
        val sanitizedCandidate = sanitizeFileNamePart(candidateRaw)

        val rawBaseAndExt = splitBaseAndExtension(sanitizedCandidate)
        val resolvedExt = sequenceOf(
            rawBaseAndExt.second,
            extensionHint?.trim()?.lowercase(Locale.ENGLISH)?.removePrefix("."),
            extensionFromMime(contentType),
            fromUrlPath?.let { splitBaseAndExtension(sanitizeFileNamePart(it)).second }
        )
            .filterNotNull()
            .firstOrNull { it.matches(SAFE_EXTENSION_REGEX) }

        val extSuffix = if (resolvedExt != null) ".$resolvedExt" else ""
        val cleanBase = rawBaseAndExt.first
            .trim('.', '-', '_', ' ')
            .ifEmpty { "attachment" }

        val maxBaseLength = (maxLength - suffixHash.length - extSuffix.length).coerceAtLeast(1)
        val trimmedBase = if (cleanBase.length > maxBaseLength) {
            cleanBase.substring(0, maxBaseLength).trimEnd('.', '-', '_', ' ').ifEmpty { "file" }
        } else {
            cleanBase
        }

        return "$trimmedBase$suffixHash$extSuffix"
    }

    fun isHashMatchFileName(fileName: String, downloadUrl: String): Boolean {
        if (fileName.endsWith(".part", ignoreCase = true)) return false
        val hash = shortUrlHash(downloadUrl)
        val marker = "_$hash"
        val baseWithoutExt = fileName.substringBeforeLast('.')
        return baseWithoutExt.endsWith(marker, ignoreCase = true) ||
            fileName.endsWith(marker, ignoreCase = true)
    }

    fun mimeTypeForFileName(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.ENGLISH)) {
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "txt" -> "text/plain"
            else -> "*/*"
        }
    }

    fun extensionFromMime(contentType: String?): String? {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
        return when (mime) {
            "application/pdf" -> "pdf"
            "application/msword" -> "doc"
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.ms-powerpoint" -> "ppt"
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
            "application/vnd.ms-excel" -> "xls"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "text/plain" -> "txt"
            else -> null
        }
    }

    fun formatByteSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.ENGLISH, "%.1f KB", safe / 1024.0)
            else -> String.format(Locale.ENGLISH, "%.1f MB", safe / (1024.0 * 1024.0))
        }
    }

    private fun extractLastPathSegment(rawUrl: String): String? {
        return try {
            val path = URI(rawUrl.trim()).rawPath.orEmpty()
            val decoded = runCatching {
                URLDecoder.decode(path, StandardCharsets.UTF_8.name())
            }.getOrDefault(path)
            val seg = decoded.substringAfterLast('/').trim()
            seg.takeIf { it.isNotEmpty() && it != "uc" && it != "export" && it != "pdf" }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeFileNamePart(raw: String): String {
        val normalized = raw
            .replace('\\', '_')
            .replace('/', '_')
            .let { value ->
                buildString(value.length) {
                    for (ch in value) {
                        when {
                            ch.code <= 0x1F || ch.code == 0x7F -> Unit
                            ch in charArrayOf(':', '*', '?', '"', '<', '>', '|') -> append('_')
                            else -> append(ch)
                        }
                    }
                }
            }
            .replace(Regex("\\.{2,}"), ".")
            .replace(Regex("[\\s_]+"), "_")
            .trim('_', '.', ' ')

        return normalized.ifEmpty { "attachment" }
    }

    private fun splitBaseAndExtension(sanitized: String): Pair<String, String?> {
        val dotIndex = sanitized.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == sanitized.lastIndex) {
            return sanitized to null
        }
        val base = sanitized.substring(0, dotIndex)
        val ext = sanitized.substring(dotIndex + 1).lowercase(Locale.ENGLISH)
        return if (ext.matches(SAFE_EXTENSION_REGEX)) {
            base to ext
        } else {
            sanitized to null
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        rawQuery.split('&').forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = runCatching {
                    URLDecoder.decode(pair.substring(0, eqIdx), StandardCharsets.UTF_8.name())
                }.getOrDefault(pair.substring(0, eqIdx))
                val value = runCatching {
                    URLDecoder.decode(pair.substring(eqIdx + 1), StandardCharsets.UTF_8.name())
                }.getOrDefault(pair.substring(eqIdx + 1))
                result[key.lowercase(Locale.ENGLISH)] = value
            }
        }
        return result
    }
}

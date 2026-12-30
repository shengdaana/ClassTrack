package io.github.introbird.classtrack.domain.update

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

sealed class GitHubReleaseResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releasePageUrl: String
    ) : GitHubReleaseResult()

    data class UpToDate(
        val currentVersion: String
    ) : GitHubReleaseResult()

    data class Failure(
        val reason: String
    ) : GitHubReleaseResult()
}

/**
 * Opt-in GitHub Releases checker. Contacts only api.github.com over HTTPS,
 * at most once every 24 hours, and never downloads or installs APKs.
 */
object GitHubReleaseChecker {

    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/shengdaana/ClassTrack/releases/latest"
    const val RELEASES_FALLBACK_URL =
        "https://github.com/shengdaana/ClassTrack/releases/latest"
    const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 128 * 1024

    fun shouldCheck(
        enabled: Boolean,
        lastCheckedMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (!enabled) return false
        if (lastCheckedMillis <= 0L) return true
        return (nowMillis - lastCheckedMillis) >= CHECK_INTERVAL_MS
    }

    fun isAllowedReleasePageUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val parsed = try {
            URL(trimmed)
        } catch (_: Exception) {
            return false
        }
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.lowercase()
        return host == "github.com" || host == "www.github.com"
    }

    /**
     * Minimal dependency-free JSON string field extractor (avoids org.json Android stub issues
     * in pure JVM tests). Handles top-level string fields safely.
     */
    fun extractJsonStringField(json: String, fieldName: String): String? {
        val keyPattern = Regex(""""${Regex.escape(fieldName)}"\s*:\s*"""")
        val match = keyPattern.find(json) ?: return null
        val sb = StringBuilder()
        var i = match.range.last + 1
        while (i < json.length) {
            val ch = json[i]
            if (ch == '\\' && i + 1 < json.length) {
                val next = json[i + 1]
                when (next) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    else -> sb.append(next)
                }
                i += 2
            } else if (ch == '"') {
                return sb.toString()
            } else {
                sb.append(ch)
                i += 1
            }
        }
        return null
    }

    fun parseReleaseResponse(body: String, currentVersion: String): GitHubReleaseResult {
        val rawTag = extractJsonStringField(body, "tag_name")?.trim().orEmpty()
        if (rawTag.isEmpty()) {
            return GitHubReleaseResult.Failure("Missing release version tag.")
        }
        val normalizedLatest = VersionComparator.normalizeTag(rawTag)
        if (VersionComparator.parse(normalizedLatest) == null) {
            return GitHubReleaseResult.Failure("Unrecognized release version format.")
        }

        val rawHtmlUrl = extractJsonStringField(body, "html_url")?.trim().orEmpty()
        val safeUrl = if (isAllowedReleasePageUrl(rawHtmlUrl)) {
            rawHtmlUrl
        } else {
            RELEASES_FALLBACK_URL
        }

        return if (VersionComparator.isNewer(normalizedLatest, currentVersion)) {
            GitHubReleaseResult.UpdateAvailable(
                latestVersion = normalizedLatest,
                releasePageUrl = safeUrl
            )
        } else {
            GitHubReleaseResult.UpToDate(currentVersion = VersionComparator.normalizeTag(currentVersion))
        }
    }

    fun checkLatestRelease(
        currentVersion: String,
        endpointUrl: String = LATEST_RELEASE_API_URL,
        connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
    ): GitHubReleaseResult {
        if (!endpointUrl.startsWith("https://", ignoreCase = true)) {
            return GitHubReleaseResult.Failure("Only HTTPS release checks are allowed.")
        }
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(endpointUrl)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                return GitHubReleaseResult.Failure("Only HTTPS release checks are allowed.")
            }
            connection = connectionFactory(url).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ClassTrack/${VersionComparator.normalizeTag(currentVersion)}")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return GitHubReleaseResult.Failure("GitHub returned HTTP $code.")
            }
            val bodyBytes = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        return GitHubReleaseResult.Failure("Release response was too large.")
                    }
                    bodyBytes.write(buffer, 0, read)
                }
            }
            val body = bodyBytes.toString(StandardCharsets.UTF_8.name())
            parseReleaseResponse(body, currentVersion)
        } catch (e: Exception) {
            GitHubReleaseResult.Failure(e.message ?: "Could not reach github.com.")
        } finally {
            connection?.disconnect()
        }
    }
}

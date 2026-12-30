package io.github.introbird.classtrack.domain.feed

import java.net.URL
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed class SetupLinkParseResult {
    data class Valid(
        val manifestUrl: String,
        val host: String
    ) : SetupLinkParseResult()

    data class Invalid(
        val reason: String
    ) : SetupLinkParseResult()
}

/**
 * Pure Kotlin parser for classtrack://setup?manifest=<URL-encoded https URL> links.
 * Rejects missing params, non-HTTPS URLs, double-encoded URLs, and oversized strings.
 */
object SetupLinkParser {

    const val SCHEME = "classtrack"
    const val HOST = "setup"
    const val PARAM_MANIFEST = "manifest"
    const val MAX_RAW_URI_LENGTH = 2048
    const val MAX_MANIFEST_URL_LENGTH = 1500

    fun parse(rawUri: String?): SetupLinkParseResult {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return SetupLinkParseResult.Invalid("Empty setup link.")
        }
        if (trimmed.length > MAX_RAW_URI_LENGTH) {
            return SetupLinkParseResult.Invalid("Setup link is too long.")
        }

        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) {
            return SetupLinkParseResult.Invalid("Not a valid classtrack:// link.")
        }
        val scheme = trimmed.substring(0, schemeSep).lowercase()
        if (scheme != SCHEME) {
            return SetupLinkParseResult.Invalid("Unsupported link scheme.")
        }

        val afterScheme = trimmed.substring(schemeSep + 3)
        val querySep = afterScheme.indexOf('?')
        val rawAuthorityAndPath = if (querySep >= 0) afterScheme.substring(0, querySep) else afterScheme
        val hostPart = rawAuthorityAndPath.substringBefore('/').substringBefore('#').lowercase()
        if (hostPart != HOST) {
            return SetupLinkParseResult.Invalid("Unsupported setup link destination.")
        }
        if (querySep < 0) {
            return SetupLinkParseResult.Invalid("Missing manifest parameter.")
        }

        val queryString = afterScheme.substring(querySep + 1).substringBefore('#')
        val rawManifestValue = queryString
            .split('&')
            .mapNotNull { pair ->
                val eq = pair.indexOf('=')
                if (eq <= 0) null
                else pair.substring(0, eq) to pair.substring(eq + 1)
            }
            .firstOrNull { (k, _) -> k.equals(PARAM_MANIFEST, ignoreCase = true) }
            ?.second
            ?.trim()
            .orEmpty()

        if (rawManifestValue.isEmpty()) {
            return SetupLinkParseResult.Invalid("Missing manifest URL.")
        }

        val decoded = try {
            URLDecoder.decode(rawManifestValue, StandardCharsets.UTF_8.name()).trim()
        } catch (_: Exception) {
            return SetupLinkParseResult.Invalid("Manifest URL could not be decoded.")
        }

        if (decoded.length > MAX_MANIFEST_URL_LENGTH) {
            return SetupLinkParseResult.Invalid("Manifest URL is too long.")
        }

        // Reject double-encoded URLs (e.g. https%3A%2F%2F after one decode pass)
        if (decoded.contains("%3a", ignoreCase = true) && !decoded.startsWith("https://", ignoreCase = true)) {
            return SetupLinkParseResult.Invalid("Manifest URL appears to be double-encoded.")
        }
        if (decoded.startsWith("https%3a", ignoreCase = true) || decoded.startsWith("http%3a", ignoreCase = true)) {
            return SetupLinkParseResult.Invalid("Manifest URL appears to be double-encoded.")
        }

        if (!decoded.startsWith("https://", ignoreCase = true)) {
            return SetupLinkParseResult.Invalid("Only HTTPS manifest URLs are allowed.")
        }

        val parsedUrl = try {
            URL(decoded)
        } catch (_: Exception) {
            return SetupLinkParseResult.Invalid("Manifest URL is malformed.")
        }

        if (!parsedUrl.protocol.equals("https", ignoreCase = true)) {
            return SetupLinkParseResult.Invalid("Only HTTPS manifest URLs are allowed.")
        }

        val manifestHost = parsedUrl.host?.trim()?.lowercase().orEmpty()
        if (manifestHost.isEmpty()) {
            return SetupLinkParseResult.Invalid("Manifest URL is missing a host name.")
        }

        return SetupLinkParseResult.Valid(
            manifestUrl = decoded,
            host = manifestHost
        )
    }
}

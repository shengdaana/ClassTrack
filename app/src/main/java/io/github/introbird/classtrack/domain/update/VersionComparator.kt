package io.github.introbird.classtrack.domain.update

/**
 * Pure Kotlin semantic version comparator for GitHub release tags (e.g. "v1.0.1", "1.2.0").
 */
object VersionComparator {

    data class ParsedVersion(
        val parts: List<Int>,
        val preRelease: String?
    )

    fun parse(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null

        val withoutBuild = cleaned.substringBefore('+').trim()
        if (withoutBuild.isEmpty()) return null

        val dashIndex = withoutBuild.indexOf('-')
        val numericSection = if (dashIndex >= 0) withoutBuild.substring(0, dashIndex) else withoutBuild
        val preRelease = if (dashIndex >= 0) {
            withoutBuild.substring(dashIndex + 1).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

        if (numericSection.isEmpty()) return null
        val rawParts = numericSection.split('.')
        if (rawParts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null

        val parsedParts = rawParts.map { it.toIntOrNull() ?: return null }
        return ParsedVersion(parts = parsedParts, preRelease = preRelease)
    }

    /**
     * Returns positive if [a] > [b], negative if [a] < [b], zero if equal,
     * or null if either string cannot be parsed.
     */
    fun compare(a: String, b: String): Int? {
        val va = parse(a) ?: return null
        val vb = parse(b) ?: return null

        val maxLen = maxOf(va.parts.size, vb.parts.size)
        for (i in 0 until maxLen) {
            val pa = va.parts.getOrElse(i) { 0 }
            val pb = vb.parts.getOrElse(i) { 0 }
            if (pa != pb) return pa.compareTo(pb)
        }

        // Stable release beats pre-release of the same numeric version.
        return when {
            va.preRelease == null && vb.preRelease == null -> 0
            va.preRelease == null -> 1
            vb.preRelease == null -> -1
            else -> va.preRelease.compareTo(vb.preRelease, ignoreCase = true)
        }
    }

    fun isNewer(latest: String, current: String): Boolean {
        val result = compare(latest, current) ?: return false
        return result > 0
    }

    fun normalizeTag(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }
}

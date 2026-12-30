package io.github.introbird.classtrack.domain.details

/**
 * Normalizes subject names for overlay matching:
 * lowercase, trimmed, collapsed whitespace, trailing "posting" stripped.
 */
object SubjectNormalizer {
    private val MULTI_SPACE = Regex("\\s+")
    private val TRAILING_POSTING = Regex("\\s+posting$", RegexOption.IGNORE_CASE)

    fun normalize(raw: String): String {
        val collapsed = raw.trim().replace(MULTI_SPACE, " ")
        val withoutPosting = collapsed.replace(TRAILING_POSTING, "").trim()
        return withoutPosting.lowercase()
    }
}

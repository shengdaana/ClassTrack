package io.github.introbird.classtrack

import io.github.introbird.classtrack.domain.update.GitHubReleaseChecker
import io.github.introbird.classtrack.domain.update.GitHubReleaseResult
import io.github.introbird.classtrack.domain.update.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage6LogicTest {

    @Test
    fun versionComparator_handlesNumericOrderingPrefixAndPreRelease() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("1.10.0", "1.2.9"))
        assertTrue(VersionComparator.isNewer("2.0", "1.9.9"))
        assertFalse(VersionComparator.isNewer("1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("0.9.9", "1.0.0"))
        assertTrue(VersionComparator.isNewer("1.1.0", "1.1.0-beta.1"))
        assertFalse(VersionComparator.isNewer("1.1.0-beta.1", "1.1.0"))
        assertFalse(VersionComparator.isNewer("invalid", "1.0.0"))
        assertNull(VersionComparator.parse("not-a-version"))
    }

    @Test
    fun releaseChecker_throttleRespectsOptInAnd24HourWindow() {
        val now = 10_000_000_000L
        assertFalse(GitHubReleaseChecker.shouldCheck(enabled = false, lastCheckedMillis = 0L, nowMillis = now))
        assertTrue(GitHubReleaseChecker.shouldCheck(enabled = true, lastCheckedMillis = 0L, nowMillis = now))
        assertFalse(
            GitHubReleaseChecker.shouldCheck(
                enabled = true,
                lastCheckedMillis = now - (GitHubReleaseChecker.CHECK_INTERVAL_MS - 1_000L),
                nowMillis = now
            )
        )
        assertTrue(
            GitHubReleaseChecker.shouldCheck(
                enabled = true,
                lastCheckedMillis = now - GitHubReleaseChecker.CHECK_INTERVAL_MS,
                nowMillis = now
            )
        )
    }

    @Test
    fun releaseChecker_enforcesHttpsGithubOnlyUrlsAndParsesJson() {
        assertTrue(GitHubReleaseChecker.isAllowedReleasePageUrl("https://github.com/shengdaana/ClassTrack/releases/tag/v1.1.0"))
        assertFalse(GitHubReleaseChecker.isAllowedReleasePageUrl("http://github.com/shengdaana/ClassTrack/releases"))
        assertFalse(GitHubReleaseChecker.isAllowedReleasePageUrl("https://example.com/evil.apk"))
        assertFalse(GitHubReleaseChecker.isAllowedReleasePageUrl("javascript:alert(1)"))

        val newerBody = """
            {"tag_name": "v1.2.0", "html_url": "https:\/\/github.com\/shengdaana\/ClassTrack\/releases\/tag\/v1.2.0"}
        """.trimIndent()
        val parsedNewer = GitHubReleaseChecker.parseReleaseResponse(newerBody, "1.0.0")
        assertTrue(parsedNewer is GitHubReleaseResult.UpdateAvailable)
        parsedNewer as GitHubReleaseResult.UpdateAvailable
        assertEquals("1.2.0", parsedNewer.latestVersion)
        assertEquals("https://github.com/shengdaana/ClassTrack/releases/tag/v1.2.0", parsedNewer.releasePageUrl)

        val unsafeUrlBody = """
            {"tag_name": "v1.2.0", "html_url": "https://evil.example.org/payload"}
        """.trimIndent()
        val parsedFallback = GitHubReleaseChecker.parseReleaseResponse(unsafeUrlBody, "1.0.0")
        parsedFallback as GitHubReleaseResult.UpdateAvailable
        assertEquals(GitHubReleaseChecker.RELEASES_FALLBACK_URL, parsedFallback.releasePageUrl)

        val sameBody = """{"tag_name": "v1.0.0", "html_url": "https://github.com/shengdaana/ClassTrack/releases/tag/v1.0.0"}"""
        assertTrue(GitHubReleaseChecker.parseReleaseResponse(sameBody, "1.0.0") is GitHubReleaseResult.UpToDate)
    }
}

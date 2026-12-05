package io.github.introbird.classtrack

import io.github.introbird.classtrack.ui.settings.OpenSourceLibraries
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenSourceLicencesTest {

    private fun locateRepoFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("../$relativePath"),
            File("../../$relativePath")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    @Test
    fun activeLibrariesMatchGradleDependenciesAndExcludeCommentedOutOnes() {
        val libs = OpenSourceLibraries.activeLibraries
        assertEquals(8, libs.size)
        assertTrue(libs.all { it.id.isNotBlank() && it.name.isNotBlank() && it.license == "Apache-2.0" })

        val joined = libs.joinToString("\n") { "${it.name} ${it.artifact} ${it.version}" }
        assertTrue(joined.contains("2024.09.00"))
        assertTrue(joined.contains("2.7.0"))
        assertTrue(joined.contains("1.10.2"))
        assertTrue(joined.contains("2.2.10"))

        val forbidden = listOf("firebase", "retrofit", "okhttp", "moshi", "coil", "accompanist", "datastore", "camera")
        forbidden.forEach { unused ->
            assertFalse("Must not list commented-out dependency '$unused'", joined.lowercase().contains(unused))
        }

        val tomlText = locateRepoFile("gradle/libs.versions.toml").readText(Charsets.UTF_8)
        assertTrue(tomlText.contains("composeBom = \"2024.09.00\""))
        assertTrue(tomlText.contains("roomRuntime = \"2.7.0\""))
        assertTrue(tomlText.contains("kotlinxCoroutinesCore = \"1.10.2\""))
        assertTrue(tomlText.contains("kotlin = \"2.2.10\""))
        assertTrue(tomlText.contains("googleDevtoolsKsp = \"2.3.5\""))
    }
}

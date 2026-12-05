package io.github.introbird.classtrack.domain.feed

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

class FeedCache(private val feedsDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "feeds"))

    fun saveManifest(content: String) {
        writeAtomic(manifestFile(), content)
    }

    fun readManifest(): String? {
        val file = manifestFile()
        return if (file.exists()) file.readText(StandardCharsets.UTF_8) else null
    }

    fun saveFeed(kind: FeedKind, programId: String, content: String) {
        writeAtomic(feedFile(kind, programId), content)
    }

    fun readFeed(kind: FeedKind, programId: String): String? {
        val file = feedFile(kind, programId)
        return if (file.exists()) file.readText(StandardCharsets.UTF_8) else null
    }

    fun saveFeedByKey(feedKey: String, content: String) {
        writeAtomic(feedKeyFile(feedKey), content)
    }

    fun readFeedByKey(feedKey: String): String? {
        val file = feedKeyFile(feedKey)
        return if (file.exists()) file.readText(StandardCharsets.UTF_8) else null
    }

    fun deleteFeedByKey(feedKey: String) {
        val file = feedKeyFile(feedKey)
        if (file.exists()) {
            file.delete()
        }
    }

    fun saveFeedForEntry(entry: ManifestFeedEntry, content: String) {
        saveFeedByKey(entry.feedKey, content)
    }

    fun readFeedForEntry(entry: ManifestFeedEntry): String? {
        readFeedByKey(entry.feedKey)?.let { return it }
        if (entry.cleanLabel == null) {
            readFeed(entry.kind, entry.programId)?.let { return it }
        }
        return null
    }

    fun readFeedsForProgramAndGlobal(kind: FeedKind, programId: String): List<String> {
        val keys = listOf(scopeKey(programId), "shared").distinct()
        return keys.mapNotNull { key ->
            val file = feedFile(kind, key)
            if (file.exists()) file.readText(StandardCharsets.UTF_8) else null
        }
    }

    fun scopeKey(programId: String): String {
        return if (ParsedManifest.isGlobalProgram(programId)) "shared" else programId.trim()
    }

    fun clearAll() {
        if (feedsDir.exists()) {
            feedsDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun manifestFile(): File = File(feedsDir, "manifest.csv")

    private fun feedFile(kind: FeedKind, programId: String): File {
        val safeProgram = sanitize(scopeKey(programId))
        return File(feedsDir, "${kind.wireName}_$safeProgram.csv")
    }

    private fun feedKeyFile(feedKey: String): File {
        val prefix = sanitize(feedKey.substringBefore('|')).ifEmpty { "feed" }
        val hash = sha256Hex(feedKey).take(20)
        return File(feedsDir, "fk_${prefix}_$hash.csv")
    }

    private fun sanitize(input: String): String {
        return input.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun writeAtomic(target: File, content: String) {
        if (!feedsDir.exists()) {
            feedsDir.mkdirs()
        }
        val temp = File(feedsDir, "${target.name}.tmp")
        temp.writeText(ManifestParser.stripBom(content), StandardCharsets.UTF_8)
        if (target.exists()) {
            target.delete()
        }
        if (!temp.renameTo(target)) {
            target.writeText(ManifestParser.stripBom(content), StandardCharsets.UTF_8)
            temp.delete()
        }
    }
}

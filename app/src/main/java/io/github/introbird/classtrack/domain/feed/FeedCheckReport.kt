package io.github.introbird.classtrack.domain.feed

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class IgnoredRowNotice(
    val rowNumber: Int,
    val reason: String
)

data class StageTimingsMs(
    val fetchMs: Long = 0L,
    val parseMs: Long = 0L,
    val mergeMs: Long = 0L,
    val dbWriteMs: Long = 0L,
    val totalMs: Long = 0L
) {
    fun formatSummaryLine(): String {
        return "Timings: fetch ${fetchMs}ms · parse ${parseMs}ms · merge ${mergeMs}ms · db ${dbWriteMs}ms · total ${totalMs}ms"
    }
}

data class FeedDiagnosticEntry(
    val feedLabel: String,
    val feedKind: String,
    val hostOnly: String = "",
    val httpStatus: Int? = null,
    val redirectCount: Int = 0,
    val bytesDownloaded: Int = 0,
    val rowsParsed: Int = 0,
    val ignoredRows: List<IgnoredRowNotice> = emptyList(),
    val installedVersion: Int? = null,
    val manifestVersion: Int? = null,
    val outcome: String
)

data class FeedCheckReport(
    val checkedAtMillis: Long,
    val triggerLabel: String,
    val summaryLine: String,
    val manifestWarnings: List<String> = emptyList(),
    val entries: List<FeedDiagnosticEntry> = emptyList(),
    val timingsMs: StageTimingsMs? = null
) {
    fun toShareableText(): String {
        val timestamp = if (checkedAtMillis > 0L) {
            Instant.ofEpochMilli(checkedAtMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault()))
        } else {
            "Not checked yet"
        }
        return buildString {
            appendLine("ClassTrack Feed Check Report")
            appendLine("Checked: $timestamp ($triggerLabel)")
            appendLine("Summary: $summaryLine")
            timingsMs?.let { appendLine(it.formatSummaryLine()) }
            if (manifestWarnings.isNotEmpty()) {
                appendLine()
                appendLine("Manifest warnings (${manifestWarnings.size}):")
                manifestWarnings.forEach { appendLine("- $it") }
            }
            if (entries.isNotEmpty()) {
                appendLine()
                appendLine("Feeds:")
                entries.forEach { entry ->
                    val statusPart = entry.httpStatus?.let { "HTTP $it" } ?: "Not fetched"
                    val redirectPart = if (entry.redirectCount > 0) " · ${entry.redirectCount} redirects" else ""
                    val sizePart = formatBytes(entry.bytesDownloaded)
                    val versionPart = buildString {
                        if (entry.installedVersion != null || entry.manifestVersion != null) {
                            append(" · v${entry.installedVersion ?: 0} -> v${entry.manifestVersion ?: 0}")
                        }
                    }
                    val hostPart = entry.hostOnly.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                    appendLine("- ${entry.feedLabel}: ${entry.outcome} ($statusPart$redirectPart · $sizePart · ${entry.rowsParsed} parsed, ${entry.ignoredRows.size} ignored$versionPart$hostPart)")
                    entry.ignoredRows.take(5).forEach { ignored ->
                        val rowPrefix = if (ignored.rowNumber > 0) "Row ${ignored.rowNumber}: " else ""
                        appendLine("    * $rowPrefix${ignored.reason}")
                    }
                    if (entry.ignoredRows.size > 5) {
                        appendLine("    * +${entry.ignoredRows.size - 5} more ignored row(s)")
                    }
                }
            }
        }.trimEnd()
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("checkedAtMillis", checkedAtMillis)
        root.put("triggerLabel", triggerLabel)
        root.put("summaryLine", summaryLine)
        if (timingsMs != null) {
            root.put(
                "timingsMs",
                JSONObject().apply {
                    put("fetchMs", timingsMs.fetchMs)
                    put("parseMs", timingsMs.parseMs)
                    put("mergeMs", timingsMs.mergeMs)
                    put("dbWriteMs", timingsMs.dbWriteMs)
                    put("totalMs", timingsMs.totalMs)
                }
            )
        }
        root.put("manifestWarnings", JSONArray().apply {
            manifestWarnings.forEach { put(it) }
        })
        root.put("entries", JSONArray().apply {
            entries.forEach { entry ->
                put(
                    JSONObject().apply {
                        put("feedLabel", entry.feedLabel)
                        put("feedKind", entry.feedKind)
                        put("hostOnly", entry.hostOnly)
                        if (entry.httpStatus != null) {
                            put("httpStatus", entry.httpStatus)
                        } else {
                            put("httpStatus", JSONObject.NULL)
                        }
                        put("redirectCount", entry.redirectCount)
                        put("bytesDownloaded", entry.bytesDownloaded)
                        put("rowsParsed", entry.rowsParsed)
                        if (entry.installedVersion != null) {
                            put("installedVersion", entry.installedVersion)
                        } else {
                            put("installedVersion", JSONObject.NULL)
                        }
                        if (entry.manifestVersion != null) {
                            put("manifestVersion", entry.manifestVersion)
                        } else {
                            put("manifestVersion", JSONObject.NULL)
                        }
                        put("outcome", entry.outcome)
                        put("ignoredRows", JSONArray().apply {
                            entry.ignoredRows.forEach { ignored ->
                                put(
                                    JSONObject().apply {
                                        put("rowNumber", ignored.rowNumber)
                                        put("reason", ignored.reason)
                                    }
                                )
                            }
                        })
                    }
                )
            }
        })
        return root.toString()
    }

    companion object {
        fun formatBytes(bytes: Int): String {
            return when {
                bytes <= 0 -> "0 B"
                bytes < 1024 -> "$bytes B"
                bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
                else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            }
        }

        fun fromJson(raw: String?): FeedCheckReport? {
            if (raw.isNullOrBlank()) return null
            return try {
                val root = JSONObject(raw)
                val timingsObj = root.optJSONObject("timingsMs")
                val timings = timingsObj?.let {
                    StageTimingsMs(
                        fetchMs = it.optLong("fetchMs", 0L),
                        parseMs = it.optLong("parseMs", 0L),
                        mergeMs = it.optLong("mergeMs", 0L),
                        dbWriteMs = it.optLong("dbWriteMs", 0L),
                        totalMs = it.optLong("totalMs", 0L)
                    )
                }
                val warningsArr = root.optJSONArray("manifestWarnings") ?: JSONArray()
                val warnings = buildList {
                    for (i in 0 until warningsArr.length()) {
                        val item = warningsArr.optString(i).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
                val entriesArr = root.optJSONArray("entries") ?: JSONArray()
                val entries = buildList {
                    for (i in 0 until entriesArr.length()) {
                        val obj = entriesArr.optJSONObject(i) ?: continue
                        val ignoredArr = obj.optJSONArray("ignoredRows") ?: JSONArray()
                        val ignored = buildList {
                            for (j in 0 until ignoredArr.length()) {
                                val igObj = ignoredArr.optJSONObject(j) ?: continue
                                add(
                                    IgnoredRowNotice(
                                        rowNumber = igObj.optInt("rowNumber", 0),
                                        reason = igObj.optString("reason", "Invalid row")
                                    )
                                )
                            }
                        }
                        add(
                            FeedDiagnosticEntry(
                                feedLabel = obj.optString("feedLabel", "Feed"),
                                feedKind = obj.optString("feedKind", ""),
                                hostOnly = obj.optString("hostOnly", ""),
                                httpStatus = if (obj.isNull("httpStatus")) null else obj.optInt("httpStatus"),
                                redirectCount = obj.optInt("redirectCount", 0),
                                bytesDownloaded = obj.optInt("bytesDownloaded", 0),
                                rowsParsed = obj.optInt("rowsParsed", 0),
                                ignoredRows = ignored,
                                installedVersion = if (obj.isNull("installedVersion")) null else obj.optInt("installedVersion"),
                                manifestVersion = if (obj.isNull("manifestVersion")) null else obj.optInt("manifestVersion"),
                                outcome = obj.optString("outcome", "")
                            )
                        )
                    }
                }
                FeedCheckReport(
                    checkedAtMillis = root.optLong("checkedAtMillis", 0L),
                    triggerLabel = root.optString("triggerLabel", "Check"),
                    summaryLine = root.optString("summaryLine", ""),
                    manifestWarnings = warnings,
                    entries = entries,
                    timingsMs = timings
                )
            } catch (_: Exception) {
                null
            }
        }

        fun sanitizeReason(rawReason: String): String {
            // Strip any accidental long CSV payloads or URLs from error descriptions
            val collapsed = rawReason.replace('\n', ' ').replace('\r', ' ').trim()
            return if (collapsed.length > 140) collapsed.take(137) + "..." else collapsed
        }
    }
}

data class FeedCheckHistoryEntry(
    val checkedAtMillis: Long,
    val triggerLabel: String,
    val outcomeSummary: String,
    val durationMs: Long = 0L
) {
    fun toJsonObject(): JSONObject {
        return JSONObject().apply {
            put("checkedAtMillis", checkedAtMillis)
            put("triggerLabel", triggerLabel)
            put("outcomeSummary", outcomeSummary)
            put("durationMs", durationMs)
        }
    }

    companion object {
        fun fromJsonObject(obj: JSONObject): FeedCheckHistoryEntry? {
            val checkedAt = obj.optLong("checkedAtMillis", 0L)
            if (checkedAt <= 0L) return null
            val trigger = obj.optString("triggerLabel", "Check").ifBlank { "Check" }
            val outcome = obj.optString("outcomeSummary", "").ifBlank { "Checked" }
            val duration = obj.optLong("durationMs", 0L).coerceAtLeast(0L)
            return FeedCheckHistoryEntry(
                checkedAtMillis = checkedAt,
                triggerLabel = trigger,
                outcomeSummary = outcome,
                durationMs = duration
            )
        }
    }
}

object FeedCheckHistoryCodec {
    fun encode(
        entries: List<FeedCheckHistoryEntry>,
        maxEntries: Int = FeedConfig.MAX_CHECK_HISTORY_ENTRIES
    ): String {
        val arr = JSONArray()
        entries.take(maxEntries).forEach { arr.put(it.toJsonObject()) }
        return arr.toString()
    }

    fun decode(
        raw: String?,
        maxEntries: Int = FeedConfig.MAX_CHECK_HISTORY_ENTRIES
    ): List<FeedCheckHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    if (size >= maxEntries) break
                    val obj = arr.optJSONObject(i) ?: continue
                    val parsed = FeedCheckHistoryEntry.fromJsonObject(obj) ?: continue
                    add(parsed)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

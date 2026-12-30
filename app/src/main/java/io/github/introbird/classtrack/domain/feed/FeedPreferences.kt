package io.github.introbird.classtrack.domain.feed

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

data class CachedFeedDescriptor(
    val feedKey: String,
    val kind: FeedKind,
    val programId: String,
    val label: String?,
    val version: Int
)

class FeedPreferences(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(FeedConfig.PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun getRawManifestUrl(): String {
        return prefs.getString(FeedConfig.KEY_MANIFEST_URL, FeedConfig.DEFAULT_MANIFEST_URL)
            ?: FeedConfig.DEFAULT_MANIFEST_URL
    }

    fun getResolvedManifestUrl(): String? {
        return FeedConfig.resolveManifestUrl(getRawManifestUrl())
    }

    fun setManifestUrl(url: String) {
        val normalized = url.trim().ifEmpty { FeedConfig.DEFAULT_MANIFEST_URL }
        prefs.edit().putString(FeedConfig.KEY_MANIFEST_URL, normalized).apply()
    }

    fun getInstalledVersion(kind: FeedKind): Int {
        return prefs.getInt(versionKey(kind), 0)
    }

    fun setInstalledVersion(kind: FeedKind, version: Int) {
        prefs.edit().putInt(versionKey(kind), version).apply()
    }

    fun getInstalledVersion(kind: FeedKind, programScope: String): Int {
        val scopedKey = scopedVersionKey(kind, programScope)
        return if (prefs.contains(scopedKey)) {
            prefs.getInt(scopedKey, 0)
        } else {
            0
        }
    }

    fun setInstalledVersion(kind: FeedKind, programScope: String, version: Int) {
        prefs.edit()
            .putInt(scopedVersionKey(kind, programScope), version)
            .putInt(versionKey(kind), version)
            .apply()
    }

    fun getInstalledVersionForEntry(entry: ManifestFeedEntry): Int {
        val keyPref = feedKeyPrefKey(entry.feedKey)
        if (prefs.contains(keyPref)) {
            return prefs.getInt(keyPref, 0)
        }
        if (entry.cleanLabel == null) {
            if (entry.kind == FeedKind.ANNOUNCEMENT || entry.kind == FeedKind.ASSIGNMENT) {
                val scoped = scopedVersionKey(entry.kind, entry.programId)
                if (prefs.contains(scoped)) {
                    return prefs.getInt(scoped, 0)
                }
            }
            val legacyKey = versionKey(entry.kind)
            if (prefs.contains(legacyKey)) {
                return prefs.getInt(legacyKey, 0)
            }
        }
        return 0
    }

    fun setInstalledVersionForKey(feedKey: String, version: Int, legacyKind: FeedKind? = null) {
        val editor = prefs.edit().putInt(feedKeyPrefKey(feedKey), version)
        if (legacyKind != null) {
            editor.putInt(versionKey(legacyKind), version)
        }
        editor.apply()
    }

    fun removeInstalledVersionForKey(feedKey: String) {
        prefs.edit().remove(feedKeyPrefKey(feedKey)).apply()
    }

    fun getKnownFeedKeys(): Set<String> {
        return prefs.getStringSet(FeedConfig.KEY_KNOWN_FEED_KEYS, emptySet()).orEmpty().toSet()
    }

    fun setKnownFeedKeys(keys: Set<String>) {
        prefs.edit().putStringSet(FeedConfig.KEY_KNOWN_FEED_KEYS, keys).apply()
    }

    fun getFeedDescriptors(): List<CachedFeedDescriptor> {
        val raw = prefs.getString(FeedConfig.KEY_FEED_DESCRIPTORS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val kind = FeedKind.fromWireName(obj.optString("kind")) ?: continue
                    val feedKey = obj.optString("feedKey").trim()
                    if (feedKey.isEmpty()) continue
                    add(
                        CachedFeedDescriptor(
                            feedKey = feedKey,
                            kind = kind,
                            programId = obj.optString("programId"),
                            label = obj.optString("label").takeIf { it.isNotBlank() },
                            version = obj.optInt("version", 0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveFeedDescriptors(descriptors: List<CachedFeedDescriptor>) {
        val arr = JSONArray()
        descriptors.distinctBy { it.feedKey }.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("feedKey", d.feedKey)
                    put("kind", d.kind.wireName)
                    put("programId", d.programId)
                    put("label", d.label.orEmpty())
                    put("version", d.version)
                }
            )
        }
        prefs.edit().putString(FeedConfig.KEY_FEED_DESCRIPTORS_JSON, arr.toString()).apply()
    }

    fun upsertFeedDescriptor(descriptor: CachedFeedDescriptor) {
        val merged = LinkedHashMap<String, CachedFeedDescriptor>()
        getFeedDescriptors().forEach { merged[it.feedKey] = it }
        merged[descriptor.feedKey] = descriptor
        saveFeedDescriptors(merged.values.toList())
    }

    fun resetInstalledVersions() {
        val editor = prefs.edit()
            .remove(FeedConfig.KEY_INSTALLED_TIMETABLE_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_PATTERN_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_ROTATION_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_CHANGES_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_FA_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_NOCLASS_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_ANNOUNCEMENT_VERSION)
            .remove(FeedConfig.KEY_INSTALLED_ASSIGNMENT_VERSION)
            .remove(FeedConfig.KEY_KNOWN_FEED_KEYS)
            .remove(FeedConfig.KEY_FEED_DESCRIPTORS_JSON)
        prefs.all.keys
            .filter {
                it.startsWith(FeedConfig.KEY_INSTALLED_FEED_KEY_VERSION_PREFIX) ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_ANNOUNCEMENT_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_ASSIGNMENT_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_TIMETABLE_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_PATTERN_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_ROTATION_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_CHANGES_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_FA_VERSION}_") ||
                    it.startsWith("${FeedConfig.KEY_INSTALLED_NOCLASS_VERSION}_")
            }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    fun getLastCheckTime(): Long {
        return prefs.getLong(FeedConfig.KEY_LAST_CHECK_TIME, 0L)
    }

    fun setLastCheckTime(timestampMillis: Long) {
        prefs.edit().putLong(FeedConfig.KEY_LAST_CHECK_TIME, timestampMillis).apply()
    }

    fun getLastSuccessfulCheckTime(): Long {
        val stored = prefs.getLong(FeedConfig.KEY_LAST_SUCCESSFUL_CHECK_TIME, 0L)
        return if (stored > 0L) stored else getLastCheckTime()
    }

    fun setLastSuccessfulCheckTime(timestampMillis: Long) {
        prefs.edit().putLong(FeedConfig.KEY_LAST_SUCCESSFUL_CHECK_TIME, timestampMillis).apply()
    }

    fun getLastFailedCheckTime(): Long {
        return prefs.getLong(FeedConfig.KEY_LAST_FAILED_CHECK_TIME, 0L)
    }

    fun setLastFailedCheckTime(timestampMillis: Long) {
        prefs.edit().putLong(FeedConfig.KEY_LAST_FAILED_CHECK_TIME, timestampMillis).apply()
    }

    fun getLastUpdatedTime(): Long {
        return prefs.getLong(FeedConfig.KEY_LAST_UPDATED_TIME, 0L)
    }

    fun setLastUpdatedTime(timestampMillis: Long) {
        prefs.edit().putLong(FeedConfig.KEY_LAST_UPDATED_TIME, timestampMillis).apply()
    }

    fun isAutoUpdateEnabled(): Boolean {
        return prefs.getBoolean(FeedConfig.KEY_AUTO_UPDATE, true)
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(FeedConfig.KEY_AUTO_UPDATE, enabled).apply()
    }

    fun isNotifyAnnouncementsEnabled(): Boolean {
        return prefs.getBoolean(FeedConfig.KEY_NOTIFY_ANNOUNCEMENTS, false)
    }

    fun setNotifyAnnouncementsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(FeedConfig.KEY_NOTIFY_ANNOUNCEMENTS, enabled).apply()
    }

    fun getReadAnnouncementIds(): Set<String> {
        return prefs.getStringSet(FeedConfig.KEY_READ_ANNOUNCEMENT_IDS, emptySet()).orEmpty().toSet()
    }

    fun markAnnouncementRead(announcementId: String) {
        markAnnouncementsRead(listOf(announcementId))
    }

    fun markAnnouncementsRead(announcementIds: Collection<String>): Set<String> {
        if (announcementIds.isEmpty()) return getReadAnnouncementIds()
        val updated = HashSet(getReadAnnouncementIds())
        var changed = false
        for (rawId in announcementIds) {
            val cleanId = rawId.trim()
            if (cleanId.isNotEmpty() && updated.add(cleanId)) {
                changed = true
            }
        }
        if (changed) {
            prefs.edit().putStringSet(FeedConfig.KEY_READ_ANNOUNCEMENT_IDS, updated).apply()
        }
        return updated
    }

    fun getKnownAnnouncementIds(): Set<String> {
        return prefs.getStringSet(FeedConfig.KEY_KNOWN_ANNOUNCEMENT_IDS, emptySet()).orEmpty().toSet()
    }

    fun recordKnownAnnouncementIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = HashSet(getKnownAnnouncementIds())
        var changed = false
        for (id in ids) {
            val clean = id.trim()
            if (clean.isNotEmpty() && updated.add(clean)) {
                changed = true
            }
        }
        if (changed) {
            prefs.edit().putStringSet(FeedConfig.KEY_KNOWN_ANNOUNCEMENT_IDS, updated).apply()
        }
    }

    fun getNotifiedAnnouncementIds(): Set<String> {
        return prefs.getStringSet(FeedConfig.KEY_NOTIFIED_ANNOUNCEMENT_IDS, emptySet()).orEmpty().toSet()
    }

    fun recordNotifiedAnnouncementIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val updated = HashSet(getNotifiedAnnouncementIds())
        var changed = false
        for (id in ids) {
            val clean = id.trim()
            if (clean.isNotEmpty() && updated.add(clean)) {
                changed = true
            }
        }
        if (changed) {
            prefs.edit().putStringSet(FeedConfig.KEY_NOTIFIED_ANNOUNCEMENT_IDS, updated).apply()
        }
    }

    fun hasMigratedBuiltInForProgram(programId: String): Boolean {
        return prefs.getBoolean("${FeedConfig.KEY_PROGRAM_MIGRATED_PREFIX}$programId", false)
    }

    fun markBuiltInMigratedForProgram(programId: String) {
        prefs.edit().putBoolean("${FeedConfig.KEY_PROGRAM_MIGRATED_PREFIX}$programId", true).apply()
    }

    fun getLastCheckReport(): FeedCheckReport? {
        val raw = prefs.getString(FeedConfig.KEY_LAST_CHECK_REPORT_JSON, null)
        return FeedCheckReport.fromJson(raw)
    }

    fun saveLastCheckReport(report: FeedCheckReport, appendHistory: Boolean = true) {
        val editor = prefs.edit().putString(FeedConfig.KEY_LAST_CHECK_REPORT_JSON, report.toJson())
        if (appendHistory && report.checkedAtMillis > 0L) {
            val entry = FeedCheckHistoryEntry(
                checkedAtMillis = report.checkedAtMillis,
                triggerLabel = report.triggerLabel,
                outcomeSummary = report.summaryLine.ifBlank { "Checked" },
                durationMs = report.timingsMs?.totalMs ?: 0L
            )
            val updated = (listOf(entry) + getCheckHistory()).take(FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
            editor.putString(
                FeedConfig.KEY_CHECK_HISTORY_JSON,
                FeedCheckHistoryCodec.encode(updated, FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
            )
        }
        editor.apply()
    }

    fun getCheckHistory(): List<FeedCheckHistoryEntry> {
        val raw = prefs.getString(FeedConfig.KEY_CHECK_HISTORY_JSON, null)
        return FeedCheckHistoryCodec.decode(raw, FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
    }

    fun recordCheckHistoryEntry(entry: FeedCheckHistoryEntry) {
        if (entry.checkedAtMillis <= 0L) return
        val updated = (listOf(entry) + getCheckHistory()).take(FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
        prefs.edit()
            .putString(
                FeedConfig.KEY_CHECK_HISTORY_JSON,
                FeedCheckHistoryCodec.encode(updated, FeedConfig.MAX_CHECK_HISTORY_ENTRIES)
            )
            .apply()
    }

    fun getCheckFrequency(): FeedCheckFrequency {
        return FeedCheckFrequency.fromPrefValue(
            prefs.getString(FeedConfig.KEY_CHECK_FREQUENCY, FeedCheckFrequency.A_FEW_TIMES_A_DAY.prefValue)
        )
    }

    fun setCheckFrequency(frequency: FeedCheckFrequency) {
        prefs.edit().putString(FeedConfig.KEY_CHECK_FREQUENCY, frequency.prefValue).apply()
    }

    fun isBatteryHintDismissed(): Boolean {
        return prefs.getBoolean(FeedConfig.KEY_BATTERY_HINT_DISMISSED, false)
    }

    fun setBatteryHintDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(FeedConfig.KEY_BATTERY_HINT_DISMISSED, dismissed).apply()
    }

    fun getNextScheduledSyncMillis(): Long {
        return prefs.getLong(FeedConfig.KEY_NEXT_SCHEDULED_SYNC_MS, 0L)
    }

    fun setNextScheduledSyncMillis(timestampMillis: Long) {
        prefs.edit().putLong(FeedConfig.KEY_NEXT_SCHEDULED_SYNC_MS, timestampMillis).apply()
    }

    fun isNotifyScheduleChangesEnabled(): Boolean {
        return prefs.getBoolean(FeedConfig.KEY_NOTIFY_SCHEDULE_CHANGES, true)
    }

    fun setNotifyScheduleChangesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(FeedConfig.KEY_NOTIFY_SCHEDULE_CHANGES, enabled).apply()
    }

    fun getAlertedChangeFingerprints(): Set<String> {
        return prefs.getStringSet(FeedConfig.KEY_ALERTED_CHANGE_FINGERPRINTS, emptySet()).orEmpty().toSet()
    }

    fun recordAlertedChangeFingerprints(fingerprints: Collection<String>) {
        if (fingerprints.isEmpty()) return
        val updated = HashSet(getAlertedChangeFingerprints())
        var changed = false
        for (fp in fingerprints) {
            val clean = fp.trim()
            if (clean.isNotEmpty() && updated.add(clean)) {
                changed = true
            }
        }
        // Keep bounded history so prefs stay compact across semesters
        val capped = if (updated.size > 400) updated.toList().takeLast(300).toSet() else updated
        if (changed || capped.size != updated.size) {
            prefs.edit().putStringSet(FeedConfig.KEY_ALERTED_CHANGE_FINGERPRINTS, capped).apply()
        }
    }

    private fun scopedVersionKey(kind: FeedKind, programScope: String): String {
        val normalized = if (ParsedManifest.isGlobalProgram(programScope)) "shared" else programScope.trim().lowercase()
        return "${versionKey(kind)}_$normalized"
    }

    private fun feedKeyPrefKey(feedKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(feedKey.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return "${FeedConfig.KEY_INSTALLED_FEED_KEY_VERSION_PREFIX}$digest"
    }

    private fun versionKey(kind: FeedKind): String = when (kind) {
        FeedKind.TIMETABLE -> FeedConfig.KEY_INSTALLED_TIMETABLE_VERSION
        FeedKind.PATTERN -> FeedConfig.KEY_INSTALLED_PATTERN_VERSION
        FeedKind.ROTATION -> FeedConfig.KEY_INSTALLED_ROTATION_VERSION
        FeedKind.CHANGES -> FeedConfig.KEY_INSTALLED_CHANGES_VERSION
        FeedKind.FA -> FeedConfig.KEY_INSTALLED_FA_VERSION
        FeedKind.NOCLASS -> FeedConfig.KEY_INSTALLED_NOCLASS_VERSION
        FeedKind.ANNOUNCEMENT -> FeedConfig.KEY_INSTALLED_ANNOUNCEMENT_VERSION
        FeedKind.ASSIGNMENT -> FeedConfig.KEY_INSTALLED_ASSIGNMENT_VERSION
    }
}

package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.BuildConfig

enum class FeedCheckFrequency(
    val prefValue: String,
    val label: String,
    val description: String
) {
    EVERY_HOUR(
        prefValue = "every_hour",
        label = "Every hour",
        description = "Check once an hour with 0–10 min spread"
    ),
    EVERY_2_HOURS(
        prefValue = "every_2_hours",
        label = "Every 2 hours",
        description = "Check every 2 hours with 0–10 min spread"
    ),
    A_FEW_TIMES_A_DAY(
        prefValue = "a_few_times_a_day",
        label = "A few times a day",
        description = "Check a few times a day (~02:00, 07:00, 13:00, 19:00)"
    ),
    NIGHTLY_ONLY(
        prefValue = "nightly_only",
        label = "Nightly only",
        description = "Check once nightly around 02:00"
    );

    companion object {
        fun fromPrefValue(raw: String?): FeedCheckFrequency {
            return entries.firstOrNull { it.prefValue == raw?.trim() } ?: A_FEW_TIMES_A_DAY
        }
    }
}

object FeedConfig {
    const val MANIFEST_URL = "MANIFEST_URL"
    val DEFAULT_MANIFEST_URL: String = BuildConfig.DEFAULT_MANIFEST_URL
    const val PREFS_NAME = "student_utility_prefs"

    const val KEY_MANIFEST_URL = "manifest_url"
    const val KEY_INSTALLED_TIMETABLE_VERSION = "installed_version_timetable"
    const val KEY_INSTALLED_PATTERN_VERSION = "installed_version_pattern"
    const val KEY_INSTALLED_ROTATION_VERSION = "installed_version_rotation"
    const val KEY_INSTALLED_CHANGES_VERSION = "installed_version_changes"
    const val KEY_INSTALLED_FA_VERSION = "installed_version_fa"
    const val KEY_INSTALLED_NOCLASS_VERSION = "installed_version_noclass"
    const val KEY_INSTALLED_ANNOUNCEMENT_VERSION = "installed_version_announcement"
    const val KEY_INSTALLED_ASSIGNMENT_VERSION = "installed_version_assignment"
    const val KEY_INSTALLED_FEED_KEY_VERSION_PREFIX = "installed_feed_ver_"
    const val KEY_KNOWN_FEED_KEYS = "known_feed_keys"
    const val KEY_FEED_DESCRIPTORS_JSON = "feed_descriptors_json"
    const val KEY_READ_ANNOUNCEMENT_IDS = "read_announcement_ids"
    const val KEY_KNOWN_ANNOUNCEMENT_IDS = "known_announcement_ids"
    const val KEY_NOTIFIED_ANNOUNCEMENT_IDS = "notified_announcement_ids"
    const val KEY_NOTIFY_ANNOUNCEMENTS = "notify_announcements"
    const val KEY_NOTIFY_SCHEDULE_CHANGES = "notify_schedule_changes"
    const val KEY_ALERTED_CHANGE_FINGERPRINTS = "alerted_schedule_change_fingerprints"
    const val KEY_LAST_CHECK_TIME = "last_check_time"
    const val KEY_LAST_SUCCESSFUL_CHECK_TIME = "last_successful_check_time"
    const val KEY_LAST_FAILED_CHECK_TIME = "last_failed_check_time"
    const val KEY_LAST_UPDATED_TIME = "last_updated_time"
    const val KEY_NEXT_SCHEDULED_SYNC_MS = "next_scheduled_sync_ms"
    const val KEY_AUTO_UPDATE = "auto_update"
    const val KEY_PROGRAM_MIGRATED_PREFIX = "feed_migrated_"
    const val KEY_LAST_CHECK_REPORT_JSON = "last_check_report_json"
    const val KEY_CHECK_HISTORY_JSON = "feed_check_history_json"
    const val MAX_CHECK_HISTORY_ENTRIES = 30
    const val KEY_CHECK_FREQUENCY = "feed_check_frequency"
    const val KEY_BATTERY_HINT_DISMISSED = "battery_optimization_hint_dismissed"

    const val CONNECT_TIMEOUT_MS = 10_000
    const val READ_TIMEOUT_MS = 10_000
    const val MAX_DOWNLOAD_BYTES = 2 * 1024 * 1024 // 2 MB

    fun resolveManifestUrl(storedUrl: String?): String? {
        val candidate = storedUrl?.trim()
        if (candidate.isNullOrBlank() || candidate == MANIFEST_URL || candidate == DEFAULT_MANIFEST_URL) {
            return null
        }
        return candidate.takeIf { it.startsWith("https://", ignoreCase = true) }
    }

    fun isManifestConfigured(storedUrl: String?): Boolean = resolveManifestUrl(storedUrl) != null

    fun displayManifestUrl(storedUrl: String?): String {
        val trimmed = storedUrl?.trim()
        return if (trimmed.isNullOrBlank() || trimmed == MANIFEST_URL || trimmed == DEFAULT_MANIFEST_URL) {
            "Not set up"
        } else {
            trimmed
        }
    }

    fun isUpdateAvailable(manifestVersion: Int, installedVersion: Int): Boolean {
        return manifestVersion > installedVersion
    }
}

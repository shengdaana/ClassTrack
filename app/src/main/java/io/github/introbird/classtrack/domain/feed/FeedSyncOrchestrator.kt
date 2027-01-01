package io.github.introbird.classtrack.domain.feed

import android.content.Context
import androidx.room.withTransaction
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.notifications.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

data class FeedUpdateProposal(
    val programId: String,
    val batchCode: String,
    val manifest: ParsedManifest,
    val manifestRaw: String,
    val timetableMergePlan: FeedMergePlan?,
    val targetTimetableVersion: Int?,
    val faFeedRaw: String? = null,
    val faTargetVersion: Int? = null,
    val noClassFeedRaw: String? = null,
    val noClassTargetVersion: Int? = null,
    val faEventsToInsert: List<TimetableEvent> = emptyList(),
    val faEventsToUpdate: List<TimetableEvent> = emptyList(),
    val faEventsToDelete: List<TimetableEvent> = emptyList(),
    val noClassHolidaysToInsert: List<AcademicHoliday> = emptyList(),
    val noClassHolidayIdsToDelete: List<String> = emptyList(),
    val faChangeCount: Int = 0,
    val noClassChangeCount: Int = 0,
    val changesMergePlan: ChangesFeedMergePlan? = null,
    val pendingRawFeedsByKey: Map<String, String> = emptyMap(),
    val pendingVersionsByKey: Map<String, Int> = emptyMap(),
    val pendingLegacyKindVersions: Map<FeedKind, Int> = emptyMap(),
    val pendingDescriptors: List<CachedFeedDescriptor> = emptyList(),
    val removedFeedKeys: Set<String> = emptySet(),
    val updatedKnownFeedKeys: Set<String>? = null
) {
    val timetableDiff: FeedDiffSummary?
        get() = timetableMergePlan?.diff

    val changesCount: Int
        get() = changesMergePlan?.totalChanges ?: 0

    val totalChanges: Int
        get() = (timetableMergePlan?.diff?.totalChanges ?: 0) + faChangeCount + noClassChangeCount + changesCount

    val requiresSafetyConfirmation: Boolean
        get() = timetableMergePlan?.diff?.requiresSafetyConfirmation == true

    val summaryText: String
        get() {
            val parts = mutableListOf<String>()
            val diff = timetableMergePlan?.diff
            if (diff != null && diff.totalChanges > 0) {
                parts.add("${diff.added} added, ${diff.updated} updated, ${diff.cancelled} cancelled")
            }
            if (changesCount > 0) {
                parts.add("$changesCount overrides")
            }
            if (faChangeCount > 0) {
                parts.add("$faChangeCount FA")
            }
            if (noClassChangeCount > 0) {
                parts.add("$noClassChangeCount no-class days")
            }
            return if (parts.isEmpty()) "No schedule changes" else parts.joinToString(" · ")
        }
}

sealed class FeedCheckOutcome {
    data object NotConfigured : FeedCheckOutcome()
    data object Skipped : FeedCheckOutcome()
    data object UpToDate : FeedCheckOutcome()
    data class Error(
        val message: String,
        val isOffline: Boolean = false
    ) : FeedCheckOutcome()
    data class NeedsConfirmation(
        val proposal: FeedUpdateProposal,
        val newUnreadAnnouncements: Int = 0,
        val assignmentChanges: Int = 0,
        val newAnnouncementItems: List<FeedAnnouncement> = emptyList()
    ) : FeedCheckOutcome()
    data class AppliedSilently(
        val totalChanges: Int,
        val summaryText: String,
        val newUnreadAnnouncements: Int = 0,
        val assignmentChanges: Int = 0,
        val timetableChanges: Int = 0,
        val newAnnouncementItems: List<FeedAnnouncement> = emptyList()
    ) : FeedCheckOutcome()
}

data class ProgramFeedLoadResult(
    val usedFeed: Boolean,
    val insertedCount: Int,
    val keptEditedCount: Int,
    val programs: List<TimetableProgram>,
    val errorMessage: String? = null,
    val diagnosticReport: String? = null
)

data class ManifestSetupResult(
    val isSuccess: Boolean,
    val normalizedUrl: String,
    val hostOnly: String,
    val programs: List<TimetableProgram> = emptyList(),
    val errorMessage: String? = null,
    val diagnosticReport: String? = null
)

data class OfflineCsvImportSummary(
    val classesImported: Int = 0,
    val changesApplied: Int = 0,
    val holidaysImported: Int = 0,
    val announcementsImported: Int = 0,
    val assignmentsImported: Int = 0,
    val batchesFound: Int = 0,
    val hasManifest: Boolean = false,
    val warnings: List<String> = emptyList()
) {
    val totalItems: Int
        get() = classesImported + changesApplied + holidaysImported + announcementsImported + assignmentsImported + batchesFound

    fun toNoticeText(): String {
        val parts = mutableListOf<String>()
        if (classesImported > 0) parts.add("$classesImported classes")
        if (changesApplied > 0) parts.add("$changesApplied changes")
        if (holidaysImported > 0) parts.add("$holidaysImported no-class days")
        if (announcementsImported > 0) parts.add("$announcementsImported announcements")
        if (assignmentsImported > 0) parts.add("$assignmentsImported assignments")
        if (batchesFound > 0) parts.add("$batchesFound batches")
        if (hasManifest) parts.add("manifest loaded")
        return if (parts.isEmpty()) "No valid rows found in selected files."
        else "Imported " + parts.joinToString(", ")
    }
}

private data class AdditiveFeedSyncResult(
    val newUnreadAnnouncements: Int = 0,
    val newAnnouncementItems: List<FeedAnnouncement> = emptyList(),
    val announcementFilesUpdated: Int = 0,
    val assignmentChanges: Int = 0,
    val errorMessage: String? = null,
    val isOfflineError: Boolean = false,
    val diagnosticEntries: List<FeedDiagnosticEntry> = emptyList()
) {
    val totalChanges: Int
        get() = newUnreadAnnouncements + assignmentChanges

    fun buildSummaryText(): String {
        val parts = mutableListOf<String>()
        if (newUnreadAnnouncements > 0) {
            val unit = if (newUnreadAnnouncements == 1) "new announcement" else "new announcements"
            parts.add("$newUnreadAnnouncements $unit")
        } else if (announcementFilesUpdated > 0) {
            parts.add("announcements refreshed")
        }
        if (assignmentChanges > 0) {
            val unit = if (assignmentChanges == 1) "assignment updated" else "assignments updated"
            parts.add("$assignmentChanges $unit")
        }
        return parts.joinToString(" · ")
    }
}

class FeedSyncOrchestrator(
    private val context: Context,
    private val downloader: FeedDownloader = FeedDownloader(),
    private val cache: FeedCache = FeedCache(context),
    private val feedPrefs: FeedPreferences = FeedPreferences(context)
) {
    private val appPrefs = context.getSharedPreferences(FeedConfig.PREFS_NAME, Context.MODE_PRIVATE)
    private val db = AppDatabase.getInstance(context)

    fun loadCachedPrograms(): List<TimetableProgram> {
        val raw = cache.readManifest() ?: return emptyList()
        val parsed = ManifestParser.parse(raw)
        return FeedCatalogResolver.resolvePrograms(parsed)
    }

    fun getCachedManifest(): ParsedManifest? {
        val raw = cache.readManifest() ?: return null
        return ManifestParser.parse(raw)
    }

    fun loadActiveCachedAnnouncements(
        programId: String,
        batchCode: String,
        today: java.time.LocalDate = java.time.LocalDate.now()
    ): List<FeedAnnouncement> {
        val labelledFiles = readCachedLabelledCsvs(FeedKind.ANNOUNCEMENT, programId)
        if (labelledFiles.isEmpty()) return emptyList()
        val parsedAll = labelledFiles.flatMap { (label, raw) ->
            AnnouncementFeedParser.parse(
                csvContent = raw,
                batchCode = batchCode,
                feedLabel = label
            ).announcements
        }
        return AnnouncementFeedParser.filterAndSort(
            announcements = parsedAll,
            batchCode = batchCode,
            today = today
        )
    }

    fun loadCachedAssignmentPostedByMap(programId: String): Map<String, String> {
        val labelledFiles = readCachedLabelledCsvs(FeedKind.ASSIGNMENT, programId)
        return AssignmentFeedParser.extractPostedByMapWithLabels(labelledFiles)
    }

    suspend fun refreshCatalogFromNetwork(): List<TimetableProgram> = withContext(Dispatchers.IO) {
        val manifestUrl = feedPrefs.getResolvedManifestUrl() ?: return@withContext loadCachedPrograms()
        val result = downloader.downloadAndValidate(manifestUrl) { content ->
            val parsed = ManifestParser.parse(content)
            parsed.programs.isNotEmpty() || parsed.feeds.isNotEmpty()
        }
        if (result is FeedDownloadResult.Success) {
            cache.saveManifest(result.content)
            feedPrefs.setLastCheckTime(System.currentTimeMillis())
            FeedCatalogResolver.resolvePrograms(ManifestParser.parse(result.content))
        } else {
            loadCachedPrograms()
        }
    }

    suspend fun loadProgramFromFeedIfAvailable(
        programId: String,
        batchCode: String,
        isProgramSwitch: Boolean,
        onProgress: (FirstSetupProgressEvent) -> Unit = {}
    ): ProgramFeedLoadResult = withContext(Dispatchers.IO) {
        val totalStart = System.currentTimeMillis()
        val cachedManifestRaw = cache.readManifest()
        val manifest = cachedManifestRaw?.let { raw ->
            withContext(Dispatchers.Default) { ManifestParser.parse(raw) }
        }
        val cachedPrograms = manifest?.let { FeedCatalogResolver.resolvePrograms(it) }.orEmpty()
        if (manifest == null) {
            return@withContext ProgramFeedLoadResult(
                usedFeed = false,
                insertedCount = 0,
                keptEditedCount = 0,
                programs = cachedPrograms
            )
        }

        val now = System.currentTimeMillis()
        val relevant = if (TimetableRegistry.isCustomCsv(programId)) {
            relevantScheduleEntries(manifest, programId)
        } else {
            manifest.allRelevantFeedsFor(programId)
        }
        val scheduleEntries = relevantScheduleEntries(manifest, programId)
        val changesEntries = if (!TimetableRegistry.isCustomCsv(programId)) manifest.feedsFor(FeedKind.CHANGES, programId) else emptyList()
        val faEntries = if (!TimetableRegistry.isCustomCsv(programId)) manifest.feedsFor(FeedKind.FA, programId) else emptyList()
        val noClassEntries = if (!TimetableRegistry.isCustomCsv(programId)) manifest.feedsFor(FeedKind.NOCLASS, programId) else emptyList()
        val announcementEntries = if (!TimetableRegistry.isCustomCsv(programId)) manifest.feedsFor(FeedKind.ANNOUNCEMENT, programId) else emptyList()
        val assignmentEntries = if (!TimetableRegistry.isCustomCsv(programId)) manifest.feedsFor(FeedKind.ASSIGNMENT, programId) else emptyList()

        val allEntries = scheduleEntries + changesEntries + faEntries + noClassEntries + announcementEntries + assignmentEntries
        val totalToFetch = allEntries.size
        onProgress(
            FirstSetupProgressEvent(
                step = FirstSetupStep.DOWNLOADING_FEEDS,
                completedFeeds = 0,
                totalFeeds = totalToFetch,
                currentFeedName = allEntries.firstOrNull()?.displayName.orEmpty()
            )
        )

        val fetchStart = System.currentTimeMillis()
        val fetchedMap = downloadEntriesConcurrently(
            entries = allEntries,
            forceDownloadIfVersionIncreased = true,
            useCacheWhenUpToDate = true,
            onProgress = onProgress
        )
        val fetchMs = System.currentTimeMillis() - fetchStart

        var errorMessage: String? = null
        val diagnosticEntries = mutableListOf<FeedDiagnosticEntry>()
        for (entry in scheduleEntries) {
            val res = fetchedMap[entry.feedKey]
            if (res?.rawCsv == null && res?.errorReason != null && errorMessage == null) {
                errorMessage = "${entry.displayName}: ${res.errorReason}"
            }
        }
        if (errorMessage != null && scheduleEntries.any { fetchedMap[it.feedKey]?.rawCsv != null }.not()) {
            allEntries.forEach { entry ->
                val res = fetchedMap[entry.feedKey]
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res?.metadata?.hostOnly ?: FeedDownloader.extractHostOnly(entry.url),
                        httpStatus = res?.metadata?.httpStatus,
                        redirectCount = res?.metadata?.redirectCount ?: 0,
                        bytesDownloaded = res?.metadata?.bytesDownloaded ?: 0,
                        installedVersion = res?.installedVersion,
                        manifestVersion = entry.version,
                        outcome = res?.errorReason?.let { "Failed: $it" } ?: "Skipped"
                    )
                )
            }
            val report = FeedCheckReport(
                checkedAtMillis = now,
                triggerLabel = "Initial setup",
                summaryLine = errorMessage,
                manifestWarnings = (manifest.warnings + manifest.errors).distinct(),
                entries = diagnosticEntries,
                timingsMs = StageTimingsMs(
                    fetchMs = fetchMs,
                    totalMs = System.currentTimeMillis() - totalStart
                )
            )
            feedPrefs.saveLastCheckReport(report)
            return@withContext ProgramFeedLoadResult(
                usedFeed = false,
                insertedCount = 0,
                keptEditedCount = 0,
                programs = cachedPrograms,
                errorMessage = errorMessage,
                diagnosticReport = report.toShareableText()
            )
        }

        onProgress(
            FirstSetupProgressEvent(
                step = FirstSetupStep.BUILDING_SCHEDULE,
                completedFeeds = totalToFetch,
                totalFeeds = totalToFetch
            )
        )

        // Read existing DB rows concurrently on IO before off-thread parse/merge
        val dbReadResults = coroutineScope {
            val eventsDef = async { db.timetableEventDao().getAllEvents().first() }
            val changesDef = async { db.timetableChangeDao().getAllChangesList() }
            val holidaysDef = async { db.academicHolidayDao().getAllHolidays().first() }
            val assignmentsDef = async { db.assignmentDao().getAllAssignments().first() }
            Tuple4(eventsDef.await(), changesDef.await(), holidaysDef.await(), assignmentsDef.await())
        }
        val existingEvents = dbReadResults.first
        val existingChanges = dbReadResults.second
        val existingHolidays = dbReadResults.third
        val existingAssignments = dbReadResults.fourth

        val parseStart = System.currentTimeMillis()
        val parsedBundle = withContext(Dispatchers.Default) {
            val scheduleByKey = LinkedHashMap<String, List<TimetableEvent>>()
            val scheduleVersions = mutableListOf<Triple<ManifestFeedEntry, Int, Boolean>>()
            for (entry in scheduleEntries) {
                val res = fetchedMap[entry.feedKey] ?: continue
                val raw = res.rawCsv
                if (raw == null) {
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = entry.kind.wireName,
                            hostOnly = res.metadata.hostOnly,
                            httpStatus = res.metadata.httpStatus,
                            redirectCount = res.metadata.redirectCount,
                            bytesDownloaded = res.metadata.bytesDownloaded,
                            installedVersion = res.installedVersion,
                            manifestVersion = entry.version,
                            outcome = res.errorReason?.let { "Failed: $it" } ?: "Skipped"
                        )
                    )
                    continue
                }
                val parsed = MultiFeedSyncHelper.parseScheduleEntry(entry, raw, programId, batchCode, now)
                if (parsed.limitError != null) {
                    if (errorMessage == null) errorMessage = parsed.limitError
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = entry.kind.wireName,
                            hostOnly = res.metadata.hostOnly,
                            httpStatus = res.metadata.httpStatus,
                            redirectCount = res.metadata.redirectCount,
                            bytesDownloaded = res.metadata.bytesDownloaded,
                            installedVersion = res.installedVersion,
                            manifestVersion = entry.version,
                            outcome = "Failed: ${parsed.limitError}"
                        )
                    )
                    continue
                }
                scheduleByKey[entry.feedKey] = parsed.events
                val isSingleLegacy = entry.cleanLabel == null && scheduleEntries.count { it.kind == entry.kind } == 1
                scheduleVersions.add(Triple(entry, entry.version, isSingleLegacy))
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.events.size,
                        ignoredRows = parsed.errors.map { IgnoredRowNotice(it.lineNumber, FeedCheckReport.sanitizeReason(it.errorMessage)) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = if (res.wasDownloaded) "Downloaded (${parsed.events.size} classes)" else "Cached (${parsed.events.size} classes)"
                    )
                )
            }

            val changesByKey = LinkedHashMap<String, List<io.github.introbird.classtrack.data.model.TimetableChange>>()
            val versionedOtherKeys = mutableListOf<Triple<ManifestFeedEntry, Int, FeedKind?>>()
            for (entry in changesEntries) {
                val res = fetchedMap[entry.feedKey] ?: continue
                val raw = res.rawCsv ?: continue
                val parsed = ChangesFeedParser.parse(raw, programId, entry.feedKey, now)
                if (parsed.limitError == null) {
                    changesByKey[entry.feedKey] = parsed.changes
                    versionedOtherKeys.add(Triple(entry, entry.version, null))
                }
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.changes.size,
                        ignoredRows = parsed.errors.map { parseLinePrefixedError(it) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = if (parsed.limitError != null) "Failed: ${parsed.limitError}" else if (res.wasDownloaded) "Downloaded (${parsed.changes.size})" else "Cached (${parsed.changes.size})"
                    )
                )
            }

            val faByKey = LinkedHashMap<String, List<TimetableEvent>>()
            for (entry in faEntries) {
                val res = fetchedMap[entry.feedKey] ?: continue
                val raw = res.rawCsv ?: continue
                val parsed = FaFeedParser.parse(raw, programId, batchCode, entry.cleanLabel, entry.feedKey, now)
                if (parsed.limitError == null) {
                    faByKey[entry.feedKey] = parsed.events
                    val legacy = if (entry.cleanLabel == null && faEntries.size == 1) FeedKind.FA else null
                    versionedOtherKeys.add(Triple(entry, entry.version, legacy))
                }
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.events.size,
                        ignoredRows = parsed.errors.map { IgnoredRowNotice(it.lineNumber, FeedCheckReport.sanitizeReason(it.errorMessage)) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = if (parsed.limitError != null) "Failed: ${parsed.limitError}" else if (res.wasDownloaded) "Downloaded (${parsed.events.size})" else "Cached (${parsed.events.size})"
                    )
                )
            }

            val parsedNoClassList = mutableListOf<NoClassParseResult>()
            for (entry in noClassEntries) {
                val res = fetchedMap[entry.feedKey] ?: continue
                val raw = res.rawCsv ?: continue
                val parsed = NoClassFeedParser.parse(raw, feedLabel = entry.cleanLabel)
                if (parsed.limitError == null) {
                    parsedNoClassList.add(parsed)
                    val legacy = if (entry.cleanLabel == null && noClassEntries.size == 1) FeedKind.NOCLASS else null
                    versionedOtherKeys.add(Triple(entry, entry.version, legacy))
                }
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.holidays.size,
                        ignoredRows = parsed.errors.map { parseLinePrefixedError(it) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = if (parsed.limitError != null) "Failed: ${parsed.limitError}" else if (res.wasDownloaded) "Downloaded (${parsed.holidays.size})" else "Cached (${parsed.holidays.size})"
                    )
                )
            }

            val parsedAnnouncementsAll = mutableListOf<FeedAnnouncement>()
            for (entry in announcementEntries) {
                val res = fetchedMap[entry.feedKey] ?: continue
                val raw = res.rawCsv ?: continue
                val parsed = AnnouncementFeedParser.parse(csvContent = raw, batchCode = batchCode, feedLabel = entry.cleanLabel)
                if (parsed.limitError == null) {
                    parsedAnnouncementsAll.addAll(parsed.announcements)
                    versionedOtherKeys.add(Triple(entry, entry.version, null))
                }
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.announcements.size,
                        ignoredRows = parsed.errors.map { parseLinePrefixedError(it) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = if (parsed.limitError != null) "Failed: ${parsed.limitError}" else if (res.wasDownloaded) "Downloaded (${parsed.announcements.size})" else "Cached (${parsed.announcements.size})"
                    )
                )
            }

            val parsedAssignmentEntries = mutableListOf<FeedAssignmentEntry>()
            var assignmentDownloadFailed = false
            val failedAssignmentFeedKeys = mutableSetOf<String>()
            for (entry in assignmentEntries) {
                val res = fetchedMap[entry.feedKey]
                val raw = res?.rawCsv
                if (res == null || raw == null || res.errorReason != null) {
                    assignmentDownloadFailed = true
                    failedAssignmentFeedKeys.add(entry.feedKey)
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = entry.kind.wireName,
                            hostOnly = res?.metadata?.hostOnly ?: FeedDownloader.extractHostOnly(entry.url),
                            httpStatus = res?.metadata?.httpStatus,
                            redirectCount = res?.metadata?.redirectCount ?: 0,
                            bytesDownloaded = res?.metadata?.bytesDownloaded ?: 0,
                            installedVersion = res?.installedVersion,
                            manifestVersion = entry.version,
                            outcome = res?.errorReason?.let { "Failed: $it" } ?: "Skipped"
                        )
                    )
                    continue
                }
                val parsed = AssignmentFeedParser.parse(csvContent = raw, batchCode = batchCode, feedLabel = entry.cleanLabel)
                var failReason: String? = null
                if (parsed.isValidPayload) {
                    parsedAssignmentEntries.addAll(parsed.entries)
                    versionedOtherKeys.add(Triple(entry, entry.version, null))
                } else {
                    assignmentDownloadFailed = true
                    failedAssignmentFeedKeys.add(entry.feedKey)
                    failReason = parsed.limitError
                        ?: parsed.errors.firstOrNull()
                        ?: "Invalid assignment CSV content."
                }
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = entry.displayName,
                        feedKind = entry.kind.wireName,
                        hostOnly = res.metadata.hostOnly,
                        httpStatus = res.metadata.httpStatus,
                        redirectCount = res.metadata.redirectCount,
                        bytesDownloaded = res.metadata.bytesDownloaded,
                        rowsParsed = parsed.entries.size,
                        ignoredRows = parsed.errors.map { parseLinePrefixedError(it) },
                        installedVersion = res.installedVersion,
                        manifestVersion = entry.version,
                        outcome = when {
                            failReason != null -> "Failed: $failReason"
                            res.wasDownloaded -> "Downloaded (${parsed.entries.size})"
                            else -> "Cached (${parsed.entries.size})"
                        }
                    )
                )
            }

            ProgramLoadParseBundle(
                scheduleByKey = scheduleByKey,
                scheduleVersions = scheduleVersions,
                changesByKey = changesByKey,
                faByKey = faByKey,
                parsedNoClassList = parsedNoClassList,
                activeAnnouncements = AnnouncementFeedParser.filterAndSort(parsedAnnouncementsAll, batchCode),
                parsedAssignmentEntries = parsedAssignmentEntries,
                assignmentDownloadFailed = assignmentDownloadFailed,
                failedAssignmentFeedKeys = failedAssignmentFeedKeys,
                versionedOtherKeys = versionedOtherKeys
            )
        }
        val parseMs = System.currentTimeMillis() - parseStart

        val mergeStart = System.currentTimeMillis()
        val mergeBundle = withContext(Dispatchers.Default) {
            val timetablePlan = if (parsedBundle.scheduleByKey.isNotEmpty()) {
                FeedMergeEngine.planMultiFeedTimetableMerge(
                    existingEvents = existingEvents,
                    incomingEventsByFeedKey = parsedBundle.scheduleByKey,
                    activeFeedKeys = scheduleEntries.map { it.feedKey }.toSet(),
                    removedFeedKeys = emptySet(),
                    programId = programId,
                    migrateBuiltin = true,
                    isProgramSwitch = isProgramSwitch,
                    now = now
                )
            } else {
                null
            }

            // Simulate post-timetable events so FA merge doesn't clash or double-query DB
            val eventsAfterTimetable = if (timetablePlan != null) {
                val deleteIds = timetablePlan.eventsToDelete.map { it.id }.toSet()
                val updatedById = timetablePlan.eventsToUpdate.associateBy { it.id }
                existingEvents
                    .filter { it.id !in deleteIds }
                    .map { updatedById[it.id] ?: it } + timetablePlan.eventsToInsert
            } else {
                existingEvents
            }

            val changePlan = if (!TimetableRegistry.isCustomCsv(programId)) {
                FeedMergeEngine.planChangesMerge(
                    existingChanges = existingChanges,
                    incomingByFeedKey = parsedBundle.changesByKey,
                    activeChangeFeedKeys = changesEntries.map { it.feedKey }.toSet(),
                    removedChangeFeedKeys = emptySet()
                )
            } else {
                null
            }

            val faPlan = if (parsedBundle.faByKey.isNotEmpty()) {
                FeedMergeEngine.planMultiFeedFaMerge(
                    existingEvents = eventsAfterTimetable,
                    incomingFaByFeedKey = parsedBundle.faByKey,
                    activeFaFeedKeys = faEntries.map { it.feedKey }.toSet(),
                    removedFaFeedKeys = emptySet(),
                    programId = programId,
                    isProgramSwitch = isProgramSwitch,
                    now = now
                )
            } else {
                null
            }

            val (noClassDeleteIds, noClassInsert) = if (parsedBundle.parsedNoClassList.isNotEmpty()) {
                val mergedHolidays = NoClassFeedParser.mergeByPrecedence(parsedBundle.parsedNoClassList)
                val existingFeedHolidays = existingHolidays.filter { NoClassFeedParser.isFeedNoClassHoliday(it) }
                val existingById = existingFeedHolidays.associateBy { it.id }
                val incomingById = mergedHolidays.associateBy { it.id }
                val del = existingFeedHolidays.filter { it.id !in incomingById || incomingById[it.id] != it }.map { it.id }
                val ins = mergedHolidays.filter { existingById[it.id] != it }
                del to ins
            } else {
                emptyList<String>() to emptyList()
            }

            val assignmentPlan = if (!TimetableRegistry.isCustomCsv(programId) &&
                !parsedBundle.assignmentDownloadFailed &&
                (parsedBundle.parsedAssignmentEntries.isNotEmpty() || assignmentEntries.isNotEmpty())
            ) {
                FeedMergeEngine.planAssignmentMerge(
                    existingAssignments = existingAssignments,
                    incomingEntries = parsedBundle.parsedAssignmentEntries,
                    now = now
                )
            } else {
                null
            }

            ProgramLoadMergeBundle(
                timetablePlan = timetablePlan,
                changePlan = changePlan,
                faPlan = faPlan,
                noClassDeleteIds = noClassDeleteIds,
                noClassInsert = noClassInsert,
                assignmentPlan = assignmentPlan
            )
        }
        val mergeMs = System.currentTimeMillis() - mergeStart

        val dbWriteStart = System.currentTimeMillis()
        db.withTransaction {
            val eventDao = db.timetableEventDao()
            mergeBundle.timetablePlan?.let { plan ->
                if (plan.eventsToDelete.isNotEmpty()) eventDao.deleteEvents(plan.eventsToDelete)
                if (plan.eventsToUpdate.isNotEmpty()) eventDao.updateEvents(plan.eventsToUpdate)
                if (plan.eventsToInsert.isNotEmpty()) eventDao.insertEvents(plan.eventsToInsert)
            }
            mergeBundle.changePlan?.let { changePlan ->
                val changeDao = db.timetableChangeDao()
                if (changePlan.feedKeysToDelete.isNotEmpty()) changeDao.deleteByFeedKeys(changePlan.feedKeysToDelete.toList())
                if (changePlan.changesToUpsert.isNotEmpty()) changeDao.upsertAll(changePlan.changesToUpsert)
            }
            mergeBundle.faPlan?.let { faPlan ->
                if (faPlan.eventsToDelete.isNotEmpty()) eventDao.deleteEvents(faPlan.eventsToDelete)
                if (faPlan.eventsToUpdate.isNotEmpty()) eventDao.updateEvents(faPlan.eventsToUpdate)
                if (faPlan.eventsToInsert.isNotEmpty()) eventDao.insertEvents(faPlan.eventsToInsert)
            }
            if (mergeBundle.noClassDeleteIds.isNotEmpty()) {
                db.academicHolidayDao().deleteHolidaysByIds(mergeBundle.noClassDeleteIds)
            }
            if (mergeBundle.noClassInsert.isNotEmpty()) {
                db.academicHolidayDao().insertHolidays(mergeBundle.noClassInsert)
            }
            mergeBundle.assignmentPlan?.let { aPlan ->
                if (aPlan.totalChanges > 0) {
                    val assignmentDao = db.assignmentDao()
                    if (aPlan.itemsToDelete.isNotEmpty()) assignmentDao.deleteAssignments(aPlan.itemsToDelete)
                    if (aPlan.itemsToUpdate.isNotEmpty()) assignmentDao.updateAssignments(aPlan.itemsToUpdate)
                    if (aPlan.itemsToInsert.isNotEmpty()) assignmentDao.insertAssignments(aPlan.itemsToInsert)
                }
            }
            DuplicateFeedEventCleaner.cleanDatabase(eventDao)
        }
        val dbWriteMs = System.currentTimeMillis() - dbWriteStart

        val removedAssignments = mergeBundle.assignmentPlan?.itemsToDelete.orEmpty()
        if (removedAssignments.isNotEmpty()) {
            ReminderScheduler.cancelForRemovedAssignments(context, removedAssignments)
        }

        // Persist cached CSV payloads, feed versions, descriptors & check report
        allEntries.forEach { entry ->
            if (entry.feedKey in parsedBundle.failedAssignmentFeedKeys) return@forEach
            val res = fetchedMap[entry.feedKey] ?: return@forEach
            if (res.wasDownloaded && res.rawCsv != null) {
                cache.saveFeedForEntry(entry, res.rawCsv)
            }
        }
        parsedBundle.scheduleVersions.forEach { (entry, version, isSingleLegacy) ->
            feedPrefs.setInstalledVersionForKey(
                feedKey = entry.feedKey,
                version = version,
                legacyKind = if (isSingleLegacy) entry.kind else null
            )
        }
        parsedBundle.versionedOtherKeys.forEach { (entry, version, legacyKind) ->
            feedPrefs.setInstalledVersionForKey(
                feedKey = entry.feedKey,
                version = version,
                legacyKind = legacyKind
            )
        }
        if (parsedBundle.scheduleByKey.isNotEmpty()) {
            feedPrefs.markBuiltInMigratedForProgram(programId)
        }
        if (parsedBundle.activeAnnouncements.isNotEmpty()) {
            feedPrefs.recordKnownAnnouncementIds(parsedBundle.activeAnnouncements.map { it.id })
        }
        saveDescriptorsAndKnownKeys(relevant)
        feedPrefs.setLastCheckTime(now)
        val didApplyInitialData = parsedBundle.scheduleByKey.isNotEmpty() ||
            (mergeBundle.faPlan?.diff?.totalChanges ?: 0) > 0 ||
            (mergeBundle.changePlan?.totalChanges ?: 0) > 0 ||
            mergeBundle.noClassInsert.isNotEmpty() ||
            (mergeBundle.assignmentPlan?.totalChanges ?: 0) > 0 ||
            parsedBundle.activeAnnouncements.isNotEmpty()
        if (didApplyInitialData) {
            feedPrefs.setLastUpdatedTime(now)
        }

        val totalMs = System.currentTimeMillis() - totalStart
        val insertedCount = mergeBundle.timetablePlan?.eventsToInsert?.size ?: 0
        val keptEditedCount = mergeBundle.timetablePlan?.diff?.keptEdited ?: 0
        val report = FeedCheckReport(
            checkedAtMillis = now,
            triggerLabel = "Initial setup",
            summaryLine = "Loaded ${parsedBundle.scheduleByKey.values.sumOf { it.size }} classes",
            manifestWarnings = (manifest.warnings + manifest.errors).distinct(),
            entries = diagnosticEntries,
            timingsMs = StageTimingsMs(
                fetchMs = fetchMs,
                parseMs = parseMs,
                mergeMs = mergeMs,
                dbWriteMs = dbWriteMs,
                totalMs = totalMs
            )
        )
        feedPrefs.saveLastCheckReport(report)

        ProgramFeedLoadResult(
            usedFeed = parsedBundle.scheduleByKey.isNotEmpty(),
            insertedCount = insertedCount,
            keptEditedCount = keptEditedCount,
            programs = cachedPrograms,
            errorMessage = errorMessage,
            diagnosticReport = report.toShareableText()
        )
    }

    suspend fun refilterCachedFeedForBatchIfNeeded(
        programId: String,
        batchCode: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (TimetableRegistry.isCustomCsv(programId)) return@withContext false
        val manifest = getCachedManifest() ?: return@withContext false
        val now = System.currentTimeMillis()
        var existingEvents = db.timetableEventDao().getAllEvents().first()
        var didUpdate = false

        val scheduleEntries = relevantScheduleEntries(manifest, programId)
        val hasFeedEvents = existingEvents.any { it.originSource == FeedMergeEngine.ORIGIN_FEED_TIMETABLE }
        if (hasFeedEvents || scheduleEntries.isNotEmpty()) {
            val incomingByKey = LinkedHashMap<String, List<TimetableEvent>>()
            for (entry in scheduleEntries) {
                val rawCsv = resolveEntryCsvOrDownload(entry) ?: continue
                val parsed = MultiFeedSyncHelper.parseScheduleEntry(entry, rawCsv, programId, batchCode, now)
                if (parsed.limitError == null) {
                    incomingByKey[entry.feedKey] = parsed.events
                }
            }
            if (incomingByKey.isNotEmpty()) {
                val plan = FeedMergeEngine.planMultiFeedTimetableMerge(
                    existingEvents = existingEvents,
                    incomingEventsByFeedKey = incomingByKey,
                    activeFeedKeys = scheduleEntries.map { it.feedKey }.toSet(),
                    removedFeedKeys = emptySet(),
                    programId = programId,
                    migrateBuiltin = true,
                    isProgramSwitch = true,
                    now = now
                )
                applyTimetableMergePlan(plan)
                didUpdate = true
                existingEvents = db.timetableEventDao().getAllEvents().first()
            }
        }

        val faEntries = manifest.feedsFor(FeedKind.FA, programId)
        val hasFaEvents = existingEvents.any { it.originSource == FaTopicCodec.ORIGIN_FA_FEED }
        if (hasFaEvents || faEntries.isNotEmpty()) {
            val faIncoming = LinkedHashMap<String, List<TimetableEvent>>()
            for (entry in faEntries) {
                val rawFa = resolveEntryCsvOrDownload(entry) ?: continue
                val parsedFa = FaFeedParser.parse(
                    csvContent = rawFa,
                    programId = programId,
                    batchCode = batchCode,
                    feedLabel = entry.cleanLabel,
                    feedKey = entry.feedKey,
                    now = now
                )
                if (parsedFa.limitError == null) {
                    faIncoming[entry.feedKey] = parsedFa.events
                }
            }
            if (faIncoming.isNotEmpty()) {
                val faPlan = FeedMergeEngine.planMultiFeedFaMerge(
                    existingEvents = existingEvents,
                    incomingFaByFeedKey = faIncoming,
                    activeFaFeedKeys = faEntries.map { it.feedKey }.toSet(),
                    removedFaFeedKeys = emptySet(),
                    programId = programId,
                    isProgramSwitch = true,
                    now = now
                )
                applyTimetableMergePlan(faPlan)
                didUpdate = true
            }
        }

        val assignmentEntries = manifest.feedsFor(FeedKind.ASSIGNMENT, programId)
        val cachedAssignments = assignmentEntries.mapNotNull { entry ->
            cache.readFeedForEntry(entry)?.let { entry.cleanLabel to it }
        }
        val effectiveCached = if (cachedAssignments.isNotEmpty()) {
            cachedAssignments
        } else {
            cache.readFeedsForProgramAndGlobal(FeedKind.ASSIGNMENT, programId).map { null to it }
        }
        if (effectiveCached.isNotEmpty()) {
            val parsedAssignments = effectiveCached.map { (label, raw) ->
                AssignmentFeedParser.parse(csvContent = raw, batchCode = batchCode, feedLabel = label)
            }
            if (parsedAssignments.all { it.isValidPayload }) {
                val incomingAssignments = parsedAssignments.flatMap { it.entries }
                val existingAssignments = db.assignmentDao().getAllAssignments().first()
                val assignmentPlan = FeedMergeEngine.planAssignmentMerge(
                    existingAssignments = existingAssignments,
                    incomingEntries = incomingAssignments,
                    now = now
                )
                if (assignmentPlan.totalChanges > 0) {
                    applyAssignmentMergePlan(assignmentPlan)
                    didUpdate = true
                }
            }
        }

        if (DuplicateFeedEventCleaner.cleanDatabase(db.timetableEventDao()) > 0) {
            didUpdate = true
        }

        didUpdate
    }

    suspend fun runScheduledSync(): FeedCheckOutcome {
        val savedProgramId = appPrefs.getString(KEY_PROGRAM_ID, null).orEmpty()
        val resolvedProgramId = savedProgramId.ifBlank {
            loadCachedPrograms().firstOrNull { it.isAvailable }?.id ?: "*"
        }
        val batchCode = appPrefs.getString(KEY_BATCH, null).orEmpty()
        return checkForUpdates(
            programId = resolvedProgramId,
            batchCode = batchCode,
            isManual = false
        )
    }

    suspend fun resetDownloadedFeedsAndReload(
        programId: String,
        batchCode: String
    ): FeedCheckOutcome = withContext(Dispatchers.IO) {
        val removedFeedAssignments = db.withTransaction {
            val eventDao = db.timetableEventDao()
            eventDao.deleteUneditedEventsByOriginSource(FeedMergeEngine.ORIGIN_FEED_TIMETABLE)
            eventDao.deleteUneditedEventsByOriginSource(FaTopicCodec.ORIGIN_FA_FEED)
            eventDao.deleteUneditedEventsByOriginSource(CompositeScheduleEngine.ORIGIN_FEED_CHANGE)
            db.timetableChangeDao().deleteAll()

            val holidayDao = db.academicHolidayDao()
            val feedHolidayIds = holidayDao.getAllHolidays().first()
                .filter { NoClassFeedParser.isFeedNoClassHoliday(it) }
                .map { it.id }
            if (feedHolidayIds.isNotEmpty()) {
                holidayDao.deleteHolidaysByIds(feedHolidayIds)
            }

            val assignmentDao = db.assignmentDao()
            val feedAssignments = assignmentDao.getAllAssignments().first()
                .filter { AssignmentFeedParser.isFeedAssignment(it) }
            if (feedAssignments.isNotEmpty()) {
                assignmentDao.deleteAssignments(feedAssignments)
            }
            feedAssignments
        }
        if (removedFeedAssignments.isNotEmpty()) {
            ReminderScheduler.cancelForRemovedAssignments(context, removedFeedAssignments)
        }
        cache.clearAll()
        feedPrefs.resetInstalledVersions()
        checkForUpdates(
            programId = programId,
            batchCode = batchCode,
            isManual = true,
            trigger = CheckTrigger.SETTINGS_MANUAL,
            bypassCache = true,
            skipConfirmation = true
        )
    }

    suspend fun checkForUpdates(
        programId: String,
        batchCode: String,
        isManual: Boolean,
        trigger: CheckTrigger = if (isManual) CheckTrigger.SETTINGS_MANUAL else CheckTrigger.BACKGROUND,
        bypassCache: Boolean = (trigger == CheckTrigger.PULL_TO_REFRESH),
        skipConfirmation: Boolean = false
    ): FeedCheckOutcome = withContext(Dispatchers.IO) {
        DuplicateFeedEventCleaner.cleanCancelledFaEvents(db.timetableEventDao())
        val isInteractive = trigger == CheckTrigger.SETTINGS_MANUAL || trigger == CheckTrigger.PULL_TO_REFRESH
        val triggerLabel = triggerLabel(trigger)
        val totalStart = System.currentTimeMillis()
        val manifestUrl = feedPrefs.getResolvedManifestUrl()
        if (manifestUrl == null) {
            if (isInteractive) {
                feedPrefs.saveLastCheckReport(
                    FeedCheckReport(
                        checkedAtMillis = totalStart,
                        triggerLabel = triggerLabel,
                        summaryLine = "Updates aren't set up yet"
                    )
                )
            }
            return@withContext if (isInteractive) FeedCheckOutcome.NotConfigured else FeedCheckOutcome.Skipped
        }

        if (trigger == CheckTrigger.BACKGROUND && !feedPrefs.isAutoUpdateEnabled()) {
            return@withContext FeedCheckOutcome.Skipped
        }

        val manifestFetchStart = System.currentTimeMillis()
        val manifestDownload = downloader.downloadAndValidate(manifestUrl) { content ->
            content.lineSequence().any { it.contains(',') }
        }
        var fetchMs = System.currentTimeMillis() - manifestFetchStart
        val manifestRaw = when (manifestDownload) {
            is FeedDownloadResult.Success -> manifestDownload.content
            is FeedDownloadResult.Failure -> {
                val meta = manifestDownload.metadata
                val failedAt = System.currentTimeMillis()
                val plainReason = FeedFailureReasonFormatter.toPlainReason(
                    rawReason = manifestDownload.reason,
                    httpStatus = meta.httpStatus
                )
                feedPrefs.setLastFailedCheckTime(failedAt)
                feedPrefs.saveLastCheckReport(
                    FeedCheckReport(
                        checkedAtMillis = failedAt,
                        triggerLabel = triggerLabel,
                        summaryLine = plainReason,
                        entries = listOf(
                            FeedDiagnosticEntry(
                                feedLabel = "Manifest",
                                feedKind = "manifest",
                                hostOnly = meta.hostOnly.ifBlank { FeedDownloader.extractHostOnly(manifestUrl) },
                                httpStatus = meta.httpStatus,
                                redirectCount = meta.redirectCount,
                                bytesDownloaded = meta.bytesDownloaded,
                                outcome = plainReason
                            )
                        ),
                        timingsMs = StageTimingsMs(
                            fetchMs = fetchMs,
                            totalMs = failedAt - totalStart
                        )
                    )
                )
                return@withContext if (isInteractive || trigger == CheckTrigger.APP_OPENED) {
                    FeedCheckOutcome.Error(
                        message = plainReason,
                        isOffline = manifestDownload.isNetworkError
                    )
                } else {
                    FeedCheckOutcome.Skipped
                }
            }
        }

        val now = System.currentTimeMillis()
        feedPrefs.setLastCheckTime(now)
        cache.saveManifest(manifestRaw)

        val manifestParseStart = System.currentTimeMillis()
        val manifest = withContext(Dispatchers.Default) { ManifestParser.parse(manifestRaw) }
        var parseMs = System.currentTimeMillis() - manifestParseStart

        if (manifest.programs.isEmpty() && manifest.feeds.isEmpty()) {
            val failedAt = System.currentTimeMillis()
            val reason = manifest.errors.firstOrNull() ?: "Unexpected file format"
            val meta = manifestDownload.metadata
            feedPrefs.setLastFailedCheckTime(failedAt)
            feedPrefs.saveLastCheckReport(
                FeedCheckReport(
                    checkedAtMillis = failedAt,
                    triggerLabel = triggerLabel,
                    summaryLine = reason,
                    entries = listOf(
                        FeedDiagnosticEntry(
                            feedLabel = "Manifest",
                            feedKind = "manifest",
                            hostOnly = meta.hostOnly,
                            httpStatus = meta.httpStatus,
                            redirectCount = meta.redirectCount,
                            bytesDownloaded = meta.bytesDownloaded,
                            outcome = "Failed: $reason"
                        )
                    ),
                    timingsMs = StageTimingsMs(
                        fetchMs = fetchMs,
                        parseMs = parseMs,
                        totalMs = failedAt - totalStart
                    )
                )
            )
            return@withContext if (isInteractive || trigger == CheckTrigger.APP_OPENED) {
                FeedCheckOutcome.Error(message = reason, isOffline = false)
            } else {
                FeedCheckOutcome.Skipped
            }
        }

        val manifestMeta = manifestDownload.metadata
        val manifestWarnings = (manifest.warnings + manifest.errors).distinct()
        val diagnosticEntries = mutableListOf(
            FeedDiagnosticEntry(
                feedLabel = "Manifest",
                feedKind = "manifest",
                hostOnly = manifestMeta.hostOnly,
                httpStatus = manifestMeta.httpStatus,
                redirectCount = manifestMeta.redirectCount,
                bytesDownloaded = manifestMeta.bytesDownloaded,
                rowsParsed = manifest.programs.size + manifest.batches.size + manifest.feeds.size,
                ignoredRows = manifest.errors.map { IgnoredRowNotice(0, FeedCheckReport.sanitizeReason(it)) },
                outcome = "Loaded (${manifest.feeds.size} feeds)"
            )
        )

        val previousKnownKeys = feedPrefs.getKnownFeedKeys()
        val isCustomCsv = TimetableRegistry.isCustomCsv(programId)
        val currentRelevantEntries = if (!isCustomCsv) {
            manifest.allRelevantFeedsFor(programId)
        } else {
            emptyList()
        }
        val currentRelevantKeys = currentRelevantEntries.map { it.feedKey }.toSet()
        val removedFeedKeys = (previousKnownKeys - currentRelevantKeys)

        val scheduleEntries = if (!isCustomCsv) relevantScheduleEntries(manifest, programId) else emptyList()
        val removedScheduleKeys = removedFeedKeys.filter {
            MultiFeedSyncHelper.kindFromFeedKey(it)?.let(MultiFeedSyncHelper::isScheduleKind) == true
        }.toSet()
        val changesEntries = if (!isCustomCsv) manifest.feedsFor(FeedKind.CHANGES, programId) else emptyList()
        val removedChangesKeys = removedFeedKeys.filter {
            MultiFeedSyncHelper.kindFromFeedKey(it) == FeedKind.CHANGES
        }.toSet()
        val faEntries = if (!isCustomCsv) manifest.feedsFor(FeedKind.FA, programId) else emptyList()
        val removedFaKeys = removedFeedKeys.filter {
            MultiFeedSyncHelper.kindFromFeedKey(it) == FeedKind.FA
        }.toSet()
        val noClassEntries = manifest.feedsFor(FeedKind.NOCLASS, programId)
        val removedNoClassKeys = removedFeedKeys.filter {
            MultiFeedSyncHelper.kindFromFeedKey(it) == FeedKind.NOCLASS
        }.toSet()
        val announcementEntries = if (!isCustomCsv) manifest.feedsFor(FeedKind.ANNOUNCEMENT, programId) else emptyList()
        val assignmentEntries = if (!isCustomCsv) manifest.feedsFor(FeedKind.ASSIGNMENT, programId) else emptyList()

        val allEntriesToFetch = scheduleEntries + changesEntries + faEntries + noClassEntries + announcementEntries + assignmentEntries
        val feedFetchStart = System.currentTimeMillis()
        val fetchedMap = downloadEntriesConcurrently(
            entries = allEntriesToFetch,
            forceDownloadIfVersionIncreased = true,
            useCacheWhenUpToDate = !bypassCache
        )
        fetchMs += (System.currentTimeMillis() - feedFetchStart)

        // Check schedule download failure first (matches existing strict error semantics)
        if (!isCustomCsv && (scheduleEntries.isNotEmpty() || removedScheduleKeys.isNotEmpty())) {
            for (entry in scheduleEntries) {
                val res = fetchedMap[entry.feedKey]
                if (res != null && res.rawCsv == null && res.errorReason != null) {
                    val meta = res.metadata
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = entry.kind.wireName,
                            hostOnly = meta.hostOnly,
                            httpStatus = meta.httpStatus,
                            redirectCount = meta.redirectCount,
                            bytesDownloaded = meta.bytesDownloaded,
                            installedVersion = res.installedVersion,
                            manifestVersion = entry.version,
                            outcome = "Failed: ${res.errorReason}"
                        )
                    )
                    val failedAt = System.currentTimeMillis()
                    val errorMsg = "${entry.displayName} feed failed: ${res.errorReason}"
                    feedPrefs.setLastFailedCheckTime(failedAt)
                    feedPrefs.saveLastCheckReport(
                        FeedCheckReport(
                            checkedAtMillis = failedAt,
                            triggerLabel = triggerLabel,
                            summaryLine = if (res.isOffline) "Couldn't reach the server" else errorMsg,
                            manifestWarnings = manifestWarnings,
                            entries = diagnosticEntries.toList(),
                            timingsMs = StageTimingsMs(
                                fetchMs = fetchMs,
                                parseMs = parseMs,
                                totalMs = failedAt - totalStart
                            )
                        )
                    )
                    return@withContext FeedCheckOutcome.Error(
                        message = errorMsg,
                        isOffline = res.isOffline
                    )
                }
            }
        }

        // Clean deleted additive feed cache entries
        for (removedKey in removedFeedKeys) {
            val kind = MultiFeedSyncHelper.kindFromFeedKey(removedKey)
            if (kind == FeedKind.ANNOUNCEMENT || kind == FeedKind.ASSIGNMENT) {
                cache.deleteFeedByKey(removedKey)
                feedPrefs.removeInstalledVersionForKey(removedKey)
            }
        }

        // Read existing DB tables concurrently on IO
        val dbReadResults = coroutineScope {
            val eventsDef = async { db.timetableEventDao().getAllEvents().first() }
            val changesDef = async { db.timetableChangeDao().getAllChangesList() }
            val holidaysDef = async { db.academicHolidayDao().getAllHolidays().first() }
            val assignmentsDef = async { db.assignmentDao().getAllAssignments().first() }
            Tuple4(eventsDef.await(), changesDef.await(), holidaysDef.await(), assignmentsDef.await())
        }
        val existingEvents = dbReadResults.first
        val existingChanges = dbReadResults.second
        val existingHolidays = dbReadResults.third
        val existingAssignments = dbReadResults.fourth

        val pendingRawFeedsByKey = LinkedHashMap<String, String>()
        val pendingVersionsByKey = LinkedHashMap<String, Int>()
        val pendingLegacyKindVersions = LinkedHashMap<FeedKind, Int>()
        var targetTimetableVersion: Int? = null
        var faTargetVersion: Int? = null
        var faFeedRaw: String? = null
        var noClassFeedRaw: String? = null
        var noClassTargetVersion: Int? = null

        val needsInitialMigration = !isCustomCsv && !feedPrefs.hasMigratedBuiltInForProgram(programId)
        val anyScheduleUpdatedOrMissing = !isCustomCsv && (
            needsInitialMigration ||
                removedScheduleKeys.isNotEmpty() ||
                scheduleEntries.any { entry ->
                    val res = fetchedMap[entry.feedKey]
                    res == null || res.wasDownloaded || FeedConfig.isUpdateAvailable(entry.version, res.installedVersion)
                }
            )

        var scheduleLimitError: String? = null
        var announcementFilesUpdated = 0
        var assignmentDownloadFailed = false
        var additiveError: String? = null
        var additiveIsOffline = false

        val feedParseStart = System.currentTimeMillis()
        val parsedContainer = withContext(Dispatchers.Default) {
            val incomingScheduleByKey = LinkedHashMap<String, List<TimetableEvent>>()
            if (!isCustomCsv) {
                if (scheduleEntries.isEmpty() && removedScheduleKeys.isEmpty()) {
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = "Timetable",
                            feedKind = FeedKind.TIMETABLE.wireName,
                            outcome = "Not in manifest"
                        )
                    )
                } else if (anyScheduleUpdatedOrMissing || isInteractive) {
                    for (entry in scheduleEntries) {
                        val res = fetchedMap[entry.feedKey]
                        val rawCsv = res?.rawCsv ?: continue
                        if (res.wasDownloaded) {
                            pendingRawFeedsByKey[entry.feedKey] = rawCsv
                        }
                        val parsed = MultiFeedSyncHelper.parseScheduleEntry(entry, rawCsv, programId, batchCode, now)
                        if (parsed.limitError != null) {
                            scheduleLimitError = parsed.limitError
                            break
                        }
                        incomingScheduleByKey[entry.feedKey] = parsed.events
                        pendingVersionsByKey[entry.feedKey] = entry.version
                        if (entry.cleanLabel == null && scheduleEntries.count { it.kind == entry.kind } == 1) {
                            pendingLegacyKindVersions[entry.kind] = entry.version
                        }
                        if (entry.kind == FeedKind.TIMETABLE && targetTimetableVersion == null) {
                            targetTimetableVersion = entry.version
                        }
                        val meta = res.metadata
                        diagnosticEntries.add(
                            FeedDiagnosticEntry(
                                feedLabel = entry.displayName,
                                feedKind = entry.kind.wireName,
                                hostOnly = meta.hostOnly,
                                httpStatus = meta.httpStatus,
                                redirectCount = meta.redirectCount,
                                bytesDownloaded = meta.bytesDownloaded,
                                rowsParsed = parsed.events.size,
                                ignoredRows = parsed.errors.map {
                                    IgnoredRowNotice(it.lineNumber, FeedCheckReport.sanitizeReason(it.errorMessage))
                                },
                                installedVersion = res.installedVersion,
                                manifestVersion = entry.version,
                                outcome = if (res.wasDownloaded) {
                                    "Downloaded (${parsed.events.size} classes)"
                                } else {
                                    "Up to date (v${entry.version})"
                                }
                            )
                        )
                    }
                } else {
                    for (entry in scheduleEntries) {
                        val res = fetchedMap[entry.feedKey]
                        diagnosticEntries.add(
                            FeedDiagnosticEntry(
                                feedLabel = entry.displayName,
                                feedKind = entry.kind.wireName,
                                hostOnly = res?.metadata?.hostOnly ?: FeedDownloader.extractHostOnly(entry.url),
                                installedVersion = res?.installedVersion,
                                manifestVersion = entry.version,
                                outcome = "Up to date (v${entry.version})"
                            )
                        )
                    }
                }
            }

            if (scheduleLimitError != null) {
                return@withContext null
            }

            // Changes
            val incomingChangesByKey = LinkedHashMap<String, List<io.github.introbird.classtrack.data.model.TimetableChange>>()
            var changesFailed = false
            if (!isCustomCsv && (changesEntries.isNotEmpty() || removedChangesKeys.isNotEmpty())) {
                for (entry in changesEntries) {
                    val res = fetchedMap[entry.feedKey]
                    val meta = res?.metadata ?: FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url))
                    var failReason = res?.errorReason
                    if (failReason != null) changesFailed = true
                    val rawCsv = res?.rawCsv
                    if (res?.wasDownloaded == true && rawCsv != null) {
                        pendingRawFeedsByKey[entry.feedKey] = rawCsv
                    }
                    val parsed = rawCsv?.let {
                        ChangesFeedParser.parse(csvContent = it, programId = programId, feedKey = entry.feedKey, now = now)
                    }
                    if (parsed != null && parsed.limitError == null) {
                        incomingChangesByKey[entry.feedKey] = parsed.changes
                        pendingVersionsByKey[entry.feedKey] = entry.version
                    } else if (parsed?.limitError != null) {
                        failReason = parsed.limitError
                        changesFailed = true
                    }
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = FeedKind.CHANGES.wireName,
                            hostOnly = meta.hostOnly,
                            httpStatus = meta.httpStatus,
                            redirectCount = meta.redirectCount,
                            bytesDownloaded = meta.bytesDownloaded,
                            rowsParsed = parsed?.changes?.size ?: 0,
                            ignoredRows = parsed?.errors?.map { parseLinePrefixedError(it) }.orEmpty(),
                            installedVersion = res?.installedVersion,
                            manifestVersion = entry.version,
                            outcome = when {
                                failReason != null -> "Failed: $failReason"
                                res?.wasDownloaded == true -> "Downloaded (${parsed?.changes?.size ?: 0})"
                                else -> "Up to date (v${entry.version})"
                            }
                        )
                    )
                }
            }

            // FA
            val incomingFaByKey = LinkedHashMap<String, List<TimetableEvent>>()
            var faFailed = false
            if (!isCustomCsv) {
                if (faEntries.isEmpty() && removedFaKeys.isEmpty()) {
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = "Assessments (FA)",
                            feedKind = FeedKind.FA.wireName,
                            outcome = "Not in manifest"
                        )
                    )
                } else {
                    for (entry in faEntries) {
                        val res = fetchedMap[entry.feedKey]
                        val meta = res?.metadata ?: FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url))
                        var failReason = res?.errorReason
                        if (failReason != null) faFailed = true
                        val rawFa = res?.rawCsv
                        if (res?.wasDownloaded == true && rawFa != null) {
                            pendingRawFeedsByKey[entry.feedKey] = rawFa
                        }
                        val parsedFa = rawFa?.let {
                            FaFeedParser.parse(
                                csvContent = it,
                                programId = programId,
                                batchCode = batchCode,
                                feedLabel = entry.cleanLabel,
                                feedKey = entry.feedKey,
                                now = now
                            )
                        }
                        if (parsedFa != null && parsedFa.limitError == null) {
                            incomingFaByKey[entry.feedKey] = parsedFa.events
                            pendingVersionsByKey[entry.feedKey] = entry.version
                            if (entry.cleanLabel == null && faEntries.size == 1) {
                                faFeedRaw = rawFa
                                faTargetVersion = entry.version
                                pendingLegacyKindVersions[FeedKind.FA] = entry.version
                            }
                        } else if (parsedFa?.limitError != null) {
                            failReason = parsedFa.limitError
                            faFailed = true
                        }
                        diagnosticEntries.add(
                            FeedDiagnosticEntry(
                                feedLabel = entry.displayName,
                                feedKind = FeedKind.FA.wireName,
                                hostOnly = meta.hostOnly,
                                httpStatus = meta.httpStatus,
                                redirectCount = meta.redirectCount,
                                bytesDownloaded = meta.bytesDownloaded,
                                rowsParsed = parsedFa?.events?.size ?: 0,
                                ignoredRows = parsedFa?.errors?.map {
                                    IgnoredRowNotice(it.lineNumber, FeedCheckReport.sanitizeReason(it.errorMessage))
                                }.orEmpty(),
                                installedVersion = res?.installedVersion,
                                manifestVersion = entry.version,
                                outcome = when {
                                    failReason != null -> "Failed: $failReason"
                                    res?.wasDownloaded == true -> "Downloaded (${parsedFa?.events?.size ?: 0})"
                                    else -> "Up to date (v${entry.version})"
                                }
                            )
                        )
                    }
                }
            }

            // No-class
            val parsedNoClassList = mutableListOf<NoClassParseResult>()
            var ncFailed = false
            if (noClassEntries.isEmpty() && removedNoClassKeys.isEmpty()) {
                diagnosticEntries.add(
                    FeedDiagnosticEntry(
                        feedLabel = "No-class days",
                        feedKind = FeedKind.NOCLASS.wireName,
                        outcome = "Not in manifest"
                    )
                )
            } else {
                for (entry in noClassEntries) {
                    val res = fetchedMap[entry.feedKey]
                    val meta = res?.metadata ?: FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url))
                    var failReason = res?.errorReason
                    if (failReason != null) ncFailed = true
                    val rawNc = res?.rawCsv
                    if (res?.wasDownloaded == true && rawNc != null) {
                        pendingRawFeedsByKey[entry.feedKey] = rawNc
                    }
                    val parsedNc = rawNc?.let { NoClassFeedParser.parse(it, feedLabel = entry.cleanLabel) }
                    if (parsedNc != null && parsedNc.limitError == null) {
                        parsedNoClassList.add(parsedNc)
                        pendingVersionsByKey[entry.feedKey] = entry.version
                        if (entry.cleanLabel == null && noClassEntries.size == 1) {
                            noClassFeedRaw = rawNc
                            noClassTargetVersion = entry.version
                            pendingLegacyKindVersions[FeedKind.NOCLASS] = entry.version
                        }
                    } else if (parsedNc?.limitError != null) {
                        failReason = parsedNc.limitError
                        ncFailed = true
                    }
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = entry.displayName,
                            feedKind = FeedKind.NOCLASS.wireName,
                            hostOnly = meta.hostOnly,
                            httpStatus = meta.httpStatus,
                            redirectCount = meta.redirectCount,
                            bytesDownloaded = meta.bytesDownloaded,
                            rowsParsed = parsedNc?.holidays?.size ?: 0,
                            ignoredRows = parsedNc?.errors?.map { parseLinePrefixedError(it) }.orEmpty(),
                            installedVersion = res?.installedVersion,
                            manifestVersion = entry.version,
                            outcome = when {
                                failReason != null -> "Failed: $failReason"
                                res?.wasDownloaded == true -> "Downloaded (${parsedNc?.holidays?.size ?: 0})"
                                else -> "Up to date (v${entry.version})"
                            }
                        )
                    )
                }
            }

            // Announcements (single parse)
            val parsedAnnouncementsAll = mutableListOf<FeedAnnouncement>()
            if (!isCustomCsv) {
                if (announcementEntries.isEmpty()) {
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = "Announcements",
                            feedKind = FeedKind.ANNOUNCEMENT.wireName,
                            outcome = "Not in manifest"
                        )
                    )
                } else {
                    for (entry in announcementEntries) {
                        val res = fetchedMap[entry.feedKey]
                        val meta = res?.metadata ?: FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url))
                        var failReason = res?.errorReason
                        if (failReason != null) {
                            additiveError = "${entry.displayName} feed failed: $failReason"
                            if (res?.isOffline == true) additiveIsOffline = true
                        }
                        if (res?.wasDownloaded == true && res.rawCsv != null) {
                            cache.saveFeedForEntry(entry, res.rawCsv)
                            feedPrefs.setInstalledVersionForKey(entry.feedKey, entry.version)
                            announcementFilesUpdated++
                        }
                        val parsed = res?.rawCsv?.let {
                            AnnouncementFeedParser.parse(csvContent = it, batchCode = batchCode, feedLabel = entry.cleanLabel)
                        }
                        if (parsed != null && parsed.limitError == null) {
                            parsedAnnouncementsAll.addAll(parsed.announcements)
                        } else if (parsed?.limitError != null) {
                            failReason = parsed.limitError
                            additiveError = "${entry.displayName} feed failed: ${parsed.limitError}"
                        }
                        diagnosticEntries.add(
                            FeedDiagnosticEntry(
                                feedLabel = entry.displayName,
                                feedKind = FeedKind.ANNOUNCEMENT.wireName,
                                hostOnly = meta.hostOnly,
                                httpStatus = meta.httpStatus,
                                redirectCount = meta.redirectCount,
                                bytesDownloaded = meta.bytesDownloaded,
                                rowsParsed = parsed?.announcements?.size ?: 0,
                                ignoredRows = parsed?.errors?.map { parseLinePrefixedError(it) }.orEmpty(),
                                installedVersion = res?.installedVersion,
                                manifestVersion = entry.version,
                                outcome = when {
                                    failReason != null -> "Failed: $failReason"
                                    res?.wasDownloaded == true -> "Updated (v${entry.version})"
                                    else -> "Up to date (v${entry.version})"
                                }
                            )
                        )
                    }
                }
            }

            // Assignments (single parse)
            val parsedAssignmentEntries = mutableListOf<FeedAssignmentEntry>()
            if (!isCustomCsv) {
                if (assignmentEntries.isEmpty()) {
                    diagnosticEntries.add(
                        FeedDiagnosticEntry(
                            feedLabel = "Assignments",
                            feedKind = FeedKind.ASSIGNMENT.wireName,
                            outcome = "Not in manifest"
                        )
                    )
                } else {
                    for (entry in assignmentEntries) {
                        val res = fetchedMap[entry.feedKey]
                        val meta = res?.metadata ?: FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url))
                        var failReason = res?.errorReason
                        val rawCsv = res?.rawCsv
                        val parsed = rawCsv?.let {
                            AssignmentFeedParser.parse(csvContent = it, batchCode = batchCode, feedLabel = entry.cleanLabel)
                        }
                        if (failReason != null || rawCsv == null) {
                            assignmentDownloadFailed = true
                            val reason = failReason ?: "Download failed"
                            failReason = reason
                            additiveError = "${entry.displayName} feed failed: $reason"
                            if (res?.isOffline == true) additiveIsOffline = true
                        } else if (parsed == null || !parsed.isValidPayload) {
                            val invalidReason = parsed?.limitError
                                ?: parsed?.errors?.firstOrNull()
                                ?: "Invalid assignment CSV content."
                            failReason = invalidReason
                            assignmentDownloadFailed = true
                            additiveError = "${entry.displayName} feed failed: $invalidReason"
                        } else {
                            if (res.wasDownloaded) {
                                cache.saveFeedForEntry(entry, rawCsv)
                                feedPrefs.setInstalledVersionForKey(entry.feedKey, entry.version)
                            }
                            parsedAssignmentEntries.addAll(parsed.entries)
                        }
                        diagnosticEntries.add(
                            FeedDiagnosticEntry(
                                feedLabel = entry.displayName,
                                feedKind = FeedKind.ASSIGNMENT.wireName,
                                hostOnly = meta.hostOnly,
                                httpStatus = meta.httpStatus,
                                redirectCount = meta.redirectCount,
                                bytesDownloaded = meta.bytesDownloaded,
                                rowsParsed = parsed?.entries?.size ?: 0,
                                ignoredRows = parsed?.errors?.map { parseLinePrefixedError(it) }.orEmpty(),
                                installedVersion = res?.installedVersion,
                                manifestVersion = entry.version,
                                outcome = when {
                                    failReason != null -> "Failed: $failReason"
                                    res?.wasDownloaded == true -> "Updated (v${entry.version})"
                                    else -> "Up to date (v${entry.version})"
                                }
                            )
                        )
                    }
                }
            }

            Triple(
                Triple(incomingScheduleByKey, incomingChangesByKey, changesFailed),
                Triple(incomingFaByKey, faFailed, parsedNoClassList),
                Triple(
                    ncFailed,
                    AnnouncementFeedParser.filterAndSort(parsedAnnouncementsAll, batchCode),
                    parsedAssignmentEntries
                )
            )
        }
        parseMs += (System.currentTimeMillis() - feedParseStart)

        if (parsedContainer == null || scheduleLimitError != null) {
            val failedAt = System.currentTimeMillis()
            val errMsg = scheduleLimitError ?: "Feed row limit exceeded"
            feedPrefs.setLastFailedCheckTime(failedAt)
            feedPrefs.saveLastCheckReport(
                FeedCheckReport(
                    checkedAtMillis = failedAt,
                    triggerLabel = triggerLabel,
                    summaryLine = errMsg,
                    manifestWarnings = manifestWarnings,
                    entries = diagnosticEntries.toList(),
                    timingsMs = StageTimingsMs(
                        fetchMs = fetchMs,
                        parseMs = parseMs,
                        totalMs = failedAt - totalStart
                    )
                )
            )
            return@withContext FeedCheckOutcome.Error(message = errMsg, isOffline = false)
        }

        val (incomingScheduleByKey, incomingChangesByKey, changesFailed) = parsedContainer.first
        val (incomingFaByKey, faFailed, parsedNoClassList) = parsedContainer.second
        val (ncFailed, activeAnnouncements, parsedAssignmentEntries) = parsedContainer.third

        val knownIds = feedPrefs.getKnownAnnouncementIds()
        val readIds = feedPrefs.getReadAnnouncementIds()
        val newAnnouncementItems = activeAnnouncements.filter { it.id !in knownIds && it.id !in readIds }
        val newUnreadAnnouncements = newAnnouncementItems.size
        feedPrefs.recordKnownAnnouncementIds(activeAnnouncements.map { it.id })

        val forceRefilterAssignments = removedFeedKeys.any {
            MultiFeedSyncHelper.kindFromFeedKey(it) == FeedKind.ASSIGNMENT
        }

        val mergeStart = System.currentTimeMillis()
        val (plansTuple, assignmentPlan) = withContext(Dispatchers.Default) {
            val timetableMergePlan = if (!isCustomCsv && (anyScheduleUpdatedOrMissing || isInteractive) &&
                (scheduleEntries.isNotEmpty() || removedScheduleKeys.isNotEmpty())
            ) {
                FeedMergeEngine.planMultiFeedTimetableMerge(
                    existingEvents = existingEvents,
                    incomingEventsByFeedKey = incomingScheduleByKey,
                    activeFeedKeys = scheduleEntries.map { it.feedKey }.toSet(),
                    removedFeedKeys = removedScheduleKeys,
                    programId = programId,
                    migrateBuiltin = needsInitialMigration,
                    isProgramSwitch = false,
                    now = now
                )
            } else {
                null
            }

            val changesMergePlan = if (!isCustomCsv && !changesFailed && (changesEntries.isNotEmpty() || removedChangesKeys.isNotEmpty())) {
                FeedMergeEngine.planChangesMerge(
                    existingChanges = existingChanges,
                    incomingByFeedKey = incomingChangesByKey,
                    activeChangeFeedKeys = changesEntries.map { it.feedKey }.toSet(),
                    removedChangeFeedKeys = removedChangesKeys
                )
            } else {
                null
            }

            val faMergePlan = if (!isCustomCsv && !faFailed && (incomingFaByKey.isNotEmpty() || removedFaKeys.isNotEmpty())) {
                FeedMergeEngine.planMultiFeedFaMerge(
                    existingEvents = existingEvents,
                    incomingFaByFeedKey = incomingFaByKey,
                    activeFaFeedKeys = faEntries.map { it.feedKey }.toSet(),
                    removedFaFeedKeys = removedFaKeys,
                    programId = programId,
                    isProgramSwitch = false,
                    now = now
                )
            } else {
                null
            }

            val (noClassDel, noClassIns, noClassCount) = if (!ncFailed && (parsedNoClassList.isNotEmpty() || removedNoClassKeys.isNotEmpty())) {
                val mergedHolidays = NoClassFeedParser.mergeByPrecedence(parsedNoClassList)
                val existingFeedHolidays = existingHolidays.filter { NoClassFeedParser.isFeedNoClassHoliday(it) }
                val existingById = existingFeedHolidays.associateBy { it.id }
                val incomingById = mergedHolidays.associateBy { it.id }
                val deleteIds = existingFeedHolidays
                    .filter { it.id !in incomingById || incomingById[it.id] != it }
                    .map { it.id }
                val insertHolidays = mergedHolidays.filter { incoming -> existingById[incoming.id] != incoming }
                val changeCnt = deleteIds.size + insertHolidays.size -
                    existingById.keys.count { it in incomingById && existingById[it] != incomingById[it] }
                Triple(deleteIds, insertHolidays, changeCnt)
            } else {
                Triple(emptyList(), emptyList(), 0)
            }

            val aPlan = if (!isCustomCsv && !assignmentDownloadFailed &&
                (parsedAssignmentEntries.isNotEmpty() || assignmentEntries.isNotEmpty() || forceRefilterAssignments)
            ) {
                FeedMergeEngine.planAssignmentMerge(
                    existingAssignments = existingAssignments,
                    incomingEntries = parsedAssignmentEntries,
                    now = now
                )
            } else {
                null
            }

            Tuple4(timetableMergePlan, changesMergePlan, faMergePlan, Triple(noClassDel, noClassIns, noClassCount)) to aPlan
        }
        val mergeMs = System.currentTimeMillis() - mergeStart

        val timetableMergePlan = plansTuple.first
        val changesMergePlan = plansTuple.second
        val faMergePlan = plansTuple.third
        val (noClassHolidayIdsToDelete, noClassHolidaysToInsert, noClassChangeCount) = plansTuple.fourth

        val currentDescriptors = currentRelevantEntries.map {
            CachedFeedDescriptor(
                feedKey = it.feedKey,
                kind = it.kind,
                programId = it.programId,
                label = it.cleanLabel,
                version = it.version
            )
        }

        val proposal = FeedUpdateProposal(
            programId = programId,
            batchCode = batchCode,
            manifest = manifest,
            manifestRaw = manifestRaw,
            timetableMergePlan = timetableMergePlan,
            targetTimetableVersion = targetTimetableVersion,
            faFeedRaw = faFeedRaw,
            faTargetVersion = faTargetVersion,
            noClassFeedRaw = noClassFeedRaw,
            noClassTargetVersion = noClassTargetVersion,
            faEventsToInsert = faMergePlan?.eventsToInsert.orEmpty(),
            faEventsToUpdate = faMergePlan?.eventsToUpdate.orEmpty(),
            faEventsToDelete = faMergePlan?.eventsToDelete.orEmpty(),
            noClassHolidaysToInsert = noClassHolidaysToInsert,
            noClassHolidayIdsToDelete = noClassHolidayIdsToDelete,
            faChangeCount = faMergePlan?.diff?.totalChanges ?: 0,
            noClassChangeCount = noClassChangeCount,
            changesMergePlan = changesMergePlan,
            pendingRawFeedsByKey = pendingRawFeedsByKey,
            pendingVersionsByKey = pendingVersionsByKey,
            pendingLegacyKindVersions = pendingLegacyKindVersions,
            pendingDescriptors = currentDescriptors,
            removedFeedKeys = removedFeedKeys,
            updatedKnownFeedKeys = currentRelevantKeys
        )

        var dbWriteMs = 0L
        var assignmentChanges = 0
        if (assignmentPlan != null && assignmentPlan.totalChanges > 0) {
            val aWriteStart = System.currentTimeMillis()
            applyAssignmentMergePlan(assignmentPlan)
            dbWriteMs += (System.currentTimeMillis() - aWriteStart)
            assignmentChanges = assignmentPlan.totalChanges
        }

        val additiveResult = AdditiveFeedSyncResult(
            newUnreadAnnouncements = newUnreadAnnouncements,
            newAnnouncementItems = newAnnouncementItems,
            announcementFilesUpdated = announcementFilesUpdated,
            assignmentChanges = assignmentChanges,
            errorMessage = additiveError,
            isOfflineError = additiveIsOffline,
            diagnosticEntries = emptyList()
        )

        val totalChanges = proposal.totalChanges
        val hasDirectDeletes = !proposal.timetableMergePlan?.eventsToDelete.isNullOrEmpty() ||
            proposal.faEventsToDelete.isNotEmpty() ||
            proposal.noClassHolidayIdsToDelete.isNotEmpty() ||
            !proposal.changesMergePlan?.feedKeysToDelete.isNullOrEmpty()
        if (totalChanges == 0 && !hasDirectDeletes) {
            persistProposalMetadataOnly(proposal)

            val additiveChanges = additiveResult.newUnreadAnnouncements + additiveResult.assignmentChanges
            if (additiveChanges > 0 || additiveResult.announcementFilesUpdated > 0) {
                val completedAt = System.currentTimeMillis()
                feedPrefs.setLastSuccessfulCheckTime(completedAt)
                feedPrefs.setLastUpdatedTime(completedAt)
                val summaryText = additiveResult.buildSummaryText().ifBlank { "Feeds updated" }
                val reportSummary = appendWarningCount("Updated · $summaryText", manifestWarnings.size)
                feedPrefs.saveLastCheckReport(
                    FeedCheckReport(
                        checkedAtMillis = completedAt,
                        triggerLabel = triggerLabel,
                        summaryLine = reportSummary,
                        manifestWarnings = manifestWarnings,
                        entries = diagnosticEntries,
                        timingsMs = StageTimingsMs(
                            fetchMs = fetchMs,
                            parseMs = parseMs,
                            mergeMs = mergeMs,
                            dbWriteMs = dbWriteMs,
                            totalMs = completedAt - totalStart
                        )
                    )
                )
                return@withContext FeedCheckOutcome.AppliedSilently(
                    totalChanges = additiveChanges,
                    summaryText = summaryText,
                    newUnreadAnnouncements = additiveResult.newUnreadAnnouncements,
                    assignmentChanges = additiveResult.assignmentChanges,
                    timetableChanges = 0,
                    newAnnouncementItems = additiveResult.newAnnouncementItems
                )
            }
            if (additiveResult.errorMessage != null) {
                val failedAt = System.currentTimeMillis()
                val reportSummary = FeedFailureReasonFormatter.toPlainReason(additiveResult.errorMessage)
                feedPrefs.setLastFailedCheckTime(failedAt)
                feedPrefs.saveLastCheckReport(
                    FeedCheckReport(
                        checkedAtMillis = failedAt,
                        triggerLabel = triggerLabel,
                        summaryLine = appendWarningCount(reportSummary, manifestWarnings.size),
                        manifestWarnings = manifestWarnings,
                        entries = diagnosticEntries,
                        timingsMs = StageTimingsMs(
                            fetchMs = fetchMs,
                            parseMs = parseMs,
                            mergeMs = mergeMs,
                            dbWriteMs = dbWriteMs,
                            totalMs = failedAt - totalStart
                        )
                    )
                )
                return@withContext FeedCheckOutcome.Error(
                    message = reportSummary,
                    isOffline = additiveResult.isOfflineError
                )
            }
            val checkedFeedsCount = diagnosticEntries.count {
                it.feedKind != "manifest" && it.outcome != "Not in manifest"
            }
            val upToDateSummary = if (manifestWarnings.isNotEmpty()) {
                "Up to date · ${manifestWarnings.size} manifest warning(s)"
            } else if (checkedFeedsCount > 0) {
                "Manifest & $checkedFeedsCount feeds checked · Up to date"
            } else {
                "Manifest checked · Up to date"
            }
            val completedAt = System.currentTimeMillis()
            feedPrefs.setLastSuccessfulCheckTime(completedAt)
            feedPrefs.saveLastCheckReport(
                FeedCheckReport(
                    checkedAtMillis = completedAt,
                    triggerLabel = triggerLabel,
                    summaryLine = upToDateSummary,
                    manifestWarnings = manifestWarnings,
                    entries = diagnosticEntries,
                    timingsMs = StageTimingsMs(
                        fetchMs = fetchMs,
                        parseMs = parseMs,
                        mergeMs = mergeMs,
                        dbWriteMs = dbWriteMs,
                        totalMs = completedAt - totalStart
                    )
                )
            )
            return@withContext FeedCheckOutcome.UpToDate
        }

        val mustConfirm = !skipConfirmation && (
            (trigger == CheckTrigger.SETTINGS_MANUAL) ||
                !feedPrefs.isAutoUpdateEnabled() ||
                proposal.requiresSafetyConfirmation
            )
        if (mustConfirm) {
            val completedAt = System.currentTimeMillis()
            feedPrefs.setLastSuccessfulCheckTime(completedAt)
            if (additiveResult.assignmentChanges > 0 || additiveResult.announcementFilesUpdated > 0) {
                feedPrefs.setLastUpdatedTime(completedAt)
            }
            feedPrefs.saveLastCheckReport(
                FeedCheckReport(
                    checkedAtMillis = completedAt,
                    triggerLabel = triggerLabel,
                    summaryLine = appendWarningCount("Timetable update ready · ${proposal.summaryText}", manifestWarnings.size),
                    manifestWarnings = manifestWarnings,
                    entries = diagnosticEntries,
                    timingsMs = StageTimingsMs(
                        fetchMs = fetchMs,
                        parseMs = parseMs,
                        mergeMs = mergeMs,
                        dbWriteMs = dbWriteMs,
                        totalMs = completedAt - totalStart
                    )
                )
            )
            return@withContext FeedCheckOutcome.NeedsConfirmation(
                proposal = proposal,
                newUnreadAnnouncements = additiveResult.newUnreadAnnouncements,
                assignmentChanges = additiveResult.assignmentChanges,
                newAnnouncementItems = additiveResult.newAnnouncementItems
            )
        }

        val applyStart = System.currentTimeMillis()
        applyProposal(proposal)
        dbWriteMs += (System.currentTimeMillis() - applyStart)
        val combinedChanges = totalChanges + additiveResult.totalChanges
        val summary = listOfNotNull(
            proposal.summaryText.takeIf { totalChanges > 0 },
            additiveResult.buildSummaryText().takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        val finalSummary = summary.ifBlank { proposal.summaryText }
        val completedAt = System.currentTimeMillis()
        feedPrefs.setLastSuccessfulCheckTime(completedAt)
        feedPrefs.saveLastCheckReport(
            FeedCheckReport(
                checkedAtMillis = completedAt,
                triggerLabel = triggerLabel,
                summaryLine = appendWarningCount("Updated · $finalSummary", manifestWarnings.size),
                manifestWarnings = manifestWarnings,
                entries = diagnosticEntries,
                timingsMs = StageTimingsMs(
                    fetchMs = fetchMs,
                    parseMs = parseMs,
                    mergeMs = mergeMs,
                    dbWriteMs = dbWriteMs,
                    totalMs = completedAt - totalStart
                )
            )
        )
        FeedCheckOutcome.AppliedSilently(
            totalChanges = combinedChanges,
            summaryText = finalSummary,
            newUnreadAnnouncements = additiveResult.newUnreadAnnouncements,
            assignmentChanges = additiveResult.assignmentChanges,
            timetableChanges = totalChanges,
            newAnnouncementItems = additiveResult.newAnnouncementItems
        )
    }

    suspend fun applyProposal(proposal: FeedUpdateProposal) = withContext(Dispatchers.IO) {
        cache.saveManifest(proposal.manifestRaw)
        db.withTransaction {
            proposal.timetableMergePlan?.let { plan ->
                applyTimetableMergePlan(plan, runCleaner = false)
            }
            if (proposal.faEventsToDelete.isNotEmpty()) {
                db.timetableEventDao().deleteEvents(proposal.faEventsToDelete)
            }
            if (proposal.faEventsToUpdate.isNotEmpty()) {
                db.timetableEventDao().updateEvents(proposal.faEventsToUpdate)
            }
            if (proposal.faEventsToInsert.isNotEmpty()) {
                db.timetableEventDao().insertEvents(proposal.faEventsToInsert)
            }
            proposal.changesMergePlan?.let { changePlan ->
                val changeDao = db.timetableChangeDao()
                if (changePlan.feedKeysToDelete.isNotEmpty()) {
                    changeDao.deleteByFeedKeys(changePlan.feedKeysToDelete.toList())
                }
                if (changePlan.changesToUpsert.isNotEmpty()) {
                    changeDao.upsertAll(changePlan.changesToUpsert)
                }
            }
            if (proposal.noClassHolidayIdsToDelete.isNotEmpty()) {
                db.academicHolidayDao().deleteHolidaysByIds(proposal.noClassHolidayIdsToDelete)
            }
            if (proposal.noClassHolidaysToInsert.isNotEmpty()) {
                db.academicHolidayDao().insertHolidays(proposal.noClassHolidaysToInsert)
            }
            for (removedKey in proposal.removedFeedKeys) {
                val kind = MultiFeedSyncHelper.kindFromFeedKey(removedKey)
                if (kind == FeedKind.TIMETABLE || kind == FeedKind.PATTERN || kind == FeedKind.ROTATION || kind == FeedKind.FA) {
                    db.timetableEventDao().deleteUneditedEventsByFeedKey(removedKey)
                } else if (kind == FeedKind.CHANGES) {
                    db.timetableChangeDao().deleteByFeedKey(removedKey)
                }
            }
            DuplicateFeedEventCleaner.cleanDatabase(db.timetableEventDao())
        }
        if (proposal.timetableMergePlan != null) {
            feedPrefs.markBuiltInMigratedForProgram(proposal.programId)
        }
        for (removedKey in proposal.removedFeedKeys) {
            cache.deleteFeedByKey(removedKey)
            feedPrefs.removeInstalledVersionForKey(removedKey)
        }
        persistProposalMetadataOnly(proposal)
        val didApplyProposalChanges = proposal.totalChanges > 0 ||
            !proposal.timetableMergePlan?.eventsToDelete.isNullOrEmpty() ||
            proposal.faEventsToDelete.isNotEmpty() ||
            proposal.noClassHolidayIdsToDelete.isNotEmpty() ||
            !proposal.changesMergePlan?.feedKeysToDelete.isNullOrEmpty() ||
            proposal.removedFeedKeys.isNotEmpty()
        if (didApplyProposalChanges) {
            feedPrefs.setLastUpdatedTime(System.currentTimeMillis())
        }
    }

    private fun persistProposalMetadataOnly(proposal: FeedUpdateProposal) {
        proposal.pendingRawFeedsByKey.forEach { (key, raw) ->
            cache.saveFeedByKey(key, raw)
        }
        proposal.pendingVersionsByKey.forEach { (key, ver) ->
            feedPrefs.setInstalledVersionForKey(key, ver)
        }
        proposal.pendingLegacyKindVersions.forEach { (kind, ver) ->
            feedPrefs.setInstalledVersion(kind, ver)
        }
        proposal.targetTimetableVersion?.let { feedPrefs.setInstalledVersion(FeedKind.TIMETABLE, it) }
        proposal.faFeedRaw?.let { cache.saveFeed(FeedKind.FA, proposal.programId, it) }
        proposal.faTargetVersion?.let { feedPrefs.setInstalledVersion(FeedKind.FA, it) }
        proposal.noClassFeedRaw?.let { cache.saveFeed(FeedKind.NOCLASS, proposal.programId, it) }
        proposal.noClassTargetVersion?.let { feedPrefs.setInstalledVersion(FeedKind.NOCLASS, it) }
        if (proposal.pendingDescriptors.isNotEmpty()) {
            feedPrefs.saveFeedDescriptors(proposal.pendingDescriptors)
        }
        proposal.updatedKnownFeedKeys?.let {
            feedPrefs.setKnownFeedKeys(it)
        }
    }

    private fun relevantScheduleEntries(manifest: ParsedManifest, programId: String): List<ManifestFeedEntry> {
        return manifest.feedsFor(FeedKind.TIMETABLE, programId) +
            manifest.feedsFor(FeedKind.PATTERN, programId) +
            manifest.feedsFor(FeedKind.ROTATION, programId)
    }

    private fun resolveEntryCsvOrDownload(
        entry: ManifestFeedEntry,
        onError: ((String) -> Unit)? = null
    ): String? {
        cache.readFeedForEntry(entry)?.let { return it }
        return when (val dl = downloader.downloadAndCheck(entry.url) { MultiFeedSyncHelper.validateCsvForKind(entry.kind, it) }) {
            is FeedDownloadResult.Success -> {
                cache.saveFeedForEntry(entry, dl.content)
                dl.content
            }
            is FeedDownloadResult.Failure -> {
                onError?.invoke(dl.reason)
                null
            }
        }
    }

    private fun readCachedLabelledCsvs(kind: FeedKind, programId: String): List<Pair<String?, String>> {
        val descriptors = feedPrefs.getFeedDescriptors()
            .filter {
                it.kind == kind &&
                    (it.programId.equals(programId, ignoreCase = true) || ParsedManifest.isGlobalProgram(it.programId))
            }
        if (descriptors.isNotEmpty()) {
            val fromKeys = descriptors.mapNotNull { desc ->
                cache.readFeedByKey(desc.feedKey)?.let { desc.label to it }
                    ?: if (desc.label == null) cache.readFeed(kind, desc.programId)?.let { null to it } else null
            }
            if (fromKeys.isNotEmpty()) return fromKeys
        }
        val manifest = getCachedManifest()
        if (manifest != null) {
            val entries = manifest.feedsFor(kind, programId)
            val fromManifest = entries.mapNotNull { entry ->
                cache.readFeedForEntry(entry)?.let { entry.cleanLabel to it }
            }
            if (fromManifest.isNotEmpty()) return fromManifest
        }
        return cache.readFeedsForProgramAndGlobal(kind, programId).map { null to it }
    }

    private fun saveDescriptorsAndKnownKeys(entries: List<ManifestFeedEntry>) {
        feedPrefs.setKnownFeedKeys(entries.map { it.feedKey }.toSet())
        feedPrefs.saveFeedDescriptors(
            entries.map {
                CachedFeedDescriptor(
                    feedKey = it.feedKey,
                    kind = it.kind,
                    programId = it.programId,
                    label = it.cleanLabel,
                    version = it.version
                )
            }
        )
    }

    internal fun triggerLabel(trigger: CheckTrigger): String = when (trigger) {
        CheckTrigger.SETTINGS_MANUAL -> "Manual check"
        CheckTrigger.PULL_TO_REFRESH -> "Pull to refresh"
        CheckTrigger.APP_OPENED -> "App opened"
        CheckTrigger.BACKGROUND -> "Background"
    }

    private fun appendWarningCount(base: String, warningCount: Int): String {
        return if (warningCount > 0) "$base · $warningCount warning(s)" else base
    }

    private fun parseLinePrefixedError(raw: String): IgnoredRowNotice {
        val match = Regex("^Line\\s+(\\d+):\\s*(.+)$").find(raw.trim())
        return if (match != null) {
            val line = match.groupValues[1].toIntOrNull() ?: 0
            val reason = FeedCheckReport.sanitizeReason(match.groupValues[2])
            IgnoredRowNotice(rowNumber = line, reason = reason)
        } else {
            IgnoredRowNotice(rowNumber = 0, reason = FeedCheckReport.sanitizeReason(raw))
        }
    }

    private suspend fun downloadEntriesConcurrently(
        entries: List<ManifestFeedEntry>,
        forceDownloadIfVersionIncreased: Boolean,
        useCacheWhenUpToDate: Boolean,
        onProgress: (FirstSetupProgressEvent) -> Unit = {}
    ): Map<String, EntryFetchOutcome> = coroutineScope {
        if (entries.isEmpty()) return@coroutineScope emptyMap()
        val semaphore = Semaphore(4)
        val completed = AtomicInteger(0)
        val total = entries.size
        entries.map { entry ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val installedVer = feedPrefs.getInstalledVersionForEntry(entry)
                    val cached = if (useCacheWhenUpToDate) cache.readFeedForEntry(entry) else null
                    val needsDownload = cached == null ||
                        (forceDownloadIfVersionIncreased && FeedConfig.isUpdateAvailable(entry.version, installedVer))

                    val outcome = if (!needsDownload && cached != null) {
                        EntryFetchOutcome(
                            entry = entry,
                            rawCsv = cached,
                            metadata = FeedDownloadMetadata(hostOnly = FeedDownloader.extractHostOnly(entry.url)),
                            installedVersion = installedVer,
                            wasDownloaded = false
                        )
                    } else {
                        when (val dl = downloader.downloadAndCheck(entry.url) {
                            MultiFeedSyncHelper.validateHeaderForKind(entry.kind, it)
                        }) {
                            is FeedDownloadResult.Success -> EntryFetchOutcome(
                                entry = entry,
                                rawCsv = dl.content,
                                metadata = dl.metadata,
                                installedVersion = installedVer,
                                wasDownloaded = true
                            )
                            is FeedDownloadResult.Failure -> EntryFetchOutcome(
                                entry = entry,
                                rawCsv = null,
                                metadata = dl.metadata,
                                installedVersion = installedVer,
                                wasDownloaded = false,
                                errorReason = dl.reason,
                                isOffline = dl.isNetworkError
                            )
                        }
                    }
                    onProgress(
                        FirstSetupProgressEvent(
                            step = FirstSetupStep.DOWNLOADING_FEEDS,
                            completedFeeds = completed.incrementAndGet(),
                            totalFeeds = total,
                            currentFeedName = entry.displayName
                        )
                    )
                    entry.feedKey to outcome
                }
            }
        }.awaitAll().toMap()
    }

    private suspend fun applyAssignmentMergePlan(plan: AssignmentFeedMergePlan) {
        if (plan.totalChanges == 0) return
        val dao = db.assignmentDao()
        db.withTransaction {
            if (plan.itemsToDelete.isNotEmpty()) {
                dao.deleteAssignments(plan.itemsToDelete)
            }
            if (plan.itemsToUpdate.isNotEmpty()) {
                dao.updateAssignments(plan.itemsToUpdate)
            }
            if (plan.itemsToInsert.isNotEmpty()) {
                dao.insertAssignments(plan.itemsToInsert)
            }
        }
        if (plan.itemsToDelete.isNotEmpty()) {
            ReminderScheduler.cancelForRemovedAssignments(context, plan.itemsToDelete)
        }
    }

    private suspend fun applyTimetableMergePlan(plan: FeedMergePlan, runCleaner: Boolean = true) {
        val dao = db.timetableEventDao()
        db.withTransaction {
            if (plan.eventsToDelete.isNotEmpty()) {
                dao.deleteEvents(plan.eventsToDelete)
            }
            if (plan.eventsToUpdate.isNotEmpty()) {
                dao.updateEvents(plan.eventsToUpdate)
            }
            if (plan.eventsToInsert.isNotEmpty()) {
                dao.insertEvents(plan.eventsToInsert)
            }
            if (runCleaner) {
                DuplicateFeedEventCleaner.cleanDatabase(dao)
            }
        }
    }

    suspend fun testFeedOrManifestUrl(rawUrl: String): FeedLinkTestReport = withContext(Dispatchers.IO) {
        FeedLinkTester.testRemoteUrl(rawUrl = rawUrl, downloader = downloader)
    }

    suspend fun verifyAndSaveManifestUrl(
        rawUrl: String,
        onProgress: (FirstSetupProgressEvent) -> Unit = {}
    ): ManifestSetupResult = withContext(Dispatchers.IO) {
        val totalStart = System.currentTimeMillis()
        onProgress(FirstSetupProgressEvent(step = FirstSetupStep.CHECKING_LINK))

        val normalized = FeedLinkTester.normalizeSheetUrlIfPossible(rawUrl.trim())
        val host = FeedDownloader.extractHostOnly(normalized)
        if (!normalized.startsWith("https://", ignoreCase = true)) {
            val errMsg = "Manifest link must start with https://"
            val report = FeedCheckReport(
                checkedAtMillis = System.currentTimeMillis(),
                triggerLabel = "Initial setup",
                summaryLine = errMsg,
                entries = listOf(
                    FeedDiagnosticEntry(
                        feedLabel = "Manifest",
                        feedKind = "manifest",
                        hostOnly = host,
                        outcome = "Failed: $errMsg"
                    )
                ),
                timingsMs = StageTimingsMs(totalMs = System.currentTimeMillis() - totalStart)
            )
            feedPrefs.saveLastCheckReport(report)
            return@withContext ManifestSetupResult(
                isSuccess = false,
                normalizedUrl = normalized,
                hostOnly = host,
                errorMessage = errMsg,
                diagnosticReport = report.toShareableText()
            )
        }

        val fetchStart = System.currentTimeMillis()
        val dl = downloader.downloadAndCheck(normalized) { content ->
            if (content.lineSequence().any { it.contains(',') }) null else "Unexpected file format"
        }
        val fetchMs = System.currentTimeMillis() - fetchStart

        when (dl) {
            is FeedDownloadResult.Success -> {
                val parseStart = System.currentTimeMillis()
                val (manifest, programs) = withContext(Dispatchers.Default) {
                    val parsed = ManifestParser.parse(dl.content)
                    parsed to FeedCatalogResolver.resolvePrograms(parsed)
                }
                val parseMs = System.currentTimeMillis() - parseStart

                if (manifest.programs.isEmpty() && manifest.feeds.isEmpty()) {
                    val errMsg = manifest.errors.firstOrNull() ?: "No programs or feed links found in manifest CSV."
                    val report = FeedCheckReport(
                        checkedAtMillis = System.currentTimeMillis(),
                        triggerLabel = "Initial setup",
                        summaryLine = errMsg,
                        entries = listOf(
                            FeedDiagnosticEntry(
                                feedLabel = "Manifest",
                                feedKind = "manifest",
                                hostOnly = dl.metadata.hostOnly.ifBlank { host },
                                httpStatus = dl.metadata.httpStatus,
                                redirectCount = dl.metadata.redirectCount,
                                bytesDownloaded = dl.metadata.bytesDownloaded,
                                outcome = "Failed: $errMsg"
                            )
                        ),
                        timingsMs = StageTimingsMs(
                            fetchMs = fetchMs,
                            parseMs = parseMs,
                            totalMs = System.currentTimeMillis() - totalStart
                        )
                    )
                    feedPrefs.saveLastCheckReport(report)
                    return@withContext ManifestSetupResult(
                        isSuccess = false,
                        normalizedUrl = normalized,
                        hostOnly = dl.metadata.hostOnly.ifBlank { host },
                        errorMessage = errMsg,
                        diagnosticReport = report.toShareableText()
                    )
                }

                feedPrefs.setManifestUrl(normalized)
                cache.saveManifest(dl.content)
                feedPrefs.setLastCheckTime(System.currentTimeMillis())
                ManifestSetupResult(
                    isSuccess = true,
                    normalizedUrl = normalized,
                    hostOnly = dl.metadata.hostOnly.ifBlank { host },
                    programs = programs
                )
            }
            is FeedDownloadResult.Failure -> {
                val extraHint = if (FeedLinkTester.isGoogleSheetsHtmlViewUrl(rawUrl) &&
                    dl.reason.contains("web page", ignoreCase = true)
                ) {
                    " Share the sheet as 'Anyone with the link can view' first."
                } else {
                    ""
                }
                val errMsg = dl.reason + extraHint
                val meta = dl.metadata
                val report = FeedCheckReport(
                    checkedAtMillis = System.currentTimeMillis(),
                    triggerLabel = "Initial setup",
                    summaryLine = errMsg,
                    entries = listOf(
                        FeedDiagnosticEntry(
                            feedLabel = "Manifest",
                            feedKind = "manifest",
                            hostOnly = meta.hostOnly.ifBlank { host },
                            httpStatus = meta.httpStatus,
                            redirectCount = meta.redirectCount,
                            bytesDownloaded = meta.bytesDownloaded,
                            outcome = if (dl.isNetworkError) "Offline / unreachable" else "Failed: ${dl.reason}"
                        )
                    ),
                    timingsMs = StageTimingsMs(
                        fetchMs = fetchMs,
                        totalMs = System.currentTimeMillis() - totalStart
                    )
                )
                feedPrefs.saveLastCheckReport(report)
                ManifestSetupResult(
                    isSuccess = false,
                    normalizedUrl = normalized,
                    hostOnly = meta.hostOnly.ifBlank { host },
                    errorMessage = errMsg,
                    diagnosticReport = report.toShareableText()
                )
            }
        }
    }

    suspend fun importOfflineStagedFiles(
        files: List<OfflineStagedCsvFile>,
        batchCode: String?,
        programId: String,
        onProgress: (FirstSetupProgressEvent) -> Unit = {}
    ): OfflineCsvImportSummary = withContext(Dispatchers.IO) {
        val totalStart = System.currentTimeMillis()
        val now = System.currentTimeMillis()
        val targetBatch = batchCode?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedProgramId = programId.ifBlank { TimetableRegistry.CUSTOM_CSV_PROGRAM_ID }
        var classesImported = 0
        var changesApplied = 0
        var holidaysImported = 0
        var announcementsImported = 0
        var assignmentsImported = 0
        var batchesFound = 0
        var hasManifest = false
        val warnings = mutableListOf<String>()

        onProgress(
            FirstSetupProgressEvent(
                step = FirstSetupStep.DOWNLOADING_FEEDS,
                completedFeeds = 0,
                totalFeeds = files.size,
                currentFeedName = files.firstOrNull()?.fileName.orEmpty()
            )
        )

        val collectedBatches = mutableListOf<ManifestBatch>()
        val collectedNoClassResults = mutableListOf<NoClassParseResult>()
        val eventsToInsert = mutableListOf<TimetableEvent>()
        val changesToApply = mutableListOf<Pair<String, List<io.github.introbird.classtrack.data.model.TimetableChange>>>()
        val parsedAssignmentEntries = mutableListOf<FeedAssignmentEntry>()
        var hasValidAssignmentCsv = false
        val cachedAnnouncementsToPersist = mutableListOf<Triple<String, String, List<FeedAnnouncement>>>()
        val cachedAssignmentsToPersist = mutableListOf<Pair<String, String>>()
        val offlineLabelSlug = { name: String ->
            name.substringBeforeLast('.').trim().ifBlank { "offline" }.take(28)
        }

        val parseStart = System.currentTimeMillis()
        withContext(Dispatchers.Default) {
            // Process manifest & batch files first so subsequent files benefit if needed
            for (file in files) {
                when (file.selectedType) {
                    CsvDetectedType.MANIFEST -> {
                        val parsed = ManifestParser.parse(file.csvContent)
                        if (parsed.programs.isNotEmpty() || parsed.feeds.isNotEmpty()) {
                            cache.saveManifest(file.csvContent)
                            hasManifest = true
                            warnings.addAll(parsed.warnings.take(3))
                        } else {
                            warnings.addAll(parsed.errors.take(2))
                        }
                    }
                    CsvDetectedType.BATCH -> {
                        val parsed = OfflineCsvBatchImporter.parseBatchCsv(file.csvContent)
                        collectedBatches.addAll(parsed.batches)
                        batchesFound += parsed.batches.size
                        warnings.addAll(parsed.errors.take(2))
                    }
                    else -> Unit
                }
            }

            if (collectedBatches.isNotEmpty() && !hasManifest && cache.readManifest() == null) {
                val syntheticManifest = buildString {
                    appendLine("program,${TimetableRegistry.CUSTOM_CSV_PROGRAM_ID},Offline class schedule,available")
                    for (b in collectedBatches) {
                        appendLine("batch,${TimetableRegistry.CUSTOM_CSV_PROGRAM_ID},${b.batchCode},${b.letter},${b.rollFrom ?: ""},${b.rollTo ?: ""}")
                    }
                }
                cache.saveManifest(syntheticManifest)
            }

            files.forEachIndexed { index, file ->
                when (file.selectedType) {
                    CsvDetectedType.TIMETABLE -> {
                        val parsed = FeedTimetableParser.parse(
                            csvContent = file.csvContent,
                            programId = resolvedProgramId,
                            batchCode = targetBatch,
                            originSource = "CSV_IMPORT",
                            feedLabel = offlineLabelSlug(file.fileName),
                            now = now
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            eventsToInsert.addAll(parsed.events)
                            classesImported += parsed.events.size
                            warnings.addAll(parsed.errors.take(2).map { "${file.fileName} row ${it.lineNumber}: ${it.errorMessage}" })
                        }
                    }

                    CsvDetectedType.PATTERN -> {
                        val parsed = PatternExpander.parse(
                            csvContent = file.csvContent,
                            programId = resolvedProgramId,
                            batchCode = targetBatch,
                            originSource = "CSV_IMPORT",
                            feedLabel = offlineLabelSlug(file.fileName),
                            now = now
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            eventsToInsert.addAll(parsed.events)
                            classesImported += parsed.events.size
                            warnings.addAll(parsed.errors.take(2).map { "${file.fileName} row ${it.lineNumber}: ${it.errorMessage}" })
                        }
                    }

                    CsvDetectedType.ROTATION -> {
                        val parsed = RotationExpander.parse(
                            csvContent = file.csvContent,
                            programId = resolvedProgramId,
                            batchCode = targetBatch,
                            originSource = "CSV_IMPORT",
                            feedLabel = offlineLabelSlug(file.fileName),
                            now = now
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            eventsToInsert.addAll(parsed.events)
                            classesImported += parsed.events.size
                            warnings.addAll(parsed.errors.take(2).map { "${file.fileName} row ${it.lineNumber}: ${it.errorMessage}" })
                        }
                    }

                    CsvDetectedType.CHANGES -> {
                        val key = "offline|changes|${offlineLabelSlug(file.fileName).lowercase()}"
                        val parsed = ChangesFeedParser.parse(
                            csvContent = file.csvContent,
                            programId = resolvedProgramId,
                            feedKey = key,
                            now = now
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            changesToApply.add(key to parsed.changes)
                            changesApplied += parsed.changes.size
                            warnings.addAll(parsed.errors.take(2))
                        }
                    }

                    CsvDetectedType.FA -> {
                        val parsed = FaFeedParser.parse(
                            csvContent = file.csvContent,
                            programId = resolvedProgramId,
                            batchCode = targetBatch,
                            feedLabel = offlineLabelSlug(file.fileName),
                            now = now
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            eventsToInsert.addAll(parsed.events)
                            classesImported += parsed.events.size
                            warnings.addAll(parsed.errors.take(2).map { "${file.fileName} row ${it.lineNumber}: ${it.errorMessage}" })
                        }
                    }

                    CsvDetectedType.NOCLASS -> {
                        val parsed = NoClassFeedParser.parse(
                            csvContent = file.csvContent,
                            feedLabel = offlineLabelSlug(file.fileName)
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            collectedNoClassResults.add(parsed)
                            warnings.addAll(parsed.errors.take(2))
                        }
                    }

                    CsvDetectedType.ANNOUNCEMENT -> {
                        val label = offlineLabelSlug(file.fileName)
                        val parsed = AnnouncementFeedParser.parse(
                            csvContent = file.csvContent,
                            batchCode = targetBatch,
                            feedLabel = label
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else {
                            val feedKey = "announcement|offline:${label.lowercase()}"
                            cachedAnnouncementsToPersist.add(Triple(feedKey, label, parsed.announcements))
                            cache.saveFeedByKey(feedKey, file.csvContent)
                            feedPrefs.upsertFeedDescriptor(
                                CachedFeedDescriptor(
                                    feedKey = feedKey,
                                    kind = FeedKind.ANNOUNCEMENT,
                                    programId = "*",
                                    label = label,
                                    version = 1
                                )
                            )
                            feedPrefs.recordKnownAnnouncementIds(parsed.announcements.map { it.id })
                            announcementsImported += parsed.announcements.size
                            warnings.addAll(parsed.errors.take(2))
                        }
                    }

                    CsvDetectedType.ASSIGNMENT -> {
                        val label = offlineLabelSlug(file.fileName)
                        val parsed = AssignmentFeedParser.parse(
                            csvContent = file.csvContent,
                            batchCode = targetBatch,
                            feedLabel = label
                        )
                        if (parsed.limitError != null) {
                            warnings.add("${file.fileName}: ${parsed.limitError}")
                        } else if (!parsed.isValidPayload) {
                            warnings.add("${file.fileName}: ${parsed.errors.firstOrNull() ?: "Invalid assignment CSV."}")
                        } else {
                            hasValidAssignmentCsv = true
                            val feedKey = "assignment|offline:${label.lowercase()}"
                            cachedAssignmentsToPersist.add(feedKey to label)
                            cache.saveFeedByKey(feedKey, file.csvContent)
                            feedPrefs.upsertFeedDescriptor(
                                CachedFeedDescriptor(
                                    feedKey = feedKey,
                                    kind = FeedKind.ASSIGNMENT,
                                    programId = "*",
                                    label = label,
                                    version = 1
                                )
                            )
                            parsedAssignmentEntries.addAll(parsed.entries)
                            assignmentsImported += parsed.entries.size
                            warnings.addAll(parsed.errors.take(2))
                        }
                    }

                    CsvDetectedType.MANIFEST, CsvDetectedType.BATCH, CsvDetectedType.UNKNOWN -> Unit
                }
                onProgress(
                    FirstSetupProgressEvent(
                        step = FirstSetupStep.DOWNLOADING_FEEDS,
                        completedFeeds = index + 1,
                        totalFeeds = files.size,
                        currentFeedName = file.fileName
                    )
                )
            }
        }
        val parseMs = System.currentTimeMillis() - parseStart

        onProgress(
            FirstSetupProgressEvent(
                step = FirstSetupStep.BUILDING_SCHEDULE,
                completedFeeds = files.size,
                totalFeeds = files.size
            )
        )

        val (existingEvents, existingAssignments) = coroutineScope {
            val evDef = async { db.timetableEventDao().getAllEvents().first() }
            val asDef = async { db.assignmentDao().getAllAssignments().first() }
            evDef.await() to asDef.await()
        }

        val mergeStart = System.currentTimeMillis()
        val (eventUpdates, eventInserts, assignmentPlan, mergedHolidays) = withContext(Dispatchers.Default) {
            val toInsertFinal = mutableListOf<TimetableEvent>()
            val toUpdateFinal = mutableListOf<TimetableEvent>()
            if (eventsToInsert.isNotEmpty()) {
                val existingBySlot = existingEvents
                    .filter { !it.slotKey.isNullOrBlank() }
                    .associateBy { it.slotKey!! }
                for (ev in eventsToInsert) {
                    val existing = ev.slotKey?.let { existingBySlot[it] }
                    if (existing != null && !existing.isEdited) {
                        toUpdateFinal.add(
                            existing.copy(
                                date = ev.date,
                                startTime = ev.startTime,
                                endTime = ev.endTime,
                                subject = ev.subject,
                                topic = ev.topic,
                                faculty = ev.faculty,
                                venue = ev.venue,
                                seriesId = ev.seriesId,
                                color = ev.color,
                                eventType = ev.eventType,
                                tag = ev.tag,
                                isCancelled = false,
                                updatedAt = now
                            )
                        )
                    } else if (existing == null) {
                        toInsertFinal.add(ev)
                    }
                }
            }
            val aPlan = if (parsedAssignmentEntries.isNotEmpty() || hasValidAssignmentCsv) {
                FeedMergeEngine.planAssignmentMerge(
                    existingAssignments = existingAssignments,
                    incomingEntries = parsedAssignmentEntries,
                    now = now
                )
            } else {
                null
            }
            val holidays = if (collectedNoClassResults.isNotEmpty()) {
                NoClassFeedParser.mergeByPrecedence(collectedNoClassResults)
            } else {
                emptyList()
            }
            Tuple4(toUpdateFinal, toInsertFinal, aPlan, holidays)
        }
        val mergeMs = System.currentTimeMillis() - mergeStart

        val dbWriteStart = System.currentTimeMillis()
        db.withTransaction {
            val changeDao = db.timetableChangeDao()
            for ((key, changes) in changesToApply) {
                changeDao.deleteByFeedKey(key)
                if (changes.isNotEmpty()) {
                    changeDao.upsertAll(changes)
                }
            }
            assignmentPlan?.let { aPlan ->
                if (aPlan.totalChanges > 0) {
                    val assignmentDao = db.assignmentDao()
                    if (aPlan.itemsToDelete.isNotEmpty()) assignmentDao.deleteAssignments(aPlan.itemsToDelete)
                    if (aPlan.itemsToUpdate.isNotEmpty()) assignmentDao.updateAssignments(aPlan.itemsToUpdate)
                    if (aPlan.itemsToInsert.isNotEmpty()) assignmentDao.insertAssignments(aPlan.itemsToInsert)
                }
            }
            val eventDao = db.timetableEventDao()
            if (eventUpdates.isNotEmpty()) eventDao.updateEvents(eventUpdates)
            if (eventInserts.isNotEmpty()) eventDao.insertEvents(eventInserts)
            if (mergedHolidays.isNotEmpty()) {
                db.academicHolidayDao().insertHolidays(mergedHolidays)
                holidaysImported += mergedHolidays.size
            }
            DuplicateFeedEventCleaner.cleanDatabase(eventDao)
        }
        val dbWriteMs = System.currentTimeMillis() - dbWriteStart

        val offlineDeletedAssignments = assignmentPlan?.itemsToDelete.orEmpty()
        if (offlineDeletedAssignments.isNotEmpty()) {
            ReminderScheduler.cancelForRemovedAssignments(context, offlineDeletedAssignments)
        }

        val summary = OfflineCsvImportSummary(
            classesImported = classesImported,
            changesApplied = changesApplied,
            holidaysImported = holidaysImported,
            announcementsImported = announcementsImported,
            assignmentsImported = assignmentsImported,
            batchesFound = batchesFound,
            hasManifest = hasManifest,
            warnings = warnings.distinct().take(6)
        )
        if (summary.totalItems > 0) {
            feedPrefs.setLastUpdatedTime(now)
        }
        feedPrefs.saveLastCheckReport(
            FeedCheckReport(
                checkedAtMillis = now,
                triggerLabel = "Offline CSV import",
                summaryLine = summary.toNoticeText(),
                timingsMs = StageTimingsMs(
                    parseMs = parseMs,
                    mergeMs = mergeMs,
                    dbWriteMs = dbWriteMs,
                    totalMs = System.currentTimeMillis() - totalStart
                )
            )
        )
        summary
    }

    private data class EntryFetchOutcome(
        val entry: ManifestFeedEntry,
        val rawCsv: String?,
        val metadata: FeedDownloadMetadata,
        val installedVersion: Int,
        val wasDownloaded: Boolean,
        val errorReason: String? = null,
        val isOffline: Boolean = false
    )

    private data class Tuple4<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private data class ProgramLoadParseBundle(
        val scheduleByKey: Map<String, List<TimetableEvent>>,
        val scheduleVersions: List<Triple<ManifestFeedEntry, Int, Boolean>>,
        val changesByKey: Map<String, List<io.github.introbird.classtrack.data.model.TimetableChange>>,
        val faByKey: Map<String, List<TimetableEvent>>,
        val parsedNoClassList: List<NoClassParseResult>,
        val activeAnnouncements: List<FeedAnnouncement>,
        val parsedAssignmentEntries: List<FeedAssignmentEntry>,
        val assignmentDownloadFailed: Boolean = false,
        val failedAssignmentFeedKeys: Set<String> = emptySet(),
        val versionedOtherKeys: List<Triple<ManifestFeedEntry, Int, FeedKind?>>
    )

    private data class ProgramLoadMergeBundle(
        val timetablePlan: FeedMergePlan?,
        val changePlan: ChangesFeedMergePlan?,
        val faPlan: FeedMergePlan?,
        val noClassDeleteIds: List<String>,
        val noClassInsert: List<AcademicHoliday>,
        val assignmentPlan: AssignmentFeedMergePlan?
    )

    companion object {
        private const val KEY_PROGRAM_ID = "program_id"
        private const val KEY_BATCH = "batch"
    }
}

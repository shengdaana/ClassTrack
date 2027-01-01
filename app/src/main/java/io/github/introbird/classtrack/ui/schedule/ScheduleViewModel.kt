package io.github.introbird.classtrack.ui.schedule

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.ImportedEventDetail
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.data.repository.AssignmentRepository
import io.github.introbird.classtrack.data.repository.EventRepository
import io.github.introbird.classtrack.data.repository.HolidayRepository
import io.github.introbird.classtrack.data.repository.PersonalReminderRepository
import io.github.introbird.classtrack.data.repository.TimetableChangeRepository
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.csv.CsvExporter
import io.github.introbird.classtrack.domain.csv.CsvParser
import io.github.introbird.classtrack.domain.details.DetailsCsvParser
import io.github.introbird.classtrack.domain.details.DetailsImportReport
import io.github.introbird.classtrack.domain.details.DetailsOverlayMatcher
import io.github.introbird.classtrack.domain.feed.SetupLinkParseResult
import io.github.introbird.classtrack.domain.feed.SetupLinkParser
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.AppOpenCheckThrottle
import io.github.introbird.classtrack.domain.feed.CheckTrigger
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.feed.CompositeScheduleResult
import io.github.introbird.classtrack.domain.feed.CsvDetectedType
import io.github.introbird.classtrack.domain.feed.DuplicateFeedEventCleaner
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry
import io.github.introbird.classtrack.domain.feed.FeedCheckOutcome
import io.github.introbird.classtrack.domain.feed.FeedCheckReport
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedKind
import io.github.introbird.classtrack.domain.feed.FeedLinkTestReport
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.feed.FeedMergeEngine
import io.github.introbird.classtrack.domain.feed.FeedPreferences
import io.github.introbird.classtrack.domain.feed.FeedPullRefreshCoordinator
import io.github.introbird.classtrack.domain.feed.FeedSyncOrchestrator
import io.github.introbird.classtrack.domain.feed.FeedUpdateProposal
import io.github.introbird.classtrack.domain.feed.FirstSetupProgressEvent
import io.github.introbird.classtrack.domain.feed.FirstSetupRetrySource
import io.github.introbird.classtrack.domain.feed.FirstSetupStep
import io.github.introbird.classtrack.domain.feed.FirstSetupUiState
import io.github.introbird.classtrack.domain.feed.OfflineCsvBatchImporter
import io.github.introbird.classtrack.domain.feed.OfflineStagedCsvFile
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.notifications.NotificationDefaults
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.timetable.EditScope
import io.github.introbird.classtrack.domain.timetable.NoClassVisibilityHelper
import io.github.introbird.classtrack.domain.timetable.OnboardingPolicy
import io.github.introbird.classtrack.domain.timetable.PendingAssignmentMarkerHelper
import io.github.introbird.classtrack.domain.timetable.ScopedActionType
import io.github.introbird.classtrack.domain.timetable.ScopedEventEditor
import io.github.introbird.classtrack.domain.update.GitHubReleaseChecker
import io.github.introbird.classtrack.domain.update.GitHubReleaseResult
import io.github.introbird.classtrack.domain.update.VersionComparator
import io.github.introbird.classtrack.domain.timetable.TimeDisplayFormat
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.notifications.ClassTrackAlarmReceiver
import io.github.introbird.classtrack.notifications.FeedSyncScheduler
import io.github.introbird.classtrack.notifications.ReminderScheduler
import io.github.introbird.classtrack.ui.theme.AgendaStyle
import io.github.introbird.classtrack.ui.theme.AgendaStylePreference
import io.github.introbird.classtrack.ui.theme.AppThemeId
import io.github.introbird.classtrack.ui.theme.AppearanceMode
import io.github.introbird.classtrack.widget.WidgetScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class CalendarViewMode {
    DAY,
    WEEK,
    MONTH,
    EVENTS,
    ASSIGNMENTS
}

enum class AssignmentFilter {
    PENDING,
    DONE,
    ALL
}

enum class WeekLayoutMode {
    GRID,
    LIST
}

enum class PlannerTabMode {
    ASSESSMENTS,
    ANNOUNCEMENTS,
    MY_REMINDERS
}

data class SubjectAssignmentSummary(
    val subjectKey: String,
    val displaySubject: String,
    val pendingCount: Int,
    val doneCount: Int,
    val primaryFeedPostedBy: String? = null
)

data class AssignmentDateGroup(
    val date: String,
    val items: List<AssignmentItem>
)

data class PendingScopeRequest(
    val actionType: ScopedActionType,
    val originalEvent: TimetableEvent,
    val draftEvent: TimetableEvent? = null,
    val onlyThisCount: Int,
    val thisAndFollowingCount: Int,
    val allInSeriesCount: Int,
    val dateChanged: Boolean = false
)

data class PendingScopedDelete(
    val eventsToDelete: List<TimetableEvent>,
    val scope: EditScope
)

sealed class EventUndoSnapshot {
    data class Updated(val previousEvents: List<TimetableEvent>) : EventUndoSnapshot()
    data class Deleted(val deletedEvents: List<TimetableEvent>) : EventUndoSnapshot()
}

data class ScheduleUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val viewMode: CalendarViewMode = CalendarViewMode.DAY,
    val showCancelledEvents: Boolean = true,
    val selectedEventTypeFilter: EventType? = null,
    val searchQuery: String = "",
    val isAddEditSheetOpen: Boolean = false,
    val editingEvent: TimetableEvent? = null,
    val initialEventTypeForAdd: EventType = EventType.LECTURE,
    val initialStartTimeForAdd: String? = null,
    val selectedClassIdForDetail: String? = null,
    val isClassDetailSheetOpen: Boolean = false,
    val returnToDetailAfterEdit: Boolean = false,
    val selectedAssignmentSubjectKey: String? = null,
    val selectedAssignmentSubjectName: String? = null,
    val assignmentFilter: AssignmentFilter = AssignmentFilter.PENDING,
    val selectedAssignmentIdForDetail: String? = null,
    val isAddSubjectAssignmentOpen: Boolean = false,
    val addAssignmentInitialSubject: String? = null,
    val isAddAssignmentSubjectLocked: Boolean = false,
    val pendingScopeRequest: PendingScopeRequest? = null,
    val pendingScopedDelete: PendingScopedDelete? = null,
    val isCsvImportDialogOpen: Boolean = false,
    val isImportProcessing: Boolean = false,
    val isHolidayManagerOpen: Boolean = false,
    val isPackageManagerOpen: Boolean = false,
    val isExportDialogOpen: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val exportedCsvContent: String? = null,
    val userNotice: String? = null,
    val userNoticeId: Long = 0L,
    val userNoticeHasUndo: Boolean = false,
    // Conflict state
    val pendingImportEvents: List<TimetableEvent> = emptyList(),
    val detectedConflicts: List<ConflictDetector.Conflict> = emptyList(),
    val importParseErrors: List<CsvParser.ParseError> = emptyList(),
    val isConflictResolutionOpen: Boolean = false,
    val selectedBuiltInBatch: String = "",
    val selectedProgramId: String = "",
    val rollNumberInput: String = "",
    val isOnboardingResolved: Boolean = false,
    val isOnboardingDone: Boolean = true,
    val isReopeningOnboarding: Boolean = false,
    val weekLayoutMode: WeekLayoutMode = WeekLayoutMode.GRID,
    val notifyClasses: Boolean = false,
    val notifyPersonal: Boolean = false,
    val notifyDeadlines: Boolean = false,
    val notifyAssessments: Boolean = false,
    val notifyAnnouncements: Boolean = false,
    val notifyScheduleChanges: Boolean = true,
    val notifyLeadMinutes: Int = 10,
    val isYearBatchPickerOpen: Boolean = false,
    val isCsvFromProgramSetup: Boolean = false,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val lightThemeId: AppThemeId = AppThemeId.CLASSIC_LIGHT,
    val darkThemeId: AppThemeId = AppThemeId.CLASSIC_DARK,
    val isThemesScreenOpen: Boolean = false,
    val plannerTabMode: PlannerTabMode = PlannerTabMode.ASSESSMENTS,
    val availablePrograms: List<TimetableProgram> = emptyList(),
    val manifestUrl: String = FeedConfig.MANIFEST_URL,
    val autoUpdateFeeds: Boolean = true,
    val feedCheckFrequency: FeedCheckFrequency = FeedCheckFrequency.A_FEW_TIMES_A_DAY,
    val nextFeedCheckMillis: Long? = null,
    val lastFeedCheckTimeMillis: Long = 0L,
    val lastFeedUpdatedTimeMillis: Long = 0L,
    val lastCheckReport: FeedCheckReport? = null,
    val feedCheckHistory: List<FeedCheckHistoryEntry> = emptyList(),
    val isBatteryHintDismissed: Boolean = false,
    val installedTimetableVersion: Int = 0,
    val installedFaVersion: Int = 0,
    val installedNoClassVersion: Int = 0,
    val isCheckingFeeds: Boolean = false,
    val isPullRefreshing: Boolean = false,
    val pendingFeedProposal: FeedUpdateProposal? = null,
    val showScheduledOnNoClassDays: Boolean = false,
    val showMonthPostings: Boolean = false,
    val announcements: List<FeedAnnouncement> = emptyList(),
    val readAnnouncementIds: Set<String> = emptySet(),
    val unreadAnnouncementCount: Int = 0,
    val assignmentPostedByMap: Map<String, String> = emptyMap(),
    val mutedAssessmentIds: Set<String> = emptySet(),
    val mutedAssignmentIds: Set<String> = emptySet(),
    val timeDisplayFormat: TimeDisplayFormat = TimeDisplayFormat.FOLLOW_SYSTEM,
    val agendaStyle: AgendaStyle = AgendaStyle.ICON_TIMELINE,
    val showSubjectBanners: Boolean = false,
    val enableEventEffects: Boolean = true,
    val tellMeAboutNewVersions: Boolean = false,
    val latestAvailableVersion: String? = null,
    val latestReleaseUrl: String? = null,
    val dismissedUpdateVersion: String? = null,
    val isCheckingAppRelease: Boolean = false,
    val lastAppReleaseCheckMillis: Long = 0L,
    val appReleaseCheckError: String? = null,
    val showFriendlyAlertsOnboarding: Boolean = false,
    val showRecommendedAlertsCard: Boolean = false,
    val showQuietTurnOnAlertsCard: Boolean = false,
    val pendingSetupLink: SetupLinkParseResult.Valid? = null,
    val isAddDetailsWithAiOpen: Boolean = false,
    val lastDetailsImportReport: DetailsImportReport? = null,
    val isTipsScreenOpen: Boolean = false,
    val hasUnreadTips: Boolean = true,
    val showTipOfTheDay: Boolean = true,
    val tipOfTheDayDismissedDate: String? = null,
    val showWhatsNewDialog: Boolean = false,
    val expandedSettingsSections: Set<String> = setOf("updates"),
    val settingsScrollTarget: String? = null,
    val pendingAnnouncementIdToOpen: String? = null,
    val isCheckingOnboardingManifest: Boolean = false,
    val onboardingManifestError: String? = null,
    val firstSetupState: FirstSetupUiState = FirstSetupUiState(),
    val stagedOfflineFiles: List<OfflineStagedCsvFile> = emptyList(),
    val offlineImportBatchFilter: String = "",
    val isSetupGuideOpen: Boolean = false,
    val isTestingFeedLink: Boolean = false,
    val linkTestReport: FeedLinkTestReport? = null,
    val syllabusDialogEvent: TimetableEvent? = null,
    val isPersonalReminderSheetOpen: Boolean = false,
    val editingPersonalReminder: PersonalReminder? = null
)

private data class NotificationSchedulingInputs(
    val events: List<TimetableEvent>,
    val assignments: List<AssignmentItem>,
    val personalReminders: List<PersonalReminder>,
    val prefs: NotificationPreferences
)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val prefs = application.getSharedPreferences("student_utility_prefs", Context.MODE_PRIVATE)
    val eventRepository = EventRepository(db.timetableEventDao(), db.academicHolidayDao())
    val holidayRepository = HolidayRepository(db.academicHolidayDao())
    val assignmentRepository = AssignmentRepository(db.assignmentDao())
    val timetableChangeRepository = TimetableChangeRepository(db.timetableChangeDao())
    val personalReminderRepository = PersonalReminderRepository(db.personalReminderDao())
    private val importedEventDetailDao = db.importedEventDetailDao()
    val conflictDetector = ConflictDetector(eventRepository, holidayRepository)
    private val csvParser = CsvParser()
    private val csvExporter = CsvExporter()
    private val feedPrefs = FeedPreferences(application)
    private val feedOrchestrator = FeedSyncOrchestrator(application)
    private val pullRefreshCoordinator = FeedPullRefreshCoordinator()

    private var pendingUndoSnapshot: EventUndoSnapshot? = null
    private var firstSetupJob: Job? = null
    private var lastVerifyRawUrl: String = ""
    private var lastVerifyOnPrograms: (() -> Unit)? = null
    private var lastVerifyOnBatch: (() -> Unit)? = null
    private var lastLoadBatch: String = ""
    private var lastLoadProgramId: String = ""

    private val _uiState = MutableStateFlow(
        buildInitialUiState()
    )
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    private fun buildInitialUiState(): ScheduleUiState {
        val programs = feedOrchestrator.loadCachedPrograms()
        val hasOnboardingPref = prefs.contains(KEY_ONBOARDING_DONE)
        val onboardingPref = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        val hasExistingPrefs = prefs.contains(KEY_BATCH) ||
            prefs.contains(KEY_PROGRAM_ID) ||
            prefs.getBoolean(KEY_SAMPLE_SEEDED, false)
        val programId = prefs.getString(KEY_PROGRAM_ID, "") ?: ""
        val batch = if (programId.isBlank() && !hasExistingPrefs) "" else readSavedBatch(programId, programs)
        val rollPref = prefs.getString(KEY_ROLL_NUMBER, "").orEmpty()
        val resolvedSynchronously = hasOnboardingPref || hasExistingPrefs
        val initialDone = if (hasOnboardingPref) onboardingPref else hasExistingPrefs
        if (!hasOnboardingPref && hasExistingPrefs) {
            prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        }
        val initialReadIds = feedPrefs.getReadAnnouncementIds()
        val initialAnnouncements = feedOrchestrator.loadActiveCachedAnnouncements(programId, batch)
        val initialUnreadCount = AnnouncementFeedParser.unreadCount(initialAnnouncements, initialReadIds)
        val initialPostedByMap = feedOrchestrator.loadCachedAssignmentPostedByMap(programId)
        return ScheduleUiState(
            selectedBuiltInBatch = batch,
            selectedProgramId = programId,
            rollNumberInput = rollPref,
            isOnboardingResolved = resolvedSynchronously,
            isOnboardingDone = initialDone,
            weekLayoutMode = readSavedWeekLayout(),
            notifyClasses = prefs.getBoolean(KEY_NOTIFY_CLASSES, false),
            notifyPersonal = prefs.getBoolean(KEY_NOTIFY_PERSONAL, false),
            notifyDeadlines = prefs.getBoolean(KEY_NOTIFY_DEADLINES, false),
            notifyAssessments = prefs.getBoolean(KEY_NOTIFY_ASSESSMENTS, false),
            notifyAnnouncements = feedPrefs.isNotifyAnnouncementsEnabled(),
            notifyScheduleChanges = feedPrefs.isNotifyScheduleChangesEnabled(),
            notifyLeadMinutes = prefs.getInt(KEY_NOTIFY_LEAD_MINUTES, 10),
            showRecommendedAlertsCard = initialDone &&
                !prefs.getBoolean(KEY_ALERTS_RECOMMENDED_CARD_DISMISSED, false) &&
                !(prefs.getBoolean(KEY_NOTIFY_DEADLINES, false) &&
                    prefs.getBoolean(KEY_NOTIFY_ASSESSMENTS, false) &&
                    feedPrefs.isNotifyAnnouncementsEnabled() &&
                    feedPrefs.isNotifyScheduleChangesEnabled()),
            showQuietTurnOnAlertsCard = prefs.getBoolean(KEY_ALERTS_PERMISSION_DECLINED, false) &&
                !prefs.getBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, false),
            appearanceMode = AppearanceMode.fromPrefValue(prefs.getString(KEY_APPEARANCE_MODE, null)),
            lightThemeId = AppThemeId.fromPrefValue(
                prefs.getString(KEY_LIGHT_THEME_ID, null),
                AppThemeId.CLASSIC_LIGHT
            ).let { if (it.isDark) AppThemeId.CLASSIC_LIGHT else it },
            darkThemeId = AppThemeId.fromPrefValue(
                prefs.getString(KEY_DARK_THEME_ID, null),
                AppThemeId.CLASSIC_DARK
            ).let { if (!it.isDark) AppThemeId.CLASSIC_DARK else it },
            availablePrograms = programs,
            manifestUrl = feedPrefs.getRawManifestUrl(),
            autoUpdateFeeds = feedPrefs.isAutoUpdateEnabled(),
            feedCheckFrequency = feedPrefs.getCheckFrequency(),
            nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
            lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
            lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
            lastCheckReport = feedPrefs.getLastCheckReport(),
            feedCheckHistory = feedPrefs.getCheckHistory(),
            isBatteryHintDismissed = feedPrefs.isBatteryHintDismissed(),
            installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
            installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
            installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS),
            announcements = initialAnnouncements,
            readAnnouncementIds = initialReadIds,
            unreadAnnouncementCount = initialUnreadCount,
            assignmentPostedByMap = initialPostedByMap,
            mutedAssessmentIds = ReminderScheduler.getMutedAssessmentIds(getApplication()),
            mutedAssignmentIds = ReminderScheduler.getMutedAssignmentIds(getApplication()),
            timeDisplayFormat = TimeFormatHelper.readPreference(getApplication()),
            agendaStyle = AgendaStylePreference.readAndMigrateOnce(prefs),
            showSubjectBanners = prefs.getBoolean(KEY_SHOW_SUBJECT_BANNERS, false),
            showMonthPostings = prefs.getBoolean(KEY_SHOW_MONTH_POSTINGS, false),
            enableEventEffects = prefs.getBoolean(KEY_ENABLE_EVENT_EFFECTS, true),
            tellMeAboutNewVersions = prefs.getBoolean(KEY_TELL_ME_ABOUT_NEW_VERSIONS, false),
            latestAvailableVersion = prefs.getString(KEY_LATEST_AVAILABLE_VERSION, null)
                ?.takeIf { VersionComparator.isNewer(it, io.github.introbird.classtrack.BuildConfig.VERSION_NAME) },
            latestReleaseUrl = prefs.getString(KEY_LATEST_RELEASE_URL, null)
                ?.takeIf { GitHubReleaseChecker.isAllowedReleasePageUrl(it) },
            dismissedUpdateVersion = prefs.getString(KEY_DISMISSED_UPDATE_VERSION, null),
            lastAppReleaseCheckMillis = prefs.getLong(KEY_LAST_APP_RELEASE_CHECK_MILLIS, 0L),
            hasUnreadTips = !prefs.getBoolean(KEY_TIPS_SEEN, false),
            showTipOfTheDay = prefs.getBoolean(KEY_SHOW_TIP_OF_THE_DAY, true),
            tipOfTheDayDismissedDate = prefs.getString(KEY_TIP_OF_DAY_DISMISSED_DATE, null),
            showWhatsNewDialog = initialDone && !prefs.getBoolean(KEY_WHATS_NEW_V9_SHOWN, false),
            expandedSettingsSections = prefs.getStringSet(KEY_SETTINGS_EXPANDED_SECTIONS, setOf("updates"))
                ?: setOf("updates")
        )
    }

    val compositeSchedule: StateFlow<CompositeScheduleResult> = combine(
        eventRepository.getAllEvents(),
        timetableChangeRepository.getAllChanges(),
        _uiState.map { it.selectedBuiltInBatch }.distinctUntilChanged()
    ) { events, changes, batch ->
        CompositeScheduleEngine.compose(events, changes, batch)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        CompositeScheduleResult(emptyList(), emptySet(), emptyMap())
    )

    val importedEventDetails: StateFlow<List<ImportedEventDetail>> = importedEventDetailDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEvents: StateFlow<List<TimetableEvent>> = combine(
        compositeSchedule,
        importedEventDetails,
        holidayRepository.getAllHolidays()
    ) { composite, details, holidays ->
        val holidayDates = holidays.map { it.date.trim() }.toSet()
        DetailsOverlayMatcher.applyOverlay(
            events = composite.events,
            details = details,
            holidayDates = holidayDates
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val overlayMetaByEventId: StateFlow<Map<String, OverlayEventMeta>> = compositeSchedule
        .map { it.overlayMetaByEventId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val allHolidays: StateFlow<List<AcademicHoliday>> = holidayRepository.getAllHolidays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val packageTags: StateFlow<List<String>> = eventRepository.getAllPackageTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedClassForDetail: StateFlow<TimetableEvent?> = combine(allEvents, _uiState) { events, state ->
        val targetId = state.selectedClassIdForDetail
        if (!state.isClassDetailSheetOpen || targetId == null) {
            null
        } else {
            events.find { it.id == targetId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allAssignments: StateFlow<List<AssignmentItem>> = assignmentRepository.getAllAssignments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPersonalReminders: StateFlow<List<PersonalReminder>> = personalReminderRepository.getAllReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dueTodayAssignmentsCount: StateFlow<Int> = allAssignments
        .map { items ->
            val todayIso = LocalDate.now().toString()
            items.count { !it.isDone && it.deadline?.trim() == todayIso }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingAssignmentCounts: StateFlow<Map<Pair<String, String>, Int>> = allAssignments
        .map { items -> PendingAssignmentMarkerHelper.buildPendingCountMap(items) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val assignmentSubjects: StateFlow<List<SubjectAssignmentSummary>> = combine(
        allAssignments,
        _uiState.map { it.assignmentPostedByMap }.distinctUntilChanged()
    ) { items, postedByMap ->
        items.groupBy { it.subjectKey }
            .map { (subjectKey, groupItems) ->
                val display = groupItems
                    .firstOrNull { it.subject.isNotBlank() }
                    ?.subject
                    ?.trim()
                    ?: subjectKey
                val pending = groupItems.count { !it.isDone }
                val done = groupItems.count { it.isDone }
                val postedBy = groupItems
                    .firstOrNull { AssignmentFeedParser.isFeedAssignment(it) }
                    ?.let { postedByMap[it.id] ?: "Faculty" }
                SubjectAssignmentSummary(
                    subjectKey = subjectKey,
                    displaySubject = display,
                    pendingCount = pending,
                    doneCount = done,
                    primaryFeedPostedBy = postedBy
                )
            }
            .sortedWith(
                compareByDescending<SubjectAssignmentSummary> { it.pendingCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displaySubject }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedSubjectDateGroups: StateFlow<List<AssignmentDateGroup>> = combine(allAssignments, _uiState) { items, state ->
        val key = state.selectedAssignmentSubjectKey ?: return@combine emptyList()
        val subjectItems = items.filter { it.subjectKey == key }
        val filtered = when (state.assignmentFilter) {
            AssignmentFilter.PENDING -> subjectItems.filter { !it.isDone }
            AssignmentFilter.DONE -> subjectItems.filter { it.isDone }
            AssignmentFilter.ALL -> subjectItems
        }
        filtered.groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
            .map { (date, groupItems) ->
                AssignmentDateGroup(date = date, items = groupItems)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedAssignmentForDetail: StateFlow<AssignmentItem?> = combine(allAssignments, _uiState) { items, state ->
        val id = state.selectedAssignmentIdForDetail ?: return@combine null
        items.find { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val detailAssignments: StateFlow<List<AssignmentItem>> = selectedClassForDetail
        .flatMapLatest { event ->
            if (event == null) {
                flowOf(emptyList())
            } else {
                assignmentRepository.getAssignmentsForSubjectAndDate(
                    subjectKey = AssignmentItem.normalizeSubjectKey(event.subject),
                    date = event.date
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Derived events for selected date
    val selectedDateEvents = combine(allEvents, allHolidays, _uiState) { events, holidays, state ->
        val dateStr = state.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val filtered = events.filter { event ->
            event.date == dateStr &&
                    (state.showCancelledEvents || !event.isCancelled) &&
                    (state.selectedEventTypeFilter == null || event.eventType == state.selectedEventTypeFilter) &&
                    (state.searchQuery.isBlank() ||
                            event.subject.contains(state.searchQuery, ignoreCase = true) ||
                            (event.topic?.contains(state.searchQuery, ignoreCase = true) == true) ||
                            (event.faculty?.contains(state.searchQuery, ignoreCase = true) == true) ||
                            (event.venue?.contains(state.searchQuery, ignoreCase = true) == true))
        }.sortedBy { it.startTime }
        NoClassVisibilityHelper.filterVisibleEvents(
            events = filtered,
            holidays = holidays,
            showScheduledOnNoClassDays = state.showScheduledOnNoClassDays
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        resolveInitialOnboardingState()
        viewModelScope.launch(Dispatchers.IO) {
            io.github.introbird.classtrack.domain.timetable.VenueCleanupHelper.runIfNeeded(
                context = getApplication(),
                prefs = prefs,
                eventDao = db.timetableEventDao()
            )
            val cleanedDuplicates = DuplicateFeedEventCleaner.runOnceOnUpgradeIfNeeded(
                prefs = prefs,
                eventDao = db.timetableEventDao()
            )
            val cleanedCancelledFa = DuplicateFeedEventCleaner.cleanCancelledFaEvents(
                eventDao = db.timetableEventDao()
            )
            if (cleanedDuplicates > 0 || cleanedCancelledFa > 0) {
                WidgetScheduler.triggerRefreshAsync(getApplication())
            }
            ReminderScheduler.rescheduleFromStorage(getApplication())
            FeedSyncScheduler.scheduleNextSync(getApplication())
            val refreshedCatalog = feedOrchestrator.refreshCatalogFromNetwork()
            _uiState.update { state ->
                val resolvedProgramId = if (state.selectedProgramId.isNotBlank() &&
                    !TimetableRegistry.isCustomCsv(state.selectedProgramId) &&
                    refreshedCatalog.none { it.id.equals(state.selectedProgramId, ignoreCase = true) && it.isAvailable }
                ) {
                    TimetableRegistry.findProgram(state.selectedProgramId, refreshedCatalog).id
                } else {
                    state.selectedProgramId
                }
                val resolvedProgram = TimetableRegistry.findProgram(resolvedProgramId, refreshedCatalog)
                state.copy(
                    availablePrograms = refreshedCatalog,
                    selectedProgramId = resolvedProgramId,
                    selectedBuiltInBatch = normalizeBatch(state.selectedBuiltInBatch, resolvedProgram),
                    lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                    lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                    nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
                    lastCheckReport = feedPrefs.getLastCheckReport(),
                    feedCheckHistory = feedPrefs.getCheckHistory()
                )
            }
            refreshCachedFeedUiState()
        }
        observeNotificationsScheduling()
    }

    @OptIn(FlowPreview::class)
    private fun observeNotificationsScheduling() {
        val prefsFlow = _uiState
            .map { state ->
                NotificationPreferences(
                    notifyClasses = state.notifyClasses,
                    notifyPersonal = state.notifyPersonal,
                    notifyDeadlines = state.notifyDeadlines,
                    leadMinutes = state.notifyLeadMinutes,
                    notifyAssessments = state.notifyAssessments,
                    mutedAssessmentIds = state.mutedAssessmentIds,
                    mutedAssignmentIds = state.mutedAssignmentIds,
                    use24Hour = TimeFormatHelper.resolveUse24Hour(getApplication(), state.timeDisplayFormat)
                )
            }
            .distinctUntilChanged()

        viewModelScope.launch(Dispatchers.IO) {
            var previouslyAnyEnabled = false
            val composedEventsFlow = combine(
                eventRepository.getAllEvents(),
                timetableChangeRepository.getAllChanges(),
                _uiState.map { it.selectedBuiltInBatch }.distinctUntilChanged()
            ) { events, changes, batch ->
                CompositeScheduleEngine.compose(events, changes, batch).events
            }
            combine(
                composedEventsFlow,
                assignmentRepository.getAllAssignments(),
                personalReminderRepository.getAllReminders(),
                prefsFlow
            ) { events, assignments, personalReminders, notifPrefs ->
                NotificationSchedulingInputs(events, assignments, personalReminders, notifPrefs)
            }
                .debounce(300)
                .collectLatest { (events, assignments, personalReminders, notifPrefs) ->
                    if (notifPrefs.anyEnabled || previouslyAnyEnabled) {
                        ReminderScheduler.rescheduleFromData(
                            context = getApplication(),
                            events = events,
                            assignments = assignments,
                            prefs = notifPrefs,
                            personalReminders = personalReminders
                        )
                    }
                    previouslyAnyEnabled = notifPrefs.anyEnabled
                }
        }
    }

    private fun resolveInitialOnboardingState() {
        if (_uiState.value.isOnboardingResolved) return
        viewModelScope.launch {
            val hasBuiltin = withContext(Dispatchers.IO) {
                eventRepository.getEventsByOriginSource(FeedMergeEngine.ORIGIN_LEGACY_BUILTIN).isNotEmpty()
            }
            val showOnboarding = OnboardingPolicy.shouldShowOnboarding(
                hasOnboardingDonePref = prefs.contains(KEY_ONBOARDING_DONE),
                onboardingDonePrefValue = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
                hasBatchPref = prefs.contains(KEY_BATCH),
                hasSampleSeededPref = prefs.getBoolean(KEY_SAMPLE_SEEDED, false),
                hasBuiltinEventsInDb = hasBuiltin
            )
            if (!showOnboarding) {
                prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
            }
            _uiState.update {
                it.copy(
                    isOnboardingResolved = true,
                    isOnboardingDone = !showOnboarding
                )
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            pendingUndoSnapshot = null
            withContext(Dispatchers.IO) {
                eventRepository.deleteAllEvents()
                holidayRepository.deleteAllHolidays()
                personalReminderRepository.deleteAllReminders()
            }
            prefs.edit().putBoolean(KEY_SAMPLE_SEEDED, true).apply()
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("All events, reminders, and holidays cleared.")
        }
    }

    fun onRollNumberChanged(rawInput: String) {
        val clean = rawInput.filter { it.isDigit() }.take(3)
        val program = TimetableRegistry.findProgram(_uiState.value.selectedProgramId, _uiState.value.availablePrograms)
        val parsed = clean.toIntOrNull()
        val matched = parsed?.let { program.resolveBatchForRoll(it) }
        if (matched != null) {
            prefs.edit()
                .putString(KEY_ROLL_NUMBER, clean)
                .putString(KEY_BATCH, matched.code)
                .apply()
            _uiState.update {
                it.copy(
                    rollNumberInput = clean,
                    selectedBuiltInBatch = matched.code
                )
            }
        } else {
            if (clean.isEmpty()) {
                prefs.edit().remove(KEY_ROLL_NUMBER).apply()
            }
            _uiState.update { it.copy(rollNumberInput = clean) }
        }
    }

    fun setSelectedBuiltInBatch(batch: String) {
        val catalog = _uiState.value.availablePrograms
        val program = TimetableRegistry.findProgram(_uiState.value.selectedProgramId, catalog)
        val normalized = normalizeBatch(batch, program)
        val currentRoll = _uiState.value.rollNumberInput.toIntOrNull()
        val rollStillMatches = currentRoll != null && program.resolveBatchForRoll(currentRoll)?.code == normalized

        val editor = prefs.edit().putString(KEY_BATCH, normalized)
        if (!rollStillMatches) {
            editor.remove(KEY_ROLL_NUMBER)
        }
        editor.apply()

        _uiState.update {
            it.copy(
                selectedBuiltInBatch = normalized,
                rollNumberInput = if (rollStillMatches) it.rollNumberInput else ""
            )
        }
        viewModelScope.launch {
            refreshCachedFeedUiState(_uiState.value.selectedProgramId, normalized)
        }
    }

    fun selectProgramId(programId: String) {
        val program = TimetableRegistry.findProgram(programId, _uiState.value.availablePrograms)
        val nextBatch = normalizeBatch(_uiState.value.selectedBuiltInBatch, program)
        prefs.edit()
            .putString(KEY_PROGRAM_ID, program.id)
            .putString(KEY_BATCH, nextBatch)
            .apply()
        _uiState.update {
            it.copy(
                selectedProgramId = program.id,
                selectedBuiltInBatch = nextBatch
            )
        }
        viewModelScope.launch {
            refreshCachedFeedUiState(program.id, nextBatch)
        }
    }

    fun openYearBatchPicker() {
        _uiState.update { it.copy(isYearBatchPickerOpen = true) }
    }

    fun closeYearBatchPicker() {
        _uiState.update { it.copy(isYearBatchPickerOpen = false) }
    }

    private val isInFirstSetupFlow: Boolean
        get() = !_uiState.value.isOnboardingDone || _uiState.value.isReopeningOnboarding

    private fun updateFirstSetupProgress(event: FirstSetupProgressEvent) {
        _uiState.update { state ->
            state.copy(
                firstSetupState = state.firstSetupState.copy(
                    isVisible = true,
                    currentStep = event.step,
                    downloadedCount = event.completedFeeds,
                    totalFeedsCount = event.totalFeeds,
                    currentFeedName = event.currentFeedName
                )
            )
        }
    }

    fun cancelFirstSetup() {
        firstSetupJob?.cancel()
        firstSetupJob = null
        _uiState.update {
            it.copy(
                isCheckingOnboardingManifest = false,
                isImportProcessing = false,
                firstSetupState = FirstSetupUiState()
            )
        }
    }

    fun retryFirstSetup() {
        when (_uiState.value.firstSetupState.retrySource) {
            FirstSetupRetrySource.MANIFEST_VERIFY -> {
                verifyOnboardingManifestUrl(
                    rawUrl = lastVerifyRawUrl,
                    onAdvanceToPrograms = lastVerifyOnPrograms ?: {},
                    onAdvanceToBatch = lastVerifyOnBatch ?: {}
                )
            }
            FirstSetupRetrySource.PROGRAM_LOAD -> {
                loadProgramTimetable(
                    batch = lastLoadBatch,
                    programId = lastLoadProgramId
                )
            }
            FirstSetupRetrySource.OFFLINE_CSV_BUNDLE -> {
                _uiState.update { it.copy(isImportProcessing = false) }
                confirmOfflineCsvBundleImport()
            }
            null -> cancelFirstSetup()
        }
    }

    fun loadProgramTimetable(
        batch: String = _uiState.value.selectedBuiltInBatch,
        programId: String = _uiState.value.selectedProgramId
    ) {
        val showProgress = isInFirstSetupFlow
        lastLoadBatch = batch
        lastLoadProgramId = programId
        if (showProgress) {
            firstSetupJob?.cancel()
            firstSetupJob = viewModelScope.launch {
                try {
                    runLoadTimetableInternal(
                        batch = batch,
                        programId = programId,
                        showFirstSetupProgress = true
                    )
                } catch (_: CancellationException) {
                    _uiState.update {
                        it.copy(
                            isCheckingOnboardingManifest = false,
                            firstSetupState = FirstSetupUiState()
                        )
                    }
                }
            }
        } else {
            viewModelScope.launch {
                runLoadTimetableInternal(
                    batch = batch,
                    programId = programId,
                    showFirstSetupProgress = false
                )
            }
        }
    }

    private suspend fun runLoadTimetableInternal(
        batch: String,
        programId: String,
        showFirstSetupProgress: Boolean
    ) {
        pendingUndoSnapshot = null
        val catalog = _uiState.value.availablePrograms
        val program = TimetableRegistry.findProgram(programId, catalog)
        val normalized = normalizeBatch(batch, program)
        val previousProgramId = _uiState.value.selectedProgramId

        if (showFirstSetupProgress) {
            _uiState.update {
                it.copy(
                    firstSetupState = it.firstSetupState.copy(
                        isVisible = true,
                        currentStep = FirstSetupStep.DOWNLOADING_FEEDS,
                        downloadedCount = 0,
                        totalFeedsCount = 0,
                        currentFeedName = "",
                        errorMessage = null,
                        errorReport = null,
                        retrySource = FirstSetupRetrySource.PROGRAM_LOAD,
                        isOfflineImportMode = false
                    )
                )
            }
        }

        val feedOutcome = feedOrchestrator.loadProgramFromFeedIfAvailable(
            programId = program.id,
            batchCode = normalized,
            isProgramSwitch = true,
            onProgress = { ev ->
                if (showFirstSetupProgress) {
                    updateFirstSetupProgress(ev)
                }
            }
        )

        val insertedCount: Int
        val keptCount: Int
        if (feedOutcome.usedFeed) {
            insertedCount = feedOutcome.insertedCount
            keptCount = feedOutcome.keptEditedCount
        } else if (feedOutcome.errorMessage != null) {
            if (showFirstSetupProgress) {
                _uiState.update {
                    it.copy(
                        firstSetupState = it.firstSetupState.copy(
                            isVisible = true,
                            currentStep = FirstSetupStep.FAILED,
                            errorMessage = feedOutcome.errorMessage,
                            errorReport = feedOutcome.diagnosticReport ?: feedPrefs.getLastCheckReport()?.toShareableText(),
                            retrySource = FirstSetupRetrySource.PROGRAM_LOAD,
                            isOfflineImportMode = false
                        )
                    )
                }
            } else {
                showNotice(feedOutcome.errorMessage)
            }
            return
        } else {
            insertedCount = 0
            keptCount = 0
        }

        if (previousProgramId != program.id && !feedOutcome.usedFeed) {
            feedPrefs.setInstalledVersion(FeedKind.TIMETABLE, 0)
        }

        val wasFirstInstall = !prefs.getBoolean(KEY_ONBOARDING_DONE, false) &&
            !prefs.getBoolean(KEY_ALERTS_ONBOARDING_SHOWN, false)
        val currentRoll = _uiState.value.rollNumberInput.toIntOrNull()
        val rollMatchesBatch = currentRoll != null && program.resolveBatchForRoll(currentRoll)?.code == normalized
        val editor = prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putString(KEY_PROGRAM_ID, program.id)
            .putString(KEY_BATCH, normalized)
        if (wasFirstInstall) {
            editor.putBoolean(KEY_ALERTS_ONBOARDING_SHOWN, true)
        }
        if (rollMatchesBatch) {
            editor.putString(KEY_ROLL_NUMBER, _uiState.value.rollNumberInput)
        } else {
            editor.remove(KEY_ROLL_NUMBER)
        }
        editor.apply()
        if (wasFirstInstall) {
            _uiState.update { it.copy(showFriendlyAlertsOnboarding = true) }
        }

        val noticeBatch = if (program.hasBatches) normalized else program.title
        val loadedNotice = if (insertedCount == 0 && keptCount == 0 && feedOutcome.programs.isNotEmpty()) {
            "Schedule loaded for $noticeBatch"
        } else {
            "Loaded $insertedCount classes for $noticeBatch ($keptCount edited kept)"
        }

        if (showFirstSetupProgress) {
            _uiState.update {
                it.copy(
                    firstSetupState = it.firstSetupState.copy(
                        isVisible = true,
                        currentStep = FirstSetupStep.DONE
                    )
                )
            }
            delay(350)
        }

        _uiState.update {
            it.copy(
                selectedProgramId = program.id,
                selectedBuiltInBatch = normalized,
                rollNumberInput = if (rollMatchesBatch) it.rollNumberInput else "",
                availablePrograms = feedOutcome.programs,
                installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS),
                lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                lastCheckReport = feedPrefs.getLastCheckReport(),
                feedCheckHistory = feedPrefs.getCheckHistory(),
                isOnboardingResolved = true,
                isOnboardingDone = true,
                isReopeningOnboarding = false,
                isYearBatchPickerOpen = false,
                isSettingsOpen = false,
                firstSetupState = FirstSetupUiState(),
                viewMode = CalendarViewMode.DAY,
                userNotice = loadedNotice,
                userNoticeId = System.nanoTime(),
                userNoticeHasUndo = false
            )
        }
        refreshCachedFeedUiState(program.id, normalized)
        WidgetScheduler.triggerRefreshAsync(getApplication())
    }

    fun skipOnboarding() {
        prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putString(KEY_PROGRAM_ID, _uiState.value.selectedProgramId)
            .apply()
        _uiState.update {
            it.copy(
                isOnboardingResolved = true,
                isOnboardingDone = true,
                isReopeningOnboarding = false
            )
        }
    }

    private fun readSavedBatch(
        programId: String = "",
        catalog: List<TimetableProgram> = emptyList()
    ): String {
        val program = TimetableRegistry.findProgram(programId, catalog)
        val saved = prefs.getString(KEY_BATCH, program.defaultBatchCode)
        return normalizeBatch(saved ?: program.defaultBatchCode, program)
    }

    private fun normalizeBatch(
        raw: String,
        program: TimetableProgram = TimetableRegistry.findProgram("", emptyList())
    ): String {
        val trimmed = raw.trim().uppercase()
        if (!program.hasBatches) return ""
        val matchingBatch = program.batches.firstOrNull { it.code.equals(trimmed, ignoreCase = true) }
        if (matchingBatch != null) return matchingBatch.code
        return if (program.batches.isNotEmpty()) {
            program.defaultBatchCode.ifBlank { program.batches.first().code }
        } else {
            ""
        }
    }

    fun setDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
    }

    fun goToToday() {
        _uiState.update { it.copy(selectedDate = LocalDate.now()) }
    }

    fun changeDay(offsetDays: Long) {
        _uiState.update { it.copy(selectedDate = it.selectedDate.plusDays(offsetDays)) }
    }

    fun changeWeek(offsetWeeks: Long) {
        _uiState.update { it.copy(selectedDate = it.selectedDate.plusWeeks(offsetWeeks)) }
    }

    fun changeMonth(offsetMonths: Long) {
        _uiState.update { it.copy(selectedDate = it.selectedDate.plusMonths(offsetMonths)) }
    }

    fun setViewMode(mode: CalendarViewMode) {
        _uiState.update { it.copy(viewMode = mode) }
    }

    fun setWeekLayoutMode(mode: WeekLayoutMode) {
        prefs.edit().putString(KEY_WEEK_LAYOUT, mode.name).apply()
        _uiState.update { it.copy(weekLayoutMode = mode) }
    }

    private fun readSavedWeekLayout(): WeekLayoutMode {
        val raw = prefs.getString(KEY_WEEK_LAYOUT, WeekLayoutMode.GRID.name)
        return if (raw == WeekLayoutMode.LIST.name) WeekLayoutMode.LIST else WeekLayoutMode.GRID
    }

    fun toggleShowCancelled() {
        _uiState.update { it.copy(showCancelledEvents = !it.showCancelledEvents) }
    }

    fun toggleShowScheduledOnNoClassDays() {
        _uiState.update { it.copy(showScheduledOnNoClassDays = !it.showScheduledOnNoClassDays) }
    }

    fun setEventTypeFilter(type: EventType?) {
        _uiState.update { it.copy(selectedEventTypeFilter = type) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openAddEvent(date: LocalDate? = null, startTime: String? = null, eventType: EventType = EventType.LECTURE) {
        val targetDate = date ?: _uiState.value.selectedDate
        _uiState.update {
            it.copy(
                selectedDate = targetDate,
                editingEvent = null,
                initialEventTypeForAdd = eventType,
                initialStartTimeForAdd = startTime,
                isClassDetailSheetOpen = false,
                selectedClassIdForDetail = null,
                returnToDetailAfterEdit = false,
                isAddEditSheetOpen = true
            )
        }
    }

    fun setPlannerTabMode(mode: PlannerTabMode) {
        _uiState.update { it.copy(plannerTabMode = mode) }
    }

    fun openAddPersonalEvent(date: LocalDate? = null) {
        openAddPersonalReminder(date = date)
    }

    fun openAddPersonalReminder(date: LocalDate? = null) {
        val targetDate = date ?: _uiState.value.selectedDate
        _uiState.update {
            it.copy(
                selectedDate = targetDate,
                editingPersonalReminder = null,
                isPersonalReminderSheetOpen = true
            )
        }
    }

    fun openEditPersonalReminder(reminder: PersonalReminder) {
        _uiState.update {
            it.copy(
                editingPersonalReminder = reminder,
                isPersonalReminderSheetOpen = true
            )
        }
    }

    fun closePersonalReminderSheet() {
        _uiState.update {
            it.copy(
                isPersonalReminderSheetOpen = false,
                editingPersonalReminder = null
            )
        }
    }

    fun savePersonalReminder(reminder: PersonalReminder) {
        viewModelScope.launch(Dispatchers.IO) {
            val clean = reminder.copy(
                title = reminder.title.trim(),
                notes = reminder.notes?.trim()?.takeIf { it.isNotEmpty() },
                updatedAt = System.currentTimeMillis()
            )
            if (clean.title.isBlank()) return@launch
            personalReminderRepository.insertReminder(clean)
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isPersonalReminderSheetOpen = false,
                        editingPersonalReminder = null
                    )
                }
                showNotice("Reminder saved")
            }
        }
    }

    fun togglePersonalReminderDone(reminder: PersonalReminder) {
        viewModelScope.launch(Dispatchers.IO) {
            personalReminderRepository.insertReminder(
                reminder.copy(
                    isDone = !reminder.isDone,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deletePersonalReminder(reminder: PersonalReminder) {
        viewModelScope.launch(Dispatchers.IO) {
            personalReminderRepository.deleteReminder(reminder)
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isPersonalReminderSheetOpen = false,
                        editingPersonalReminder = null
                    )
                }
                showNotice("Reminder deleted")
            }
        }
    }

    fun openAddAssessmentEvent(date: LocalDate? = null) {
        openAddEvent(date = date, eventType = EventType.EXAM)
    }

    fun openSyllabusDialog(event: TimetableEvent) {
        _uiState.update {
            it.copy(syllabusDialogEvent = event)
        }
    }

    fun closeSyllabusDialog() {
        _uiState.update {
            it.copy(syllabusDialogEvent = null)
        }
    }

    fun openClassDetail(event: TimetableEvent) {
        _uiState.update {
            it.copy(
                selectedClassIdForDetail = event.id,
                isClassDetailSheetOpen = true,
                returnToDetailAfterEdit = false
            )
        }
    }

    fun closeClassDetail() {
        _uiState.update {
            it.copy(
                isClassDetailSheetOpen = false,
                selectedClassIdForDetail = null,
                returnToDetailAfterEdit = false
            )
        }
    }

    fun openPinnedAnnouncements() {
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.EVENTS,
                plannerTabMode = PlannerTabMode.ANNOUNCEMENTS
            )
        }
    }

    fun openDueTodayAssignments() {
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.ASSIGNMENTS,
                selectedAssignmentSubjectKey = null,
                selectedAssignmentSubjectName = null,
                assignmentFilter = AssignmentFilter.PENDING
            )
        }
    }

    fun openEditFromClassDetail(event: TimetableEvent) {
        if (CompositeScheduleEngine.isOverlayEvent(event)) {
            showNotice("Managed by schedule changes feed")
            return
        }
        val liveEvent = allEvents.value.find { it.id == event.id } ?: event
        _uiState.update {
            it.copy(
                isClassDetailSheetOpen = false,
                selectedClassIdForDetail = liveEvent.id,
                editingEvent = liveEvent,
                initialStartTimeForAdd = null,
                returnToDetailAfterEdit = true,
                isAddEditSheetOpen = true
            )
        }
    }

    fun openEditEvent(event: TimetableEvent) {
        if (CompositeScheduleEngine.isOverlayEvent(event)) {
            showNotice("Managed by schedule changes feed")
            return
        }
        val liveEvent = allEvents.value.find { it.id == event.id } ?: event
        _uiState.update {
            it.copy(
                editingEvent = liveEvent,
                initialStartTimeForAdd = null,
                returnToDetailAfterEdit = false,
                isAddEditSheetOpen = true
            )
        }
    }

    fun closeAddEditSheet() {
        _uiState.update { state ->
            if (!state.isAddEditSheetOpen) return@update state
            val reopenDetail = state.returnToDetailAfterEdit && state.selectedClassIdForDetail != null
            state.copy(
                isAddEditSheetOpen = false,
                editingEvent = null,
                initialStartTimeForAdd = null,
                isClassDetailSheetOpen = reopenDetail,
                returnToDetailAfterEdit = false,
                pendingScopeRequest = null,
                pendingScopedDelete = null
            )
        }
    }

    fun addAssignment(
        subject: String,
        date: String,
        text: String,
        teacher: String? = null,
        deadline: String? = null,
        remindEveningBefore: Boolean = true
    ) {
        val trimmedText = text.trim()
        val trimmedSubject = subject.trim()
        if (trimmedText.isEmpty() || trimmedSubject.isEmpty()) return

        val cleanTeacher = teacher?.trim()?.ifEmpty { null }
        val cleanDeadline = deadline?.trim()?.ifEmpty { null }

        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val item = AssignmentItem(
                subjectKey = AssignmentItem.normalizeSubjectKey(trimmedSubject),
                subject = trimmedSubject,
                date = date,
                text = trimmedText,
                teacher = cleanTeacher,
                deadline = cleanDeadline,
                createdAt = now,
                updatedAt = now
            )
            assignmentRepository.insertAssignment(item)
            if (cleanDeadline != null) {
                val updatedMuted = ReminderScheduler.setAssignmentReminderEnabled(
                    context = getApplication(),
                    assignmentId = item.id,
                    enabled = remindEveningBefore
                )
                _uiState.update { it.copy(mutedAssignmentIds = updatedMuted) }
            }
            if (cleanDeadline != null && remindEveningBefore && _uiState.value.notifyDeadlines) {
                ReminderScheduler.rescheduleFromStorage(getApplication())
            }
        }
    }

    fun toggleAssignmentDone(item: AssignmentItem) {
        setAssignmentDone(item, !item.isDone)
    }

    fun setAssignmentDone(item: AssignmentItem, isDone: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            assignmentRepository.updateAssignment(
                item.copy(
                    isDone = isDone,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateAssignmentText(item: AssignmentItem, newText: String) {
        if (AssignmentFeedParser.isFeedAssignment(item)) return
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            assignmentRepository.updateAssignment(
                item.copy(
                    text = trimmed,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateAssignmentTeacher(item: AssignmentItem, newTeacher: String?) {
        if (AssignmentFeedParser.isFeedAssignment(item)) return
        val cleanTeacher = newTeacher?.trim()?.ifEmpty { null }
        viewModelScope.launch(Dispatchers.IO) {
            assignmentRepository.updateAssignment(
                item.copy(
                    teacher = cleanTeacher,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateAssignmentDeadline(item: AssignmentItem, newDeadline: String?) {
        if (AssignmentFeedParser.isFeedAssignment(item)) return
        val cleanDeadline = newDeadline?.trim()?.ifEmpty { null }
        viewModelScope.launch(Dispatchers.IO) {
            assignmentRepository.updateAssignment(
                item.copy(
                    deadline = cleanDeadline,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateAssignmentDetails(
        item: AssignmentItem,
        text: String,
        teacher: String?,
        deadline: String?,
        isDone: Boolean,
        attachments: String = item.attachments
    ) {
        if (AssignmentFeedParser.isFeedAssignment(item)) {
            setAssignmentDone(item, isDone)
            return
        }
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return
        val cleanTeacher = teacher?.trim()?.ifEmpty { null }
        val cleanDeadline = deadline?.trim()?.ifEmpty { null }
        val oldUris = AssignmentAttachmentHelper.decode(item.attachments).map { it.uri }.toSet()
        val newAttachments = AssignmentAttachmentHelper.decode(attachments)
        val newUris = newAttachments.map { it.uri }.toSet()
        val removedUris = oldUris - newUris
        val encodedAttachments = AssignmentAttachmentHelper.encode(newAttachments)
        viewModelScope.launch(Dispatchers.IO) {
            releaseAttachmentPermissions(removedUris)
            assignmentRepository.updateAssignment(
                item.copy(
                    text = trimmedText,
                    teacher = cleanTeacher,
                    deadline = cleanDeadline,
                    isDone = isDone,
                    attachments = encodedAttachments,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteAssignment(item: AssignmentItem) {
        if (AssignmentFeedParser.isFeedAssignment(item)) return
        val urisToRelease = AssignmentAttachmentHelper.decode(item.attachments).map { it.uri }
        viewModelScope.launch(Dispatchers.IO) {
            releaseAttachmentPermissions(urisToRelease)
            assignmentRepository.deleteAssignment(item)
            _uiState.update { state ->
                if (state.selectedAssignmentIdForDetail == item.id) {
                    state.copy(selectedAssignmentIdForDetail = null)
                } else {
                    state
                }
            }
        }
    }

    fun clearDoneAssignmentsForSubject(subjectKey: String) {
        viewModelScope.launch {
            val doneItems = withContext(Dispatchers.IO) {
                assignmentRepository.getAllAssignments().first()
                    .filter {
                        it.subjectKey == subjectKey &&
                            it.isDone &&
                            !AssignmentFeedParser.isFeedAssignment(it)
                    }
            }
            if (doneItems.isEmpty()) return@launch
            val urisToRelease = doneItems.flatMap { item ->
                AssignmentAttachmentHelper.decode(item.attachments).map { it.uri }
            }
            val deletedIds = doneItems.mapTo(mutableSetOf()) { it.id }
            withContext(Dispatchers.IO) {
                releaseAttachmentPermissions(urisToRelease)
                assignmentRepository.deleteAssignments(doneItems)
            }
            _uiState.update { state ->
                if (state.selectedAssignmentIdForDetail in deletedIds) {
                    state.copy(selectedAssignmentIdForDetail = null)
                } else {
                    state
                }
            }
            val count = doneItems.size
            val unit = if (count == 1) "assignment" else "assignments"
            showNotice("Cleared $count completed $unit")
        }
    }

    private fun releaseAttachmentPermissions(uris: Collection<String>) {
        if (uris.isEmpty()) return
        val resolver = getApplication<Application>().contentResolver
        for (rawUri in uris) {
            try {
                resolver.releasePersistableUriPermission(
                    Uri.parse(rawUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            } catch (_: Exception) {
            }
        }
    }

    fun openAssignmentSubject(subjectKey: String, displayName: String) {
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.ASSIGNMENTS,
                selectedAssignmentSubjectKey = subjectKey,
                selectedAssignmentSubjectName = displayName
            )
        }
    }

    fun closeAssignmentSubject() {
        _uiState.update {
            it.copy(
                selectedAssignmentSubjectKey = null,
                selectedAssignmentSubjectName = null,
                isAddSubjectAssignmentOpen = false,
                selectedAssignmentIdForDetail = null
            )
        }
    }

    fun setAssignmentFilter(filter: AssignmentFilter) {
        _uiState.update { it.copy(assignmentFilter = filter) }
    }

    fun openAssignmentDetail(item: AssignmentItem) {
        _uiState.update { it.copy(selectedAssignmentIdForDetail = item.id) }
    }

    fun closeAssignmentDetail() {
        _uiState.update { it.copy(selectedAssignmentIdForDetail = null) }
    }

    fun openAddSubjectAssignment(lockedSubject: String? = null) {
        val currentState = _uiState.value
        val subjectFromScreen = lockedSubject?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (currentState.viewMode == CalendarViewMode.ASSIGNMENTS) {
                currentState.selectedAssignmentSubjectName?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        _uiState.update {
            it.copy(
                isAddSubjectAssignmentOpen = true,
                addAssignmentInitialSubject = subjectFromScreen,
                isAddAssignmentSubjectLocked = subjectFromScreen != null
            )
        }
    }

    fun closeAddSubjectAssignment() {
        _uiState.update {
            it.copy(
                isAddSubjectAssignmentOpen = false,
                addAssignmentInitialSubject = null,
                isAddAssignmentSubjectLocked = false
            )
        }
    }

    fun goToClassDay(dateIso: String) {
        val parsed = try {
            LocalDate.parse(dateIso.trim())
        } catch (_: Exception) {
            _uiState.value.selectedDate
        }
        _uiState.update {
            it.copy(
                selectedAssignmentIdForDetail = null,
                selectedDate = parsed,
                viewMode = CalendarViewMode.DAY
            )
        }
    }

    fun openDateFromNotification(dateIso: String) {
        val parsed = try {
            LocalDate.parse(dateIso.trim())
        } catch (_: Exception) {
            _uiState.value.selectedDate
        }
        _uiState.update {
            it.copy(
                selectedDate = parsed,
                viewMode = CalendarViewMode.DAY,
                isSettingsOpen = false,
                isThemesScreenOpen = false,
                isYearBatchPickerOpen = false,
                selectedAssignmentIdForDetail = null,
                isClassDetailSheetOpen = false
            )
        }
    }

    fun openPlannerAnnouncementsFromNotification(announcementId: String? = null) {
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.EVENTS,
                plannerTabMode = PlannerTabMode.ANNOUNCEMENTS,
                pendingAnnouncementIdToOpen = announcementId?.trim()?.takeIf { id -> id.isNotEmpty() },
                isSettingsOpen = false,
                isThemesScreenOpen = false,
                isYearBatchPickerOpen = false,
                selectedAssignmentIdForDetail = null,
                isClassDetailSheetOpen = false
            )
        }
        viewModelScope.launch {
            refreshCachedFeedUiState()
        }
    }

    fun clearPendingAnnouncementIdToOpen() {
        _uiState.update { it.copy(pendingAnnouncementIdToOpen = null) }
    }

    fun openPlannerAssessmentsFromWidget(eventId: String? = null) {
        val cleanEventId = eventId?.trim()?.takeIf { it.isNotEmpty() }
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.EVENTS,
                plannerTabMode = PlannerTabMode.ASSESSMENTS,
                isSettingsOpen = false,
                isThemesScreenOpen = false,
                isYearBatchPickerOpen = false,
                selectedAssignmentIdForDetail = null,
                selectedClassIdForDetail = cleanEventId,
                isClassDetailSheetOpen = cleanEventId != null
            )
        }
    }

    fun openAssignmentsFromWidget(assignmentId: String? = null) {
        _uiState.update {
            it.copy(
                viewMode = CalendarViewMode.ASSIGNMENTS,
                selectedAssignmentSubjectKey = null,
                selectedAssignmentSubjectName = null,
                isSettingsOpen = false,
                isThemesScreenOpen = false,
                isYearBatchPickerOpen = false,
                selectedAssignmentIdForDetail = assignmentId?.trim()?.takeIf { id -> id.isNotEmpty() },
                isClassDetailSheetOpen = false
            )
        }
    }

    fun markAnnouncementRead(announcementId: String) {
        markAnnouncementsRead(listOf(announcementId))
    }

    fun markAnnouncementsRead(announcementIds: Collection<String>) {
        if (announcementIds.isEmpty()) return
        val updatedReadIds = feedPrefs.markAnnouncementsRead(announcementIds)
        _uiState.update { state ->
            state.copy(
                readAnnouncementIds = updatedReadIds,
                unreadAnnouncementCount = AnnouncementFeedParser.unreadCount(state.announcements, updatedReadIds)
            )
        }
    }

    private suspend fun refreshCachedFeedUiState(
        programId: String = _uiState.value.selectedProgramId,
        batchCode: String = _uiState.value.selectedBuiltInBatch
    ) {
        val (announcements, readIds, postedByMap) = withContext(Dispatchers.IO) {
            Triple(
                feedOrchestrator.loadActiveCachedAnnouncements(programId, batchCode),
                feedPrefs.getReadAnnouncementIds(),
                feedOrchestrator.loadCachedAssignmentPostedByMap(programId)
            )
        }
        _uiState.update { state ->
            state.copy(
                announcements = announcements,
                readAnnouncementIds = readIds,
                unreadAnnouncementCount = AnnouncementFeedParser.unreadCount(announcements, readIds),
                assignmentPostedByMap = postedByMap
            )
        }
    }

    fun saveEvent(event: TimetableEvent, forceSave: Boolean = false, onConflictWarn: ((List<ConflictDetector.Conflict>) -> Unit)? = null) {
        viewModelScope.launch {
            val editing = _uiState.value.editingEvent
            if (editing == null) {
                if (!forceSave) {
                    val conflicts = conflictDetector.checkSingleEvent(event, excludeEventId = event.id)
                    if (conflicts.isNotEmpty()) {
                        onConflictWarn?.invoke(conflicts)
                        return@launch
                    }
                }
                pendingUndoSnapshot = null
                val now = System.currentTimeMillis()
                val toPersist = event.copy(updatedAt = now, isEdited = false)
                withContext(Dispatchers.IO) {
                    eventRepository.insertEvent(toPersist)
                }
                withTimeoutOrNull(1000) {
                    allEvents.first { list ->
                        list.any { it.id == toPersist.id && it.updatedAt >= now }
                    }
                }
                showNotice("Event '${toPersist.subject}' scheduled")
                closeAddEditSheet()
                WidgetScheduler.triggerRefreshAsync(getApplication())
                return@launch
            }

            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            val original = snapshotEvents.find { it.id == event.id } ?: editing
            if (!ScopedEventEditor.hasEditableChanges(original, event)) {
                closeAddEditSheet()
                return@launch
            }

            if (original.seriesId.isNullOrBlank()) {
                performScopedEdit(snapshotEvents, original, event, EditScope.ONLY_THIS)
            } else {
                openScopePicker(
                    actionType = ScopedActionType.EDIT,
                    snapshotEvents = snapshotEvents,
                    original = original,
                    draft = event,
                    dateChanged = event.date != original.date
                )
            }
        }
    }

    fun toggleSoftCancelEvent(event: TimetableEvent) {
        if (CompositeScheduleEngine.isOverlayEvent(event)) {
            showNotice("Managed by schedule changes feed")
            return
        }
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            val live = snapshotEvents.find { it.id == event.id } ?: event
            val cancelTarget = !live.isCancelled
            if (live.seriesId.isNullOrBlank()) {
                performScopedCancelToggle(snapshotEvents, live, cancelTarget, EditScope.ONLY_THIS)
            } else {
                openScopePicker(
                    actionType = if (cancelTarget) ScopedActionType.CANCEL else ScopedActionType.RESTORE,
                    snapshotEvents = snapshotEvents,
                    original = live
                )
            }
        }
    }

    fun deleteEvent(event: TimetableEvent) {
        if (CompositeScheduleEngine.isOverlayEvent(event)) {
            showNotice("Managed by schedule changes feed")
            return
        }
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            val live = snapshotEvents.find { it.id == event.id } ?: event
            if (live.seriesId.isNullOrBlank()) {
                performScopedDelete(listOf(live))
            } else {
                openScopePicker(
                    actionType = ScopedActionType.DELETE,
                    snapshotEvents = snapshotEvents,
                    original = live
                )
            }
        }
    }

    private fun openScopePicker(
        actionType: ScopedActionType,
        snapshotEvents: List<TimetableEvent>,
        original: TimetableEvent,
        draft: TimetableEvent? = null,
        dateChanged: Boolean = false
    ) {
        val followingCount = ScopedEventEditor.targetsForScope(snapshotEvents, original, EditScope.THIS_AND_FOLLOWING).size
        val allCount = ScopedEventEditor.targetsForScope(snapshotEvents, original, EditScope.ALL_IN_SERIES).size
        _uiState.update {
            it.copy(
                pendingScopeRequest = PendingScopeRequest(
                    actionType = actionType,
                    originalEvent = original,
                    draftEvent = draft,
                    onlyThisCount = 1,
                    thisAndFollowingCount = followingCount,
                    allInSeriesCount = allCount,
                    dateChanged = dateChanged
                )
            )
        }
    }

    fun dismissScopePicker() {
        _uiState.update { it.copy(pendingScopeRequest = null) }
    }

    fun selectScope(scope: EditScope) {
        val request = _uiState.value.pendingScopeRequest ?: return
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            _uiState.update { it.copy(pendingScopeRequest = null) }
            when (request.actionType) {
                ScopedActionType.EDIT -> {
                    val draft = request.draftEvent ?: return@launch
                    performScopedEdit(snapshotEvents, request.originalEvent, draft, scope)
                }
                ScopedActionType.CANCEL -> {
                    performScopedCancelToggle(snapshotEvents, request.originalEvent, true, scope)
                }
                ScopedActionType.RESTORE -> {
                    performScopedCancelToggle(snapshotEvents, request.originalEvent, false, scope)
                }
                ScopedActionType.DELETE -> {
                    val targets = ScopedEventEditor.targetsForScope(snapshotEvents, request.originalEvent, scope)
                    _uiState.update {
                        it.copy(pendingScopedDelete = PendingScopedDelete(eventsToDelete = targets, scope = scope))
                    }
                }
            }
        }
    }

    fun dismissScopedDelete() {
        _uiState.update { it.copy(pendingScopedDelete = null) }
    }

    fun confirmScopedDelete() {
        val pending = _uiState.value.pendingScopedDelete ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(pendingScopedDelete = null) }
            performScopedDelete(pending.eventsToDelete)
        }
    }

    fun applyScopedEdit(original: TimetableEvent, draft: TimetableEvent, scope: EditScope) {
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            performScopedEdit(snapshotEvents, original, draft, scope)
        }
    }

    fun applyScopedCancelToggle(original: TimetableEvent, cancel: Boolean, scope: EditScope) {
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            performScopedCancelToggle(snapshotEvents, original, cancel, scope)
        }
    }

    fun applyScopedDelete(original: TimetableEvent, scope: EditScope) {
        viewModelScope.launch {
            val snapshotEvents = withContext(Dispatchers.IO) {
                eventRepository.getAllEvents().first()
            }
            val targets = ScopedEventEditor.targetsForScope(snapshotEvents, original, scope)
            performScopedDelete(targets)
        }
    }

    private suspend fun performScopedEdit(
        snapshotEvents: List<TimetableEvent>,
        original: TimetableEvent,
        draft: TimetableEvent,
        scope: EditScope
    ) {
        val now = System.currentTimeMillis()
        val outcome = ScopedEventEditor.buildScopedEdit(
            allEvents = snapshotEvents,
            original = original,
            draft = draft,
            scope = scope,
            now = now
        )
        pendingUndoSnapshot = EventUndoSnapshot.Updated(outcome.previousEvents)
        withContext(Dispatchers.IO) {
            eventRepository.updateEvents(outcome.updatedEvents)
        }
        val firstId = outcome.updatedEvents.firstOrNull()?.id
        if (firstId != null) {
            withTimeoutOrNull(1000) {
                allEvents.first { list ->
                    list.any { it.id == firstId && it.updatedAt >= now }
                }
            }
        }
        closeAddEditSheet()
        WidgetScheduler.triggerRefreshAsync(getApplication())
        showNotice(
            formatScopedNotice(
                count = outcome.updatedEvents.size,
                newOverlaps = outcome.newOverlapCount,
                dateIgnored = outcome.dateChangeIgnored
            ),
            withUndo = true
        )
    }

    private suspend fun performScopedCancelToggle(
        snapshotEvents: List<TimetableEvent>,
        original: TimetableEvent,
        cancel: Boolean,
        scope: EditScope
    ) {
        val now = System.currentTimeMillis()
        val outcome = ScopedEventEditor.buildScopedCancelToggle(
            allEvents = snapshotEvents,
            original = original,
            cancel = cancel,
            scope = scope,
            now = now
        )
        pendingUndoSnapshot = EventUndoSnapshot.Updated(outcome.previousEvents)
        withContext(Dispatchers.IO) {
            eventRepository.updateEvents(outcome.updatedEvents)
        }
        val firstId = outcome.updatedEvents.firstOrNull()?.id
        if (firstId != null) {
            withTimeoutOrNull(1000) {
                allEvents.first { list ->
                    list.any { it.id == firstId && it.isCancelled == cancel && it.updatedAt >= now }
                }
            }
        }
        if (_uiState.value.isAddEditSheetOpen && _uiState.value.editingEvent?.id == original.id) {
            closeAddEditSheet()
        }
        WidgetScheduler.triggerRefreshAsync(getApplication())
        showNotice(
            formatScopedNotice(
                count = outcome.updatedEvents.size,
                newOverlaps = outcome.newOverlapCount,
                dateIgnored = false
            ),
            withUndo = true
        )
    }

    private suspend fun performScopedDelete(eventsToDelete: List<TimetableEvent>) {
        if (eventsToDelete.isEmpty()) return
        pendingUndoSnapshot = EventUndoSnapshot.Deleted(eventsToDelete)
        val deletedIds = eventsToDelete.mapTo(mutableSetOf()) { it.id }
        withContext(Dispatchers.IO) {
            eventRepository.deleteEvents(eventsToDelete)
        }
        withTimeoutOrNull(1000) {
            allEvents.first { list -> list.none { it.id in deletedIds } }
        }
        _uiState.update { state ->
            val closeDetail = state.selectedClassIdForDetail in deletedIds
            val closeEdit = state.editingEvent?.id in deletedIds
            state.copy(
                isAddEditSheetOpen = if (closeEdit) false else state.isAddEditSheetOpen,
                editingEvent = if (closeEdit) null else state.editingEvent,
                selectedClassIdForDetail = if (closeDetail) null else state.selectedClassIdForDetail,
                isClassDetailSheetOpen = if (closeDetail) false else state.isClassDetailSheetOpen,
                returnToDetailAfterEdit = if (closeEdit || closeDetail) false else state.returnToDetailAfterEdit
            )
        }
        WidgetScheduler.triggerRefreshAsync(getApplication())
        val n = eventsToDelete.size
        showNotice(
            "Updated $n ${if (n == 1) "class" else "classes"}",
            withUndo = true
        )
    }

    fun undoLastEventChange() {
        val snapshot = pendingUndoSnapshot ?: return
        pendingUndoSnapshot = null
        viewModelScope.launch {
            when (snapshot) {
                is EventUndoSnapshot.Updated -> {
                    withContext(Dispatchers.IO) {
                        eventRepository.updateEvents(snapshot.previousEvents)
                    }
                    WidgetScheduler.triggerRefreshAsync(getApplication())
                    val n = snapshot.previousEvents.size
                    showNotice("Restored previous $n ${if (n == 1) "class" else "classes"}")
                }
                is EventUndoSnapshot.Deleted -> {
                    withContext(Dispatchers.IO) {
                        eventRepository.insertEvents(snapshot.deletedEvents)
                    }
                    WidgetScheduler.triggerRefreshAsync(getApplication())
                    val n = snapshot.deletedEvents.size
                    showNotice("Restored $n deleted ${if (n == 1) "class" else "classes"}")
                }
            }
        }
    }

    private fun formatScopedNotice(
        count: Int,
        newOverlaps: Int,
        dateIgnored: Boolean
    ): String {
        val unit = if (count == 1) "class" else "classes"
        return buildString {
            append("Updated $count $unit")
            if (newOverlaps > 0) {
                append(", $newOverlaps now overlap")
            }
            if (dateIgnored) {
                append(" (date change ignored)")
            }
        }
    }

    fun deletePackage(packageTag: String) {
        viewModelScope.launch {
            pendingUndoSnapshot = null
            val count = eventRepository.countEventsByPackageTag(packageTag)
            eventRepository.deleteEventsByPackageTag(packageTag)
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Removed $count events from batch '$packageTag'")
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(isSettingsOpen = true, isThemesScreenOpen = false) }
    }

    fun openSettingsToSection(sectionKey: String) {
        val updated = _uiState.value.expandedSettingsSections.toMutableSet().apply {
            add(sectionKey)
        }.toSet()
        prefs.edit().putStringSet(KEY_SETTINGS_EXPANDED_SECTIONS, updated).apply()
        _uiState.update {
            it.copy(
                expandedSettingsSections = updated,
                settingsScrollTarget = sectionKey,
                isClassDetailSheetOpen = false,
                selectedClassIdForDetail = null,
                syllabusDialogEvent = null,
                isSettingsOpen = true,
                isThemesScreenOpen = false
            )
        }
    }

    fun clearSettingsScrollTarget() {
        _uiState.update { it.copy(settingsScrollTarget = null) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false, isThemesScreenOpen = false, settingsScrollTarget = null) }
    }

    fun openThemesScreen() {
        _uiState.update { it.copy(isThemesScreenOpen = true) }
    }

    fun closeThemesScreen() {
        _uiState.update { it.copy(isThemesScreenOpen = false) }
    }

    fun setAppearanceMode(mode: AppearanceMode) {
        prefs.edit().putString(KEY_APPEARANCE_MODE, mode.prefValue).apply()
        _uiState.update { it.copy(appearanceMode = mode) }
        WidgetScheduler.triggerRefreshAsync(getApplication())
    }

    fun setLightTheme(themeId: AppThemeId) {
        if (themeId.isDark) return
        prefs.edit().putString(KEY_LIGHT_THEME_ID, themeId.prefValue).apply()
        _uiState.update { it.copy(lightThemeId = themeId) }
        WidgetScheduler.triggerRefreshAsync(getApplication())
    }

    fun setDarkTheme(themeId: AppThemeId) {
        if (!themeId.isDark) return
        prefs.edit().putString(KEY_DARK_THEME_ID, themeId.prefValue).apply()
        _uiState.update { it.copy(darkThemeId = themeId) }
        WidgetScheduler.triggerRefreshAsync(getApplication())
    }

    fun setTimeDisplayFormat(format: TimeDisplayFormat) {
        prefs.edit().putString(TimeFormatHelper.KEY_TIME_DISPLAY_FORMAT, format.prefValue).apply()
        _uiState.update { it.copy(timeDisplayFormat = format) }
        WidgetScheduler.triggerRefreshAsync(getApplication())
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.rescheduleFromStorage(getApplication())
        }
    }

    fun setAgendaStyle(style: AgendaStyle) {
        AgendaStylePreference.write(prefs, style)
        _uiState.update { it.copy(agendaStyle = style) }
    }

    fun setShowSubjectBanners(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_SUBJECT_BANNERS, enabled).apply()
        _uiState.update { it.copy(showSubjectBanners = enabled) }
    }

    fun toggleShowMonthPostings() {
        val next = !_uiState.value.showMonthPostings
        prefs.edit().putBoolean(KEY_SHOW_MONTH_POSTINGS, next).apply()
        _uiState.update { it.copy(showMonthPostings = next) }
    }

    fun setEnableEventEffects(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLE_EVENT_EFFECTS, enabled).apply()
        _uiState.update { it.copy(enableEventEffects = enabled) }
    }

    fun setTellMeAboutNewVersions(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TELL_ME_ABOUT_NEW_VERSIONS, enabled).apply()
        _uiState.update {
            it.copy(
                tellMeAboutNewVersions = enabled,
                appReleaseCheckError = if (!enabled) null else it.appReleaseCheckError
            )
        }
        if (enabled) {
            checkLatestAppRelease(force = false)
        }
    }

    fun dismissUpdateBanner() {
        val version = _uiState.value.latestAvailableVersion ?: return
        prefs.edit().putString(KEY_DISMISSED_UPDATE_VERSION, version).apply()
        _uiState.update { it.copy(dismissedUpdateVersion = version) }
    }

    fun checkLatestAppRelease(force: Boolean = false) {
        val state = _uiState.value
        if (!state.tellMeAboutNewVersions) return
        if (state.isCheckingAppRelease) return
        val now = System.currentTimeMillis()
        if (!force && !GitHubReleaseChecker.shouldCheck(true, state.lastAppReleaseCheckMillis, now)) {
            return
        }
        _uiState.update { it.copy(isCheckingAppRelease = true, appReleaseCheckError = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                GitHubReleaseChecker.checkLatestRelease(
                    currentVersion = io.github.introbird.classtrack.BuildConfig.VERSION_NAME
                )
            }
            val checkedAt = System.currentTimeMillis()
            when (result) {
                is GitHubReleaseResult.UpdateAvailable -> {
                    prefs.edit()
                        .putLong(KEY_LAST_APP_RELEASE_CHECK_MILLIS, checkedAt)
                        .putString(KEY_LATEST_AVAILABLE_VERSION, result.latestVersion)
                        .putString(KEY_LATEST_RELEASE_URL, result.releasePageUrl)
                        .apply()
                    _uiState.update {
                        it.copy(
                            isCheckingAppRelease = false,
                            lastAppReleaseCheckMillis = checkedAt,
                            latestAvailableVersion = result.latestVersion,
                            latestReleaseUrl = result.releasePageUrl,
                            appReleaseCheckError = null
                        )
                    }
                }
                is GitHubReleaseResult.UpToDate -> {
                    prefs.edit()
                        .putLong(KEY_LAST_APP_RELEASE_CHECK_MILLIS, checkedAt)
                        .remove(KEY_LATEST_AVAILABLE_VERSION)
                        .remove(KEY_LATEST_RELEASE_URL)
                        .apply()
                    _uiState.update {
                        it.copy(
                            isCheckingAppRelease = false,
                            lastAppReleaseCheckMillis = checkedAt,
                            latestAvailableVersion = null,
                            latestReleaseUrl = null,
                            appReleaseCheckError = null
                        )
                    }
                    if (force) {
                        showNotice("You have the latest version (${result.currentVersion}).")
                    }
                }
                is GitHubReleaseResult.Failure -> {
                    prefs.edit().putLong(KEY_LAST_APP_RELEASE_CHECK_MILLIS, checkedAt).apply()
                    _uiState.update {
                        it.copy(
                            isCheckingAppRelease = false,
                            lastAppReleaseCheckMillis = checkedAt,
                            appReleaseCheckError = result.reason
                        )
                    }
                    if (force) {
                        showNotice("Could not check for new versions right now.")
                    }
                }
            }
        }
    }

    fun toggleSettingsSection(sectionKey: String) {
        val updated = _uiState.value.expandedSettingsSections.toMutableSet().apply {
            if (!add(sectionKey)) remove(sectionKey)
        }.toSet()
        prefs.edit().putStringSet(KEY_SETTINGS_EXPANDED_SECTIONS, updated).apply()
        _uiState.update { it.copy(expandedSettingsSections = updated) }
    }

    fun setNotifyClasses(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_CLASSES, enabled).apply()
        _uiState.update { it.copy(notifyClasses = enabled) }
    }

    fun setNotifyPersonal(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_PERSONAL, enabled).apply()
        _uiState.update { it.copy(notifyPersonal = enabled) }
    }

    fun setNotifyDeadlines(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_DEADLINES, enabled).apply()
        _uiState.update { it.copy(notifyDeadlines = enabled) }
    }

    fun setNotifyAssessments(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFY_ASSESSMENTS, enabled).apply()
        _uiState.update { it.copy(notifyAssessments = enabled) }
    }

    fun setAssessmentReminderEnabled(eventId: String, enabled: Boolean) {
        val updatedMuted = ReminderScheduler.setAssessmentReminderEnabled(
            context = getApplication(),
            eventId = eventId,
            enabled = enabled
        )
        _uiState.update { it.copy(mutedAssessmentIds = updatedMuted) }
    }

    fun enableAssessmentAlertsFromCard(eventId: String) {
        prefs.edit().putBoolean(KEY_NOTIFY_ASSESSMENTS, true).apply()
        val updatedMuted = ReminderScheduler.setAssessmentReminderEnabled(
            context = getApplication(),
            eventId = eventId,
            enabled = true
        )
        _uiState.update {
            it.copy(
                notifyAssessments = true,
                mutedAssessmentIds = updatedMuted
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.rescheduleFromStorage(getApplication())
        }
    }

    fun setNotifyAnnouncements(enabled: Boolean) {
        feedPrefs.setNotifyAnnouncementsEnabled(enabled)
        _uiState.update { it.copy(notifyAnnouncements = enabled) }
    }

    fun setNotifyScheduleChanges(enabled: Boolean) {
        feedPrefs.setNotifyScheduleChangesEnabled(enabled)
        _uiState.update { it.copy(notifyScheduleChanges = enabled) }
    }

    fun setNotifyLeadMinutes(minutes: Int) {
        val valid = minutes.coerceIn(5, 30)
        prefs.edit().putInt(KEY_NOTIFY_LEAD_MINUTES, valid).apply()
        _uiState.update { it.copy(notifyLeadMinutes = valid) }
    }

    fun applyRecommendedAlertDefaults() {
        prefs.edit()
            .putBoolean(KEY_NOTIFY_CLASSES, NotificationDefaults.DEFAULT_NOTIFY_CLASSES)
            .putBoolean(KEY_NOTIFY_PERSONAL, NotificationDefaults.DEFAULT_NOTIFY_PERSONAL)
            .putBoolean(KEY_NOTIFY_DEADLINES, NotificationDefaults.DEFAULT_NOTIFY_DEADLINES)
            .putBoolean(KEY_NOTIFY_ASSESSMENTS, NotificationDefaults.DEFAULT_NOTIFY_ASSESSMENTS)
            .putBoolean(KEY_ALERTS_RECOMMENDED_CARD_DISMISSED, true)
            .putBoolean(KEY_ALERTS_PERMISSION_DECLINED, false)
            .putBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, true)
            .apply()
        feedPrefs.setNotifyAnnouncementsEnabled(NotificationDefaults.DEFAULT_NOTIFY_ANNOUNCEMENTS)
        feedPrefs.setNotifyScheduleChangesEnabled(NotificationDefaults.DEFAULT_NOTIFY_SCHEDULE_CHANGES)
        _uiState.update {
            it.copy(
                notifyClasses = NotificationDefaults.DEFAULT_NOTIFY_CLASSES,
                notifyPersonal = NotificationDefaults.DEFAULT_NOTIFY_PERSONAL,
                notifyDeadlines = NotificationDefaults.DEFAULT_NOTIFY_DEADLINES,
                notifyAssessments = NotificationDefaults.DEFAULT_NOTIFY_ASSESSMENTS,
                notifyAnnouncements = NotificationDefaults.DEFAULT_NOTIFY_ANNOUNCEMENTS,
                notifyScheduleChanges = NotificationDefaults.DEFAULT_NOTIFY_SCHEDULE_CHANGES,
                showFriendlyAlertsOnboarding = false,
                showRecommendedAlertsCard = false,
                showQuietTurnOnAlertsCard = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.rescheduleFromStorage(getApplication())
        }
    }

    fun declineFriendlyAlertsOnboarding() {
        prefs.edit()
            .putBoolean(KEY_ALERTS_ONBOARDING_SHOWN, true)
            .putBoolean(KEY_ALERTS_PERMISSION_DECLINED, true)
            .putBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, false)
            .apply()
        _uiState.update {
            it.copy(
                showFriendlyAlertsOnboarding = false,
                showQuietTurnOnAlertsCard = true
            )
        }
    }

    fun dismissRecommendedAlertsCard() {
        prefs.edit().putBoolean(KEY_ALERTS_RECOMMENDED_CARD_DISMISSED, true).apply()
        _uiState.update { it.copy(showRecommendedAlertsCard = false) }
    }

    fun dismissQuietTurnOnAlertsCard() {
        prefs.edit().putBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, true).apply()
        _uiState.update { it.copy(showQuietTurnOnAlertsCard = false) }
    }

    // --- Stage 9: Setup Link, Details with AI, Tips, What's new ---

    fun handleIncomingSetupLink(rawUri: String) {
        when (val result = SetupLinkParser.parse(rawUri)) {
            is SetupLinkParseResult.Valid -> {
                _uiState.update { it.copy(pendingSetupLink = result) }
            }
            is SetupLinkParseResult.Invalid -> {
                showNotice("That setup link could not be opened: ${result.reason}")
            }
        }
    }

    fun confirmSetupLink() {
        val pending = _uiState.value.pendingSetupLink ?: return
        _uiState.update { it.copy(pendingSetupLink = null) }
        useTestedManifestUrl(pending.manifestUrl)
    }

    fun dismissSetupLink() {
        _uiState.update { it.copy(pendingSetupLink = null) }
    }

    fun openAddDetailsWithAi() {
        _uiState.update { it.copy(isAddDetailsWithAiOpen = true) }
    }

    fun closeAddDetailsWithAi() {
        _uiState.update { it.copy(isAddDetailsWithAiOpen = false) }
    }

    fun importDetailsCsv(rawCsv: String) {
        viewModelScope.launch {
            val parseResult = DetailsCsvParser.parse(rawCsv)
            if (parseResult.errorMessage != null) {
                showNotice(parseResult.errorMessage)
                return@launch
            }
            val masterEvents = compositeSchedule.value.events
            val holidays = holidayRepository.getAllHolidays().first()
            val holidayDates = holidays.map { it.date.trim() }.toSet()
            val report = DetailsOverlayMatcher.matchAndBuild(
                parsedRows = parseResult.rows,
                masterEvents = masterEvents,
                holidayDates = holidayDates,
                skippedInvalidRows = parseResult.skippedInvalidRows
            )
            withContext(Dispatchers.IO) {
                if (report.savedDetails.isNotEmpty()) {
                    importedEventDetailDao.upsertAll(report.savedDetails)
                }
            }
            _uiState.update { it.copy(lastDetailsImportReport = report) }
            showNotice(report.summaryLine)
            WidgetScheduler.triggerRefreshAsync(getApplication())
        }
    }

    fun clearAllImportedDetails() {
        viewModelScope.launch(Dispatchers.IO) {
            importedEventDetailDao.deleteAll()
            WidgetScheduler.triggerRefreshAsync(getApplication())
        }
        _uiState.update { it.copy(lastDetailsImportReport = null) }
        showNotice("Cleared all imported details.")
    }

    fun clearImportedDetailsForSubject(normalizedSubject: String) {
        viewModelScope.launch(Dispatchers.IO) {
            importedEventDetailDao.deleteBySubject(normalizedSubject)
            WidgetScheduler.triggerRefreshAsync(getApplication())
        }
        showNotice("Cleared imported details for that subject.")
    }

    fun openTipsScreen() {
        prefs.edit().putBoolean(KEY_TIPS_SEEN, true).apply()
        _uiState.update { it.copy(isTipsScreenOpen = true, hasUnreadTips = false) }
    }

    fun closeTipsScreen() {
        _uiState.update { it.copy(isTipsScreenOpen = false) }
    }

    fun setShowTipOfTheDay(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_TIP_OF_THE_DAY, enabled).apply()
        _uiState.update { it.copy(showTipOfTheDay = enabled) }
    }

    fun dismissTipOfTheDayToday() {
        val todayIso = LocalDate.now().toString()
        prefs.edit().putString(KEY_TIP_OF_DAY_DISMISSED_DATE, todayIso).apply()
        _uiState.update { it.copy(tipOfTheDayDismissedDate = todayIso) }
    }

    fun dismissWhatsNewDialog() {
        prefs.edit().putBoolean(KEY_WHATS_NEW_V9_SHOWN, true).apply()
        _uiState.update { it.copy(showWhatsNewDialog = false) }
    }

    fun recordAlertsPermissionResult(granted: Boolean) {
        if (granted) {
            prefs.edit()
                .putBoolean(KEY_ALERTS_PERMISSION_DECLINED, false)
                .putBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, true)
                .apply()
            _uiState.update { it.copy(showQuietTurnOnAlertsCard = false) }
        } else {
            prefs.edit()
                .putBoolean(KEY_ALERTS_PERMISSION_DECLINED, true)
                .putBoolean(KEY_ALERTS_QUIET_CARD_DISMISSED, false)
                .apply()
            _uiState.update { it.copy(showQuietTurnOnAlertsCard = true) }
        }
    }

    fun reopenOnboarding() {
        _uiState.update {
            it.copy(
                isSettingsOpen = false,
                isReopeningOnboarding = true
            )
        }
    }

    fun setManifestUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isNotEmpty() && trimmed != FeedConfig.MANIFEST_URL &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            showNotice("Manifest URL must start with https://")
            return
        }
        val stored = if (trimmed.isEmpty()) FeedConfig.MANIFEST_URL else trimmed
        feedPrefs.setManifestUrl(stored)
        FeedSyncScheduler.scheduleNextSync(getApplication())
        _uiState.update {
            it.copy(
                manifestUrl = feedPrefs.getRawManifestUrl(),
                nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
            )
        }

        if (FeedConfig.isManifestConfigured(stored)) {
            viewModelScope.launch {
                val catalog = feedOrchestrator.refreshCatalogFromNetwork()
                _uiState.update { state ->
                    val resolvedProgramId = if (!TimetableRegistry.isCustomCsv(state.selectedProgramId) &&
                        catalog.none { it.id.equals(state.selectedProgramId, ignoreCase = true) && it.isAvailable }
                    ) {
                        TimetableRegistry.findProgram(state.selectedProgramId, catalog).id
                    } else {
                        state.selectedProgramId
                    }
                    val resolvedProgram = TimetableRegistry.findProgram(resolvedProgramId, catalog)
                    state.copy(
                        availablePrograms = catalog,
                        selectedProgramId = resolvedProgramId,
                        selectedBuiltInBatch = normalizeBatch(state.selectedBuiltInBatch, resolvedProgram),
                        lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                        lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                        lastCheckReport = feedPrefs.getLastCheckReport(),
                        feedCheckHistory = feedPrefs.getCheckHistory(),
                        nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
                    )
                }
                showNotice("Manifest URL saved.")
            }
        } else {
            showNotice("Manifest URL cleared.")
        }
    }

    fun setAutoUpdateFeeds(enabled: Boolean) {
        feedPrefs.setAutoUpdateEnabled(enabled)
        FeedSyncScheduler.scheduleNextSync(getApplication())
        _uiState.update {
            it.copy(
                autoUpdateFeeds = enabled,
                nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
            )
        }
    }

    fun setFeedCheckFrequency(frequency: FeedCheckFrequency) {
        feedPrefs.setCheckFrequency(frequency)
        FeedSyncScheduler.scheduleNextSync(getApplication())
        _uiState.update {
            it.copy(
                feedCheckFrequency = frequency,
                nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
            )
        }
    }

    fun dismissBatteryHint() {
        feedPrefs.setBatteryHintDismissed(true)
        _uiState.update { it.copy(isBatteryHintDismissed = true) }
    }

    fun checkFeedsManually() {
        if (_uiState.value.isCheckingFeeds) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingFeeds = true) }
            val outcome = feedOrchestrator.checkForUpdates(
                programId = _uiState.value.selectedProgramId,
                batchCode = _uiState.value.selectedBuiltInBatch,
                isManual = true,
                trigger = CheckTrigger.SETTINGS_MANUAL
            )
            pullRefreshCoordinator.recordCompletedCheck(outcome)
            val refreshedCatalog = feedOrchestrator.loadCachedPrograms()
            val latestReport = feedPrefs.getLastCheckReport()
            _uiState.update {
                it.copy(
                    isCheckingFeeds = false,
                    availablePrograms = refreshedCatalog,
                    lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                    lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                    nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
                    lastCheckReport = latestReport,
                    feedCheckHistory = feedPrefs.getCheckHistory(),
                    installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                    installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                    installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS)
                )
            }
            refreshCachedFeedUiState()
            when (outcome) {
                FeedCheckOutcome.NotConfigured -> showNotice("Manifest URL is not set up yet.")
                FeedCheckOutcome.Skipped -> showNotice("Auto-update is paused.")
                FeedCheckOutcome.UpToDate -> showNotice(latestReport?.summaryLine ?: "Up to date")
                is FeedCheckOutcome.Error -> showNotice(outcome.message)
                is FeedCheckOutcome.NeedsConfirmation -> {
                    if (outcome.newAnnouncementItems.isNotEmpty()) {
                        ClassTrackAlarmReceiver.postAnnouncementNotifications(
                            getApplication(),
                            outcome.newAnnouncementItems
                        )
                    } else if (outcome.newUnreadAnnouncements > 0) {
                        ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                            getApplication(),
                            outcome.newUnreadAnnouncements
                        )
                    }
                    if (outcome.assignmentChanges > 0) {
                        withContext(Dispatchers.IO) {
                            ReminderScheduler.rescheduleFromStorage(getApplication())
                        }
                    }
                    _uiState.update { it.copy(pendingFeedProposal = outcome.proposal) }
                }
                is FeedCheckOutcome.AppliedSilently -> {
                    if (outcome.newAnnouncementItems.isNotEmpty()) {
                        ClassTrackAlarmReceiver.postAnnouncementNotifications(
                            getApplication(),
                            outcome.newAnnouncementItems
                        )
                    } else if (outcome.newUnreadAnnouncements > 0) {
                        ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                            getApplication(),
                            outcome.newUnreadAnnouncements
                        )
                    }
                    if (outcome.assignmentChanges > 0 || outcome.timetableChanges > 0) {
                        withContext(Dispatchers.IO) {
                            ReminderScheduler.rescheduleFromStorage(getApplication())
                        }
                    }
                    val prefix = if (outcome.timetableChanges > 0) "Timetable updated" else "Updated"
                    showNotice("$prefix: ${outcome.summaryText}")
                }
            }
            WidgetScheduler.triggerRefreshAsync(getApplication())
        }
    }

    fun resetDownloadedFeedsAndReload() {
        if (_uiState.value.isCheckingFeeds) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingFeeds = true, pendingFeedProposal = null) }
            val outcome = feedOrchestrator.resetDownloadedFeedsAndReload(
                programId = _uiState.value.selectedProgramId,
                batchCode = _uiState.value.selectedBuiltInBatch
            )
            pullRefreshCoordinator.recordCompletedCheck(outcome)
            val refreshedCatalog = feedOrchestrator.loadCachedPrograms()
            val latestReport = feedPrefs.getLastCheckReport()
            _uiState.update {
                it.copy(
                    isCheckingFeeds = false,
                    availablePrograms = refreshedCatalog,
                    lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                    lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                    nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
                    lastCheckReport = latestReport,
                    feedCheckHistory = feedPrefs.getCheckHistory(),
                    installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                    installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                    installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS)
                )
            }
            refreshCachedFeedUiState()
            withContext(Dispatchers.IO) {
                ReminderScheduler.rescheduleFromStorage(getApplication())
            }
            when (outcome) {
                FeedCheckOutcome.NotConfigured -> showNotice("Manifest URL is not set up yet.")
                FeedCheckOutcome.Skipped -> showNotice("Feeds reset. Unable to re-download right now.")
                FeedCheckOutcome.UpToDate -> showNotice("Feeds reset and reloaded")
                is FeedCheckOutcome.Error -> showNotice(outcome.message)
                is FeedCheckOutcome.NeedsConfirmation -> {
                    _uiState.update { it.copy(pendingFeedProposal = outcome.proposal) }
                }
                is FeedCheckOutcome.AppliedSilently -> {
                    showNotice("Feeds reloaded: ${outcome.summaryText}")
                }
            }
            WidgetScheduler.triggerRefreshAsync(getApplication())
        }
    }

    fun refreshFromPull(nowMs: Long = System.currentTimeMillis()) {
        val current = _uiState.value
        if (current.isCheckingFeeds || current.isPullRefreshing) return

        if (feedPrefs.getResolvedManifestUrl() == null) {
            showNotice(FeedPullRefreshCoordinator.present(FeedCheckOutcome.NotConfigured).snackbarMessage)
            WidgetScheduler.triggerRefreshAsync(getApplication())
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPullRefreshing = true, isCheckingFeeds = true) }
            try {
                val outcome = feedOrchestrator.checkForUpdates(
                    programId = _uiState.value.selectedProgramId,
                    batchCode = _uiState.value.selectedBuiltInBatch,
                    isManual = false,
                    trigger = CheckTrigger.PULL_TO_REFRESH
                )
                pullRefreshCoordinator.recordCompletedCheck(outcome)
                val refreshedCatalog = feedOrchestrator.loadCachedPrograms()
                _uiState.update {
                    it.copy(
                        availablePrograms = refreshedCatalog,
                        lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                        lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                        nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
                        lastCheckReport = feedPrefs.getLastCheckReport(),
                        feedCheckHistory = feedPrefs.getCheckHistory(),
                        installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                        installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                        installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS)
                    )
                }
                refreshCachedFeedUiState()
                when (outcome) {
                    is FeedCheckOutcome.NeedsConfirmation -> {
                        if (outcome.newAnnouncementItems.isNotEmpty()) {
                            ClassTrackAlarmReceiver.postAnnouncementNotifications(
                                getApplication(),
                                outcome.newAnnouncementItems
                            )
                        } else if (outcome.newUnreadAnnouncements > 0) {
                            ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                                getApplication(),
                                outcome.newUnreadAnnouncements
                            )
                        }
                        if (outcome.assignmentChanges > 0) {
                            withContext(Dispatchers.IO) {
                                ReminderScheduler.rescheduleFromStorage(getApplication())
                            }
                        }
                    }
                    is FeedCheckOutcome.AppliedSilently -> {
                        if (outcome.newAnnouncementItems.isNotEmpty()) {
                            ClassTrackAlarmReceiver.postAnnouncementNotifications(
                                getApplication(),
                                outcome.newAnnouncementItems
                            )
                        } else if (outcome.newUnreadAnnouncements > 0) {
                            ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                                getApplication(),
                                outcome.newUnreadAnnouncements
                            )
                        }
                        if (outcome.assignmentChanges > 0 || outcome.timetableChanges > 0) {
                            withContext(Dispatchers.IO) {
                                ReminderScheduler.rescheduleFromStorage(getApplication())
                            }
                        }
                    }
                    else -> Unit
                }
                val presentation = FeedPullRefreshCoordinator.present(outcome)
                if (presentation.proposalToOpen != null) {
                    _uiState.update { it.copy(pendingFeedProposal = presentation.proposalToOpen) }
                }
                showNotice(presentation.snackbarMessage)
                WidgetScheduler.triggerRefreshAsync(getApplication())
            } finally {
                _uiState.update { it.copy(isPullRefreshing = false, isCheckingFeeds = false) }
            }
        }
    }

    fun checkFeedsOnForegroundIfStale() {
        val latestLastCheck = feedPrefs.getLastCheckTime()
        val latestLastUpdated = feedPrefs.getLastUpdatedTime()
        val latestReport = feedPrefs.getLastCheckReport()
        val latestHistory = feedPrefs.getCheckHistory()
        val latestNextCheck = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
        _uiState.update {
            it.copy(
                lastFeedCheckTimeMillis = latestLastCheck,
                lastFeedUpdatedTimeMillis = latestLastUpdated,
                lastCheckReport = latestReport,
                feedCheckHistory = latestHistory,
                nextFeedCheckMillis = latestNextCheck
            )
        }
        val state = _uiState.value
        if (state.tellMeAboutNewVersions) {
            checkLatestAppRelease(force = false)
        }
        if (!state.isOnboardingDone || !state.autoUpdateFeeds) return
        if (!FeedConfig.isManifestConfigured(state.manifestUrl)) return
        val shouldRun = AppOpenCheckThrottle.shouldRunCheck(
            trigger = CheckTrigger.APP_OPENED,
            lastSuccessMillis = feedPrefs.getLastSuccessfulCheckTime(),
            lastFailureMillis = feedPrefs.getLastFailedCheckTime(),
            nowMillis = System.currentTimeMillis()
        )
        if (!shouldRun) return
        if (state.isCheckingFeeds || state.isPullRefreshing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isPullRefreshing = true, isCheckingFeeds = true) }
            try {
                val outcome = feedOrchestrator.checkForUpdates(
                    programId = _uiState.value.selectedProgramId,
                    batchCode = _uiState.value.selectedBuiltInBatch,
                    isManual = false,
                    trigger = CheckTrigger.APP_OPENED
                )
                pullRefreshCoordinator.recordCompletedCheck(outcome)
                val refreshedCatalog = feedOrchestrator.loadCachedPrograms()
                _uiState.update {
                    it.copy(
                        availablePrograms = refreshedCatalog,
                        lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                        lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                        nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication()),
                        lastCheckReport = feedPrefs.getLastCheckReport(),
                        feedCheckHistory = feedPrefs.getCheckHistory(),
                        installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                        installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                        installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS)
                    )
                }
                refreshCachedFeedUiState()
                when (outcome) {
                    is FeedCheckOutcome.NeedsConfirmation -> {
                        if (outcome.newAnnouncementItems.isNotEmpty()) {
                            ClassTrackAlarmReceiver.postAnnouncementNotifications(
                                getApplication(),
                                outcome.newAnnouncementItems
                            )
                        } else if (outcome.newUnreadAnnouncements > 0) {
                            ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                                getApplication(),
                                outcome.newUnreadAnnouncements
                            )
                        }
                        if (outcome.assignmentChanges > 0) {
                            withContext(Dispatchers.IO) {
                                ReminderScheduler.rescheduleFromStorage(getApplication())
                            }
                        }
                        _uiState.update { it.copy(pendingFeedProposal = outcome.proposal) }
                    }
                    is FeedCheckOutcome.AppliedSilently -> {
                        if (outcome.newAnnouncementItems.isNotEmpty()) {
                            ClassTrackAlarmReceiver.postAnnouncementNotifications(
                                getApplication(),
                                outcome.newAnnouncementItems
                            )
                        } else if (outcome.newUnreadAnnouncements > 0) {
                            ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                                getApplication(),
                                outcome.newUnreadAnnouncements
                            )
                        }
                        if (outcome.timetableChanges > 0) {
                            ClassTrackAlarmReceiver.postScheduleChangeDigestIfNeeded(
                                getApplication(),
                                _uiState.value.selectedBuiltInBatch
                            )
                        }
                        if (outcome.assignmentChanges > 0 || outcome.timetableChanges > 0) {
                            withContext(Dispatchers.IO) {
                                ReminderScheduler.rescheduleFromStorage(getApplication())
                            }
                        }
                        if (outcome.totalChanges > 0) {
                            val prefix = if (outcome.timetableChanges > 0) "Timetable updated" else "Updated"
                            showNotice("$prefix: ${outcome.summaryText}")
                        }
                    }
                    is FeedCheckOutcome.Error -> {
                        showNotice("Couldn't check for updates")
                    }
                    FeedCheckOutcome.UpToDate,
                    FeedCheckOutcome.NotConfigured,
                    FeedCheckOutcome.Skipped -> Unit
                }
                WidgetScheduler.triggerRefreshAsync(getApplication())
            } finally {
                _uiState.update { it.copy(isPullRefreshing = false, isCheckingFeeds = false) }
            }
        }
    }

    fun confirmPendingFeedUpdate() {
        val proposal = _uiState.value.pendingFeedProposal ?: return
        viewModelScope.launch {
            feedOrchestrator.applyProposal(proposal)
            val refreshedCatalog = feedOrchestrator.loadCachedPrograms()
            _uiState.update {
                it.copy(
                    pendingFeedProposal = null,
                    availablePrograms = refreshedCatalog,
                    lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                    installedTimetableVersion = feedPrefs.getInstalledVersion(FeedKind.TIMETABLE),
                    installedFaVersion = feedPrefs.getInstalledVersion(FeedKind.FA),
                    installedNoClassVersion = feedPrefs.getInstalledVersion(FeedKind.NOCLASS)
                )
            }
            refreshCachedFeedUiState()
            withContext(Dispatchers.IO) {
                ReminderScheduler.rescheduleFromStorage(getApplication())
            }
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Updated: ${proposal.summaryText}")
        }
    }

    fun dismissPendingFeedUpdate() {
        _uiState.update { it.copy(pendingFeedProposal = null) }
    }

    fun verifyOnboardingManifestUrl(
        rawUrl: String,
        onAdvanceToPrograms: () -> Unit,
        onAdvanceToBatch: () -> Unit
    ) {
        if (_uiState.value.isCheckingOnboardingManifest) return
        lastVerifyRawUrl = rawUrl
        lastVerifyOnPrograms = onAdvanceToPrograms
        lastVerifyOnBatch = onAdvanceToBatch
        val showProgress = isInFirstSetupFlow

        firstSetupJob?.cancel()
        firstSetupJob = viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        isCheckingOnboardingManifest = true,
                        onboardingManifestError = null,
                        firstSetupState = if (showProgress) {
                            FirstSetupUiState(
                                isVisible = true,
                                currentStep = FirstSetupStep.CHECKING_LINK,
                                retrySource = FirstSetupRetrySource.MANIFEST_VERIFY,
                                isOfflineImportMode = false
                            )
                        } else {
                            it.firstSetupState
                        }
                    )
                }
                val result = feedOrchestrator.verifyAndSaveManifestUrl(rawUrl) { ev ->
                    if (showProgress) {
                        updateFirstSetupProgress(ev)
                    }
                }
                if (!result.isSuccess) {
                    val errMsg = result.errorMessage ?: "Couldn't verify manifest link."
                    _uiState.update {
                        it.copy(
                            isCheckingOnboardingManifest = false,
                            onboardingManifestError = errMsg,
                            lastCheckReport = feedPrefs.getLastCheckReport(),
                            feedCheckHistory = feedPrefs.getCheckHistory(),
                            firstSetupState = if (showProgress) {
                                it.firstSetupState.copy(
                                    isVisible = true,
                                    currentStep = FirstSetupStep.FAILED,
                                    errorMessage = errMsg,
                                    errorReport = result.diagnosticReport ?: feedPrefs.getLastCheckReport()?.toShareableText(),
                                    retrySource = FirstSetupRetrySource.MANIFEST_VERIFY,
                                    isOfflineImportMode = false
                                )
                            } else {
                                it.firstSetupState
                            }
                        )
                    }
                    return@launch
                }

                FeedSyncScheduler.scheduleNextSync(getApplication())
                val availableOnly = result.programs.filter { it.isAvailable }
                _uiState.update {
                    it.copy(
                        isCheckingOnboardingManifest = false,
                        onboardingManifestError = null,
                        manifestUrl = feedPrefs.getRawManifestUrl(),
                        availablePrograms = result.programs,
                        lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                        nextFeedCheckMillis = FeedSyncScheduler.computeNextScheduledCheckMillis(getApplication())
                    )
                }

                when {
                    availableOnly.size == 1 -> {
                        val only = availableOnly.first()
                        if (only.hasBatches) {
                            selectProgramId(only.id)
                            if (showProgress) {
                                _uiState.update { it.copy(firstSetupState = FirstSetupUiState()) }
                            }
                            onAdvanceToBatch()
                        } else {
                            prefs.edit()
                                .putString(KEY_PROGRAM_ID, only.id)
                                .putString(KEY_BATCH, "")
                                .apply()
                            _uiState.update {
                                it.copy(
                                    selectedProgramId = only.id,
                                    selectedBuiltInBatch = ""
                                )
                            }
                            runLoadTimetableInternal(
                                batch = "",
                                programId = only.id,
                                showFirstSetupProgress = showProgress
                            )
                        }
                    }
                    availableOnly.size > 1 -> {
                        if (showProgress) {
                            _uiState.update { it.copy(firstSetupState = FirstSetupUiState()) }
                        }
                        onAdvanceToPrograms()
                    }
                    else -> {
                        val noClassesMsg = "No active classes found in this manifest."
                        _uiState.update {
                            it.copy(
                                onboardingManifestError = noClassesMsg,
                                firstSetupState = if (showProgress) {
                                    it.firstSetupState.copy(
                                        isVisible = true,
                                        currentStep = FirstSetupStep.FAILED,
                                        errorMessage = noClassesMsg,
                                        errorReport = feedPrefs.getLastCheckReport()?.toShareableText(),
                                        retrySource = FirstSetupRetrySource.MANIFEST_VERIFY,
                                        isOfflineImportMode = false
                                    )
                                } else {
                                    it.firstSetupState
                                }
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        isCheckingOnboardingManifest = false,
                        firstSetupState = FirstSetupUiState()
                    )
                }
            }
        }
    }

    fun openSetupGuide() {
        _uiState.update { it.copy(isSetupGuideOpen = true) }
    }

    fun closeSetupGuide() {
        _uiState.update { it.copy(isSetupGuideOpen = false) }
    }

    fun testFeedLink(rawUrl: String) {
        if (_uiState.value.isTestingFeedLink) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingFeedLink = true) }
            val report = feedOrchestrator.testFeedOrManifestUrl(rawUrl)
            _uiState.update {
                it.copy(
                    isTestingFeedLink = false,
                    linkTestReport = report
                )
            }
        }
    }

    fun useTestedManifestUrl(normalizedUrl: String) {
        setManifestUrl(normalizedUrl)
        _uiState.update { it.copy(isSetupGuideOpen = false) }
    }

    // CSV Import Logic
    fun openCsvImportDialog(fromProgramSetup: Boolean = false) {
        _uiState.update {
            it.copy(
                isCsvImportDialogOpen = true,
                isImportProcessing = false,
                isCsvFromProgramSetup = fromProgramSetup,
                stagedOfflineFiles = emptyList(),
                offlineImportBatchFilter = it.selectedBuiltInBatch
            )
        }
    }

    fun closeCsvImportDialog() {
        _uiState.update {
            it.copy(
                isCsvImportDialogOpen = false,
                isImportProcessing = false,
                isCsvFromProgramSetup = false,
                stagedOfflineFiles = emptyList(),
                offlineImportBatchFilter = ""
            )
        }
    }

    fun addStagedOfflineFiles(newFiles: List<OfflineStagedCsvFile>) {
        if (newFiles.isEmpty()) return
        _uiState.update { state ->
            state.copy(stagedOfflineFiles = state.stagedOfflineFiles + newFiles)
        }
    }

    fun setOfflineImportBatchFilter(filter: String) {
        _uiState.update { it.copy(offlineImportBatchFilter = filter) }
    }

    fun overrideStagedOfflineCsvType(fileId: String, type: CsvDetectedType) {
        _uiState.update { state ->
            state.copy(
                stagedOfflineFiles = state.stagedOfflineFiles.map { file ->
                    if (file.id == fileId) OfflineCsvBatchImporter.overrideFileType(file, type) else file
                }
            )
        }
    }

    fun removeStagedOfflineCsvFile(fileId: String) {
        _uiState.update { state ->
            state.copy(stagedOfflineFiles = state.stagedOfflineFiles.filterNot { it.id == fileId })
        }
    }

    fun confirmOfflineCsvBundleImport() {
        val files = _uiState.value.stagedOfflineFiles.filter { it.isValid }
        if (files.isEmpty() || _uiState.value.isImportProcessing) return
        val batchFilter = _uiState.value.offlineImportBatchFilter.trim().ifBlank { null }
        val targetProgramId = _uiState.value.selectedProgramId.ifBlank { TimetableRegistry.CUSTOM_CSV_PROGRAM_ID }
        val showProgress = isInFirstSetupFlow && _uiState.value.isCsvFromProgramSetup

        if (showProgress) {
            firstSetupJob?.cancel()
            firstSetupJob = viewModelScope.launch {
                try {
                    runOfflineCsvBundleImportInternal(
                        files = files,
                        batchFilter = batchFilter,
                        targetProgramId = targetProgramId,
                        showProgress = true
                    )
                } catch (_: CancellationException) {
                    _uiState.update {
                        it.copy(
                            isImportProcessing = false,
                            firstSetupState = FirstSetupUiState()
                        )
                    }
                }
            }
        } else {
            viewModelScope.launch {
                runOfflineCsvBundleImportInternal(
                    files = files,
                    batchFilter = batchFilter,
                    targetProgramId = targetProgramId,
                    showProgress = false
                )
            }
        }
    }

    private suspend fun runOfflineCsvBundleImportInternal(
        files: List<OfflineStagedCsvFile>,
        batchFilter: String?,
        targetProgramId: String,
        showProgress: Boolean
    ) {
        _uiState.update {
            it.copy(
                isImportProcessing = true,
                isCsvImportDialogOpen = if (showProgress) false else it.isCsvImportDialogOpen,
                firstSetupState = if (showProgress) {
                    FirstSetupUiState(
                        isVisible = true,
                        currentStep = FirstSetupStep.DOWNLOADING_FEEDS,
                        downloadedCount = 0,
                        totalFeedsCount = files.size,
                        currentFeedName = files.firstOrNull()?.fileName.orEmpty(),
                        retrySource = FirstSetupRetrySource.OFFLINE_CSV_BUNDLE,
                        isOfflineImportMode = true
                    )
                } else {
                    it.firstSetupState
                }
            )
        }
        val summary = feedOrchestrator.importOfflineStagedFiles(
            files = files,
            batchCode = batchFilter,
            programId = targetProgramId,
            onProgress = { ev ->
                if (showProgress) {
                    updateFirstSetupProgress(ev)
                }
            }
        )
        if (showProgress && summary.totalItems == 0 && !summary.hasManifest) {
            val errMsg = summary.warnings.firstOrNull() ?: "No valid rows found in selected files."
            _uiState.update {
                it.copy(
                    isImportProcessing = false,
                    lastCheckReport = feedPrefs.getLastCheckReport(),
                    firstSetupState = it.firstSetupState.copy(
                        isVisible = true,
                        currentStep = FirstSetupStep.FAILED,
                        errorMessage = errMsg,
                        errorReport = feedPrefs.getLastCheckReport()?.toShareableText()
                            ?: summary.warnings.joinToString("\n").ifBlank { errMsg },
                        retrySource = FirstSetupRetrySource.OFFLINE_CSV_BUNDLE,
                        isOfflineImportMode = true
                    )
                )
            }
            return
        }

        val updatedPrograms = feedOrchestrator.loadCachedPrograms()
        val resolvedProgramId = if (summary.hasManifest && updatedPrograms.isNotEmpty()) {
            updatedPrograms.firstOrNull { it.isAvailable }?.id ?: TimetableRegistry.CUSTOM_CSV_PROGRAM_ID
        } else {
            TimetableRegistry.CUSTOM_CSV_PROGRAM_ID
        }
        val shouldCloseOnboarding = _uiState.value.isCsvFromProgramSetup
        if (shouldCloseOnboarding) {
            prefs.edit()
                .putBoolean(KEY_ONBOARDING_DONE, true)
                .putString(KEY_PROGRAM_ID, resolvedProgramId)
                .apply { if (batchFilter != null) putString(KEY_BATCH, batchFilter) }
                .apply()
        }
        if (showProgress) {
            _uiState.update {
                it.copy(
                    firstSetupState = it.firstSetupState.copy(
                        isVisible = true,
                        currentStep = FirstSetupStep.DONE
                    )
                )
            }
            delay(350)
        }
        _uiState.update { state ->
            state.copy(
                isImportProcessing = false,
                isCsvImportDialogOpen = false,
                isCsvFromProgramSetup = false,
                stagedOfflineFiles = emptyList(),
                offlineImportBatchFilter = "",
                availablePrograms = updatedPrograms.ifEmpty { state.availablePrograms },
                selectedProgramId = if (shouldCloseOnboarding) resolvedProgramId else state.selectedProgramId,
                selectedBuiltInBatch = batchFilter ?: state.selectedBuiltInBatch,
                lastFeedCheckTimeMillis = feedPrefs.getLastCheckTime(),
                lastFeedUpdatedTimeMillis = feedPrefs.getLastUpdatedTime(),
                lastCheckReport = feedPrefs.getLastCheckReport(),
                feedCheckHistory = feedPrefs.getCheckHistory(),
                isOnboardingResolved = true,
                isOnboardingDone = if (shouldCloseOnboarding) true else state.isOnboardingDone,
                isReopeningOnboarding = if (shouldCloseOnboarding) false else state.isReopeningOnboarding,
                isYearBatchPickerOpen = if (shouldCloseOnboarding) false else state.isYearBatchPickerOpen,
                isSettingsOpen = if (shouldCloseOnboarding) false else state.isSettingsOpen,
                firstSetupState = FirstSetupUiState(),
                viewMode = if (shouldCloseOnboarding) CalendarViewMode.DAY else state.viewMode,
                userNotice = summary.toNoticeText(),
                userNoticeId = System.nanoTime(),
                userNoticeHasUndo = false
            )
        }
        refreshCachedFeedUiState()
        withContext(Dispatchers.IO) {
            ReminderScheduler.rescheduleFromStorage(getApplication())
        }
        WidgetScheduler.triggerRefreshAsync(getApplication())
    }

    fun processCsvImport(csvContent: String, packageTagInput: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportProcessing = true) }
            val detected = withContext(Dispatchers.Default) {
                FeedLinkTester.detectType(csvContent)
            }
            if (detected != CsvDetectedType.TIMETABLE && detected != CsvDetectedType.UNKNOWN) {
                val staged = withContext(Dispatchers.Default) {
                    OfflineCsvBatchImporter.stageFile(
                        id = "paste_${System.nanoTime()}",
                        fileName = packageTagInput.ifBlank { detected.wireFileName() },
                        csvContent = csvContent
                    )
                }
                if (!staged.isValid) {
                    _uiState.update {
                        it.copy(
                            isImportProcessing = false,
                            userNotice = staged.inspection.error ?: "Could not parse pasted CSV.",
                            userNoticeId = System.nanoTime(),
                            userNoticeHasUndo = false
                        )
                    }
                    return@launch
                }
                val batchFilter = _uiState.value.selectedBuiltInBatch.ifBlank { null }
                val summary = feedOrchestrator.importOfflineStagedFiles(
                    files = listOf(staged),
                    batchCode = batchFilter,
                    programId = _uiState.value.selectedProgramId.ifBlank { TimetableRegistry.CUSTOM_CSV_PROGRAM_ID }
                )
                val updatedPrograms = feedOrchestrator.loadCachedPrograms()
                completeCustomCsvSetupIfNeeded()
                refreshCachedFeedUiState()
                withContext(Dispatchers.IO) {
                    ReminderScheduler.rescheduleFromStorage(getApplication())
                }
                WidgetScheduler.triggerRefreshAsync(getApplication())
                _uiState.update { state ->
                    state.copy(
                        isImportProcessing = false,
                        isCsvImportDialogOpen = false,
                        availablePrograms = updatedPrograms.ifEmpty { state.availablePrograms },
                        userNotice = summary.toNoticeText(),
                        userNoticeId = System.nanoTime(),
                        userNoticeHasUndo = false
                    )
                }
                return@launch
            }

            val tag = packageTagInput.trim().ifEmpty {
                "Import_${LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)}_${System.currentTimeMillis() % 10000}"
            }

            val parseResult = withContext(Dispatchers.Default) {
                csvParser.parseCSV(csvContent, tag)
            }
            if (parseResult.errors.isNotEmpty() && parseResult.events.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isImportProcessing = false,
                        importParseErrors = parseResult.errors,
                        isCsvImportDialogOpen = false,
                        isCsvFromProgramSetup = false,
                        userNotice = "CSV Parsing failed: ${parseResult.errors.first().errorMessage}",
                        userNoticeId = System.nanoTime(),
                        userNoticeHasUndo = false
                    )
                }
                return@launch
            }

            // Run Conflict Detection off-thread
            val conflicts = withContext(Dispatchers.Default) {
                conflictDetector.detectConflicts(parseResult.events)
            }
            if (conflicts.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        isImportProcessing = false,
                        pendingImportEvents = parseResult.events,
                        detectedConflicts = conflicts,
                        importParseErrors = parseResult.errors,
                        isCsvImportDialogOpen = false,
                        isConflictResolutionOpen = true
                    )
                }
            } else {
                // No conflicts, directly import in single transaction on IO
                pendingUndoSnapshot = null
                withContext(Dispatchers.IO) {
                    eventRepository.insertEvents(parseResult.events)
                }
                completeCustomCsvSetupIfNeeded()
                WidgetScheduler.triggerRefreshAsync(getApplication())
                _uiState.update {
                    it.copy(
                        isImportProcessing = false,
                        isCsvImportDialogOpen = false,
                        userNotice = "Successfully imported ${parseResult.events.size} timetable events!",
                        userNoticeId = System.nanoTime(),
                        userNoticeHasUndo = false
                    )
                }
            }
        }
    }

    private fun CsvDetectedType.wireFileName(): String = when (this) {
        CsvDetectedType.MANIFEST -> "manifest.csv"
        CsvDetectedType.BATCH -> "batches.csv"
        CsvDetectedType.TIMETABLE -> "timetable.csv"
        CsvDetectedType.PATTERN -> "pattern.csv"
        CsvDetectedType.ROTATION -> "rotation.csv"
        CsvDetectedType.CHANGES -> "changes.csv"
        CsvDetectedType.FA -> "fa.csv"
        CsvDetectedType.NOCLASS -> "noclass.csv"
        CsvDetectedType.ANNOUNCEMENT -> "announcements.csv"
        CsvDetectedType.ASSIGNMENT -> "assignments.csv"
        CsvDetectedType.UNKNOWN -> "schedule.csv"
    }

    fun resolveImportSkipConflicts() {
        viewModelScope.launch {
            pendingUndoSnapshot = null
            val conflictingNewEventIds = _uiState.value.detectedConflicts.map { it.newEvent.id }.toSet()
            val cleanEvents = _uiState.value.pendingImportEvents.filter { it.id !in conflictingNewEventIds }
            if (cleanEvents.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    eventRepository.insertEvents(cleanEvents)
                }
            }
            completeCustomCsvSetupIfNeeded()
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Imported ${cleanEvents.size} clean events (skipped ${conflictingNewEventIds.size} conflicting).")
            closeConflictResolution()
        }
    }

    fun resolveImportReplaceConflicts() {
        viewModelScope.launch {
            pendingUndoSnapshot = null
            val conflicts = _uiState.value.detectedConflicts
            val existingEventsToCancel = conflicts.mapNotNull { it.existingEvent }
            withContext(Dispatchers.IO) {
                for (ex in existingEventsToCancel) {
                    eventRepository.updateEvent(ex.copy(isCancelled = true, updatedAt = System.currentTimeMillis()))
                }
                eventRepository.insertEvents(_uiState.value.pendingImportEvents)
            }
            completeCustomCsvSetupIfNeeded()
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Replaced/cancelled ${existingEventsToCancel.size} existing events and imported ${_uiState.value.pendingImportEvents.size} events.")
            closeConflictResolution()
        }
    }

    fun resolveImportForceAll() {
        viewModelScope.launch {
            pendingUndoSnapshot = null
            withContext(Dispatchers.IO) {
                eventRepository.insertEvents(_uiState.value.pendingImportEvents)
            }
            completeCustomCsvSetupIfNeeded()
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Force imported ${_uiState.value.pendingImportEvents.size} events.")
            closeConflictResolution()
        }
    }

    fun closeConflictResolution() {
        _uiState.update {
            it.copy(
                isConflictResolutionOpen = false,
                pendingImportEvents = emptyList(),
                detectedConflicts = emptyList(),
                isCsvFromProgramSetup = false
            )
        }
    }

    private fun completeCustomCsvSetupIfNeeded() {
        if (!_uiState.value.isCsvFromProgramSetup) return
        prefs.edit()
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .putString(KEY_PROGRAM_ID, TimetableRegistry.CUSTOM_CSV_PROGRAM_ID)
            .apply()
        _uiState.update {
            it.copy(
                selectedProgramId = TimetableRegistry.CUSTOM_CSV_PROGRAM_ID,
                isOnboardingResolved = true,
                isOnboardingDone = true,
                isReopeningOnboarding = false,
                isYearBatchPickerOpen = false,
                isSettingsOpen = false,
                viewMode = CalendarViewMode.DAY,
                isCsvFromProgramSetup = false
            )
        }
    }

    // Export CSV
    fun exportAllEventsToCsv() {
        viewModelScope.launch {
            val events = allEvents.first()
            val csv = withContext(Dispatchers.Default) {
                csvExporter.exportToCsv(events)
            }
            _uiState.update {
                it.copy(
                    isExportDialogOpen = true,
                    exportedCsvContent = csv
                )
            }
        }
    }

    fun closeExportDialog() {
        _uiState.update { it.copy(isExportDialogOpen = false, exportedCsvContent = null) }
    }

    // Holiday Management
    fun openHolidayManager() {
        _uiState.update { it.copy(isHolidayManagerOpen = true) }
    }

    fun closeHolidayManager() {
        _uiState.update { it.copy(isHolidayManagerOpen = false) }
    }

    fun addHoliday(name: String, date: String, type: HolidayType, isRecurring: Boolean, notes: String?) {
        viewModelScope.launch {
            val holiday = AcademicHoliday(
                id = UUID.randomUUID().toString(),
                date = date.trim(),
                holidayName = name.trim(),
                holidayType = type,
                isRecurring = isRecurring,
                notes = notes?.trim()
            )
            holidayRepository.insertHoliday(holiday)
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Holiday '$name' added on $date")
        }
    }

    fun deleteHoliday(holidayId: String) {
        viewModelScope.launch {
            holidayRepository.deleteHolidayById(holidayId)
            WidgetScheduler.triggerRefreshAsync(getApplication())
            showNotice("Holiday removed")
        }
    }

    // Package Manager
    fun openPackageManager() {
        _uiState.update { it.copy(isPackageManagerOpen = true) }
    }

    fun closePackageManager() {
        _uiState.update { it.copy(isPackageManagerOpen = false) }
    }

    fun showNotice(msg: String, withUndo: Boolean = false) {
        _uiState.update {
            it.copy(
                userNotice = msg,
                userNoticeId = System.nanoTime(),
                userNoticeHasUndo = withUndo
            )
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(userNotice = null, userNoticeHasUndo = false) }
    }

    companion object {
        private const val KEY_SAMPLE_SEEDED = "sample_seeded"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_PROGRAM_ID = "program_id"
        private const val KEY_ROLL_NUMBER = "roll_number"
        private const val KEY_BATCH = "batch"
        private const val KEY_WEEK_LAYOUT = "week_layout"
        private const val KEY_NOTIFY_CLASSES = "notify_classes"
        private const val KEY_NOTIFY_PERSONAL = "notify_personal"
        private const val KEY_NOTIFY_DEADLINES = "notify_deadlines"
        private const val KEY_NOTIFY_ASSESSMENTS = "notify_assessments"
        private const val KEY_NOTIFY_LEAD_MINUTES = "notify_lead_minutes"
        private const val KEY_APPEARANCE_MODE = "appearance_mode"
        private const val KEY_LIGHT_THEME_ID = "light_theme_id"
        private const val KEY_DARK_THEME_ID = "dark_theme_id"
        private const val KEY_SHOW_SUBJECT_BANNERS = "show_subject_banners"
        private const val KEY_SHOW_MONTH_POSTINGS = "show_month_postings"
        private const val KEY_ENABLE_EVENT_EFFECTS = "enable_event_effects"
        private const val KEY_TELL_ME_ABOUT_NEW_VERSIONS = "tell_me_about_new_versions"
        private const val KEY_LATEST_AVAILABLE_VERSION = "latest_available_version"
        private const val KEY_LATEST_RELEASE_URL = "latest_release_url"
        private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
        private const val KEY_LAST_APP_RELEASE_CHECK_MILLIS = "last_app_release_check_millis"
        private const val KEY_ALERTS_ONBOARDING_SHOWN = "alerts_onboarding_shown"
        private const val KEY_ALERTS_RECOMMENDED_CARD_DISMISSED = "alerts_recommended_card_dismissed"
        private const val KEY_ALERTS_PERMISSION_DECLINED = "alerts_permission_declined"
        private const val KEY_ALERTS_QUIET_CARD_DISMISSED = "alerts_quiet_card_dismissed"
        private const val KEY_TIPS_SEEN = "tips_seen_v1"
        private const val KEY_SHOW_TIP_OF_THE_DAY = "show_tip_of_the_day"
        private const val KEY_TIP_OF_DAY_DISMISSED_DATE = "tip_of_day_dismissed_date"
        private const val KEY_WHATS_NEW_V9_SHOWN = "whats_new_v9_shown"
        private const val KEY_SETTINGS_EXPANDED_SECTIONS = "settings_expanded_sections"
    }
}

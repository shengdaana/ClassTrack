package io.github.introbird.classtrack.ui.schedule

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.ui.assignments.AddSubjectAssignmentSheet
import io.github.introbird.classtrack.ui.assignments.AssignmentCard
import io.github.introbird.classtrack.ui.assignments.AssignmentsScreen
import io.github.introbird.classtrack.ui.common.FloatingNavBar
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.common.MainNavTab
import io.github.introbird.classtrack.ui.holidays.HolidayManagementSheet
import io.github.introbird.classtrack.ui.onboarding.FirstSetupProgressScreen
import io.github.introbird.classtrack.ui.onboarding.OnboardingScreen
import io.github.introbird.classtrack.ui.schedule.components.AssessmentCard
import io.github.introbird.classtrack.ui.schedule.components.ClassDetailSheet
import io.github.introbird.classtrack.ui.schedule.components.EditScopeSheet
import io.github.introbird.classtrack.ui.schedule.components.SyllabusDialog
import io.github.introbird.classtrack.ui.settings.FeedChangePreviewSheet
import io.github.introbird.classtrack.ui.settings.FeedSetupGuideSheet
import io.github.introbird.classtrack.ui.settings.SettingsScreen
import io.github.introbird.classtrack.ui.settings.ThemesScreen
import io.github.introbird.classtrack.ui.settings.YearAndBatchPickerSheet
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

private fun CalendarViewMode.toPagerIndexOrNull(): Int? = when (this) {
    CalendarViewMode.DAY -> 0
    CalendarViewMode.ASSIGNMENTS -> 1
    CalendarViewMode.EVENTS -> 2
    CalendarViewMode.WEEK, CalendarViewMode.MONTH -> null
}

private fun pagerIndexToViewMode(index: Int): CalendarViewMode = when (index) {
    0 -> CalendarViewMode.DAY
    1 -> CalendarViewMode.ASSIGNMENTS
    else -> CalendarViewMode.EVENTS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allEvents by viewModel.allEvents.collectAsStateWithLifecycle()
    val overlayMetaByEventId by viewModel.overlayMetaByEventId.collectAsStateWithLifecycle()
    val allHolidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val packageTags by viewModel.packageTags.collectAsStateWithLifecycle()
    val dayEvents by viewModel.selectedDateEvents.collectAsStateWithLifecycle()
    val selectedClassForDetail by viewModel.selectedClassForDetail.collectAsStateWithLifecycle()
    val detailAssignments by viewModel.detailAssignments.collectAsStateWithLifecycle()
    val assignmentSubjects by viewModel.assignmentSubjects.collectAsStateWithLifecycle()
    val allAssignments by viewModel.allAssignments.collectAsStateWithLifecycle()
    val selectedSubjectDateGroups by viewModel.selectedSubjectDateGroups.collectAsStateWithLifecycle()
    val selectedAssignmentForDetail by viewModel.selectedAssignmentForDetail.collectAsStateWithLifecycle()
    val pendingAssignmentCounts by viewModel.pendingAssignmentCounts.collectAsStateWithLifecycle()
    val dueTodayAssignmentsCount by viewModel.dueTodayAssignmentsCount.collectAsStateWithLifecycle()
    val allPersonalReminders by viewModel.allPersonalReminders.collectAsStateWithLifecycle()
    val pinnedAnnouncements = remember(uiState.announcements) {
        uiState.announcements.filter { it.isPinned }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }

    LaunchedEffect(uiState.userNotice, uiState.userNoticeId) {
        val msg = uiState.userNotice ?: return@LaunchedEffect
        val hasUndo = uiState.userNoticeHasUndo
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (hasUndo) "Undo" else null,
            duration = if (hasUndo) SnackbarDuration.Long else SnackbarDuration.Short
        )
        viewModel.clearNotice()
        if (result == SnackbarResult.ActionPerformed && hasUndo) {
            viewModel.undoLastEventChange()
        }
    }

    val theme = LocalAppTheme.current
    val screenBackground = theme.screenBg
    val scrimBase = theme.navScrimBase

    if (!uiState.isOnboardingResolved) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(screenBackground)
        )
        return
    }

    if (!uiState.isOnboardingDone || uiState.isReopeningOnboarding) {
        val program = remember(uiState.selectedProgramId, uiState.availablePrograms) {
            TimetableRegistry.findProgram(uiState.selectedProgramId, uiState.availablePrograms)
        }
        OnboardingScreen(
            selectedProgramId = uiState.selectedProgramId,
            program = program,
            selectedBatch = uiState.selectedBuiltInBatch,
            rollNumberInput = uiState.rollNumberInput,
            initialManifestUrl = uiState.manifestUrl,
            isVerifyingManifest = uiState.isCheckingOnboardingManifest,
            manifestVerifyError = uiState.onboardingManifestError,
            onVerifyManifestUrl = { rawUrl, onPrograms, onBatch ->
                viewModel.verifyOnboardingManifestUrl(rawUrl, onPrograms, onBatch)
            },
            availablePrograms = uiState.availablePrograms,
            onSelectProgram = { viewModel.selectProgramId(it) },
            onRollNumberChange = { viewModel.onRollNumberChanged(it) },
            onSelectBatch = { viewModel.setSelectedBuiltInBatch(it) },
            onLoadTimetable = { viewModel.loadProgramTimetable() },
            onUseCustomCsv = { viewModel.openCsvImportDialog(fromProgramSetup = true) },
            onOpenSetupGuide = { viewModel.openSetupGuide() },
            onSkip = { viewModel.skipOnboarding() },
            allowBackDismiss = uiState.isOnboardingDone && uiState.isReopeningOnboarding,
            modifier = modifier
        )

        if (uiState.isCsvImportDialogOpen) {
            CsvImportDialog(
                isProcessing = uiState.isImportProcessing,
                stagedFiles = uiState.stagedOfflineFiles,
                batchFilter = uiState.offlineImportBatchFilter,
                onBatchFilterChange = { viewModel.setOfflineImportBatchFilter(it) },
                onAddStagedFiles = { viewModel.addStagedOfflineFiles(it) },
                onChangeFileType = { id, type -> viewModel.overrideStagedOfflineCsvType(id, type) },
                onRemoveStagedFile = { id -> viewModel.removeStagedOfflineCsvFile(id) },
                onConfirmBundleImport = { viewModel.confirmOfflineCsvBundleImport() },
                onOpenSetupGuide = { viewModel.openSetupGuide() },
                onDismiss = { viewModel.closeCsvImportDialog() },
                onImport = { content, tag -> viewModel.processCsvImport(content, tag) }
            )
        }
        if (uiState.isConflictResolutionOpen) {
            ConflictResolutionDialog(
                conflicts = uiState.detectedConflicts,
                totalEvents = uiState.pendingImportEvents.size,
                onSkipConflicts = { viewModel.resolveImportSkipConflicts() },
                onReplaceConflicts = { viewModel.resolveImportReplaceConflicts() },
                onForceAll = { viewModel.resolveImportForceAll() },
                onDismiss = { viewModel.closeConflictResolution() }
            )
        }
        if (uiState.isSetupGuideOpen) {
            FeedSetupGuideSheet(
                initialUrl = uiState.manifestUrl,
                isTesting = uiState.isTestingFeedLink,
                testReport = uiState.linkTestReport,
                onTestLink = { viewModel.testFeedLink(it) },
                onUseManifestUrl = { viewModel.useTestedManifestUrl(it) },
                onCopiedNotice = { viewModel.showNotice(it) },
                onDismiss = { viewModel.closeSetupGuide() }
            )
        }
        if (uiState.firstSetupState.isVisible) {
            FirstSetupProgressScreen(
                state = uiState.firstSetupState,
                onCancel = { viewModel.cancelFirstSetup() },
                onRetry = { viewModel.retryFirstSetup() },
                onReportCopied = { viewModel.showNotice("Diagnostic report copied") },
                modifier = modifier
            )
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = uiState.viewMode.toPagerIndexOrNull() ?: 0,
        pageCount = { 3 }
    )
    val latestViewMode by rememberUpdatedState(uiState.viewMode)
    var previousViewMode by remember { mutableStateOf(uiState.viewMode) }

    // Sync ViewModel viewMode -> HorizontalPager (e.g. bottom nav tap, notification, chip jump)
    LaunchedEffect(uiState.viewMode, animationsEnabled) {
        val targetPage = uiState.viewMode.toPagerIndexOrNull()
        val cameFromNonPager = previousViewMode.toPagerIndexOrNull() == null
        previousViewMode = uiState.viewMode
        if (targetPage != null && pagerState.currentPage != targetPage) {
            if (animationsEnabled && !cameFromNonPager) {
                pagerState.animateScrollToPage(targetPage, animationSpec = tween(220))
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // Sync user swipe in HorizontalPager -> ViewModel viewMode
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .collect { settled ->
                val vmMode = latestViewMode
                if (vmMode.toPagerIndexOrNull() != null) {
                    val settledMode = pagerIndexToViewMode(settled)
                    if (settledMode != vmMode) {
                        viewModel.setViewMode(settledMode)
                    }
                }
            }
    }

    BackHandler(
        enabled = uiState.viewMode != CalendarViewMode.DAY &&
            !(uiState.viewMode == CalendarViewMode.ASSIGNMENTS && uiState.selectedAssignmentSubjectKey != null) &&
            !uiState.isSettingsOpen &&
            !uiState.isThemesScreenOpen
    ) {
        viewModel.setViewMode(CalendarViewMode.DAY)
    }

    val textSecondary = theme.textSecondary
    val isPagerMode = uiState.viewMode.toPagerIndexOrNull() != null
    val activeNavMode = if (isPagerMode) {
        pagerIndexToViewMode(pagerState.targetPage)
    } else {
        uiState.viewMode
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = screenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = theme.snackbarContainerColor,
                    contentColor = theme.snackbarContentColor,
                    actionColor = theme.snackbarActionColor
                )
            }
        },
        bottomBar = {
            if (!uiState.isSettingsOpen && !uiState.isThemesScreenOpen) {
                // Gradient scrim behind FloatingNavBar so scrolled cards fade cleanly behind pill & "+" gaps
                val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp + navBarBottomPadding)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.22f to scrimBase.copy(alpha = 0.65f),
                                    0.45f to scrimBase,
                                    1.0f to scrimBase
                                )
                            )
                    )

                    val currentNavTab = when (activeNavMode) {
                        CalendarViewMode.EVENTS -> MainNavTab.PLANNER
                        CalendarViewMode.ASSIGNMENTS -> MainNavTab.ASSIGNMENTS
                        else -> MainNavTab.SCHEDULE
                    }
                    val showAddButton = when (activeNavMode) {
                        CalendarViewMode.ASSIGNMENTS -> uiState.selectedAssignmentSubjectKey != null
                        CalendarViewMode.EVENTS -> uiState.plannerTabMode != PlannerTabMode.ANNOUNCEMENTS
                        else -> true
                    }

                    FloatingNavBar(
                        selectedTab = currentNavTab,
                        showAddButton = showAddButton,
                        plannerBadgeCount = uiState.unreadAnnouncementCount,
                        animationsEnabled = animationsEnabled,
                        onTabSelected = { tab ->
                            when (tab) {
                                MainNavTab.SCHEDULE -> {
                                    if (uiState.viewMode == CalendarViewMode.EVENTS || uiState.viewMode == CalendarViewMode.ASSIGNMENTS) {
                                        viewModel.setViewMode(CalendarViewMode.DAY)
                                    }
                                }
                                MainNavTab.ASSIGNMENTS -> viewModel.setViewMode(CalendarViewMode.ASSIGNMENTS)
                                MainNavTab.PLANNER -> viewModel.setViewMode(CalendarViewMode.EVENTS)
                            }
                        },
                        onAddClick = {
                            when (uiState.viewMode) {
                                CalendarViewMode.EVENTS -> {
                                    if (uiState.plannerTabMode == PlannerTabMode.ASSESSMENTS) {
                                        viewModel.openAddAssessmentEvent()
                                    } else {
                                        viewModel.openAddPersonalEvent()
                                    }
                                }
                                CalendarViewMode.ASSIGNMENTS -> viewModel.openAddSubjectAssignment()
                                else -> viewModel.openAddEvent()
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBackground)
                .padding(bottom = if (uiState.isSettingsOpen || uiState.isThemesScreenOpen) innerPadding.calculateBottomPadding() else 0.dp)
        ) {
            if (uiState.isThemesScreenOpen) {
                ThemesScreen(
                    appearanceMode = uiState.appearanceMode,
                    selectedLightTheme = uiState.lightThemeId,
                    selectedDarkTheme = uiState.darkThemeId,
                    onSelectAppearanceMode = { viewModel.setAppearanceMode(it) },
                    onSelectLightTheme = { viewModel.setLightTheme(it) },
                    onSelectDarkTheme = { viewModel.setDarkTheme(it) },
                    onNavigateBack = { viewModel.closeThemesScreen() },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (uiState.isSettingsOpen) {
                SettingsScreen(
                    viewModel = viewModel,
                    onNavigateBack = { viewModel.closeSettings() },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (uiState.viewMode == CalendarViewMode.WEEK) {
                WeekScheduleView(
                    selectedDate = uiState.selectedDate,
                    allEvents = allEvents,
                    holidays = allHolidays,
                    weekLayoutMode = uiState.weekLayoutMode,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    selectedEventTypeFilter = uiState.selectedEventTypeFilter,
                    onSelectEventTypeFilter = { viewModel.setEventTypeFilter(it) },
                    showCancelledEvents = uiState.showCancelledEvents,
                    onSelectDate = { date -> viewModel.setDate(date) },
                    onPreviousWeek = { viewModel.changeWeek(-1) },
                    onNextWeek = { viewModel.changeWeek(1) },
                    onSwipeWeek = { offset -> viewModel.changeWeek(offset.toLong()) },
                    onGoToToday = { viewModel.goToToday() },
                    onSetWeekLayoutMode = { mode -> viewModel.setWeekLayoutMode(mode) },
                    onSwitchViewMode = { viewModel.setViewMode(it) },
                    onClassClick = { event -> viewModel.openClassDetail(event) },
                    onOpenSettings = { viewModel.openSettings() },
                    showScheduledOnNoClassDays = uiState.showScheduledOnNoClassDays,
                    onToggleShowScheduledOnNoClass = { viewModel.toggleShowScheduledOnNoClassDays() },
                    overlayMetaByEventId = overlayMetaByEventId,
                    onEditEvent = { event -> viewModel.openEditEvent(event) },
                    onToggleCancelEvent = { event -> viewModel.toggleSoftCancelEvent(event) },
                    onDeleteEvent = { event -> viewModel.deleteEvent(event) },
                    isRefreshing = uiState.isPullRefreshing,
                    onRefresh = { viewModel.refreshFromPull() }
                )
            } else if (uiState.viewMode == CalendarViewMode.MONTH) {
                MonthCalendarView(
                    selectedDate = uiState.selectedDate,
                    allEvents = allEvents,
                    holidays = allHolidays,
                    showCancelledEvents = uiState.showCancelledEvents,
                    selectedEventTypeFilter = uiState.selectedEventTypeFilter,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    onSelectEventTypeFilter = { viewModel.setEventTypeFilter(it) },
                    onSelectDate = { date -> viewModel.setDate(date) },
                    onPreviousMonth = { viewModel.changeMonth(-1) },
                    onNextMonth = { viewModel.changeMonth(1) },
                    onGoToToday = { viewModel.goToToday() },
                    onSwitchViewMode = { viewModel.setViewMode(it) },
                    onClassClick = { event -> viewModel.openClassDetail(event) },
                    onOpenSettings = { viewModel.openSettings() },
                    pendingAssignmentCounts = pendingAssignmentCounts,
                    allAssignments = allAssignments,
                    assignmentPostedByMap = uiState.assignmentPostedByMap,
                    onToggleAssignmentDone = { item -> viewModel.toggleAssignmentDone(item) },
                    onAssignmentClick = { item -> viewModel.openAssignmentDetail(item) },
                    showScheduledOnNoClassDays = uiState.showScheduledOnNoClassDays,
                    onToggleShowScheduledOnNoClass = { viewModel.toggleShowScheduledOnNoClassDays() },
                    onEditEvent = { event -> viewModel.openEditEvent(event) },
                    onToggleCancelEvent = { event -> viewModel.toggleSoftCancelEvent(event) },
                    onDeleteEvent = { event -> viewModel.deleteEvent(event) },
                    isRefreshing = uiState.isPullRefreshing,
                    onRefresh = { viewModel.refreshFromPull() }
                )
            } else {
                val allowPagerSwipe = !(pagerState.currentPage == 1 && uiState.selectedAssignmentSubjectKey != null)
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = allowPagerSwipe,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("main_horizontal_pager")
                ) { page ->
                    when (page) {
                        0 -> {
                            DayAgendaView(
                                selectedDate = uiState.selectedDate,
                                events = dayEvents,
                                allEvents = allEvents,
                                holidays = allHolidays,
                                searchQuery = uiState.searchQuery,
                                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                selectedEventTypeFilter = uiState.selectedEventTypeFilter,
                                onSelectEventTypeFilter = { viewModel.setEventTypeFilter(it) },
                                onSelectDate = { viewModel.setDate(it) },
                                onSwipeWeek = { viewModel.changeWeek(it.toLong()) },
                                onSwitchViewMode = { viewModel.setViewMode(it) },
                                onClassClick = { event -> viewModel.openClassDetail(event) },
                                onOpenSettings = { viewModel.openSettings() },
                                pendingAssignmentCounts = pendingAssignmentCounts,
                                overlayMetaByEventId = overlayMetaByEventId,
                                pinnedAnnouncements = pinnedAnnouncements,
                                dueTodayAssignmentsCount = dueTodayAssignmentsCount,
                                onOpenPinnedAnnouncements = { viewModel.openPinnedAnnouncements() },
                                onOpenDueTodayAssignments = { viewModel.openDueTodayAssignments() },
                                showScheduledOnNoClassDays = uiState.showScheduledOnNoClassDays,
                                onToggleShowScheduledOnNoClass = { viewModel.toggleShowScheduledOnNoClassDays() },
                                onEditEvent = { event -> viewModel.openEditEvent(event) },
                                onToggleCancelEvent = { event -> viewModel.toggleSoftCancelEvent(event) },
                                onDeleteEvent = { event -> viewModel.deleteEvent(event) },
                                isRefreshing = uiState.isPullRefreshing,
                                onRefresh = { viewModel.refreshFromPull() },
                                enableEventEffects = uiState.enableEventEffects,
                                onViewSyllabus = { event -> viewModel.openSyllabusDialog(event) },
                                isCurrentTab = activeNavMode == CalendarViewMode.DAY
                            )
                        }
                        1 -> {
                            val clearableDoneCount = remember(allAssignments, uiState.selectedAssignmentSubjectKey) {
                                val key = uiState.selectedAssignmentSubjectKey ?: return@remember 0
                                allAssignments.count {
                                    it.subjectKey == key && it.isDone && !AssignmentFeedParser.isFeedAssignment(it)
                                }
                            }
                            AssignmentsScreen(
                                subjects = assignmentSubjects,
                                selectedSubjectKey = uiState.selectedAssignmentSubjectKey,
                                selectedSubjectName = uiState.selectedAssignmentSubjectName,
                                selectedFilter = uiState.assignmentFilter,
                                dateGroups = selectedSubjectDateGroups,
                                onSelectSubject = { summary ->
                                    viewModel.openAssignmentSubject(summary.subjectKey, summary.displaySubject)
                                },
                                onBackFromSubject = { viewModel.closeAssignmentSubject() },
                                onSelectFilter = { filter -> viewModel.setAssignmentFilter(filter) },
                                onToggleDone = { item -> viewModel.toggleAssignmentDone(item) },
                                onAssignmentClick = { item -> viewModel.openAssignmentDetail(item) },
                                onClearDoneForSubject = { key -> viewModel.clearDoneAssignmentsForSubject(key) },
                                assignmentPostedByMap = uiState.assignmentPostedByMap,
                                clearableDoneCount = clearableDoneCount,
                                isRefreshing = uiState.isPullRefreshing,
                                onRefresh = { viewModel.refreshFromPull() },
                                onOpenSettings = { viewModel.openSettings() },
                                isCurrentTab = activeNavMode == CalendarViewMode.ASSIGNMENTS
                            )
                        }
                        else -> {
                            PlannerView(
                                events = allEvents,
                                announcements = uiState.announcements,
                                readAnnouncementIds = uiState.readAnnouncementIds,
                                unreadAnnouncementCount = uiState.unreadAnnouncementCount,
                                onMarkAnnouncementRead = { id -> viewModel.markAnnouncementRead(id) },
                                onShowNotice = { msg -> viewModel.showNotice(msg) },
                                plannerMode = uiState.plannerTabMode,
                                onSelectPlannerMode = { viewModel.setPlannerTabMode(it) },
                                selectedDate = uiState.selectedDate,
                                searchQuery = uiState.searchQuery,
                                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                showCancelledEvents = uiState.showCancelledEvents,
                                onClassClick = { event -> viewModel.openClassDetail(event) },
                                onSelectDate = { date -> viewModel.setDate(date) },
                                onSwitchViewMode = { viewModel.setViewMode(it) },
                                onOpenSettings = { viewModel.openSettings() },
                                onEditEvent = { event -> viewModel.openEditEvent(event) },
                                onToggleCancelEvent = { event -> viewModel.toggleSoftCancelEvent(event) },
                                onDeleteEvent = { event -> viewModel.deleteEvent(event) },
                                isRefreshing = uiState.isPullRefreshing,
                                onRefresh = { viewModel.refreshFromPull() },
                                personalReminders = allPersonalReminders,
                                onViewSyllabus = { event -> viewModel.openSyllabusDialog(event) },
                                onReminderClick = { reminder -> viewModel.openEditPersonalReminder(reminder) },
                                onToggleReminderDone = { reminder -> viewModel.togglePersonalReminderDone(reminder) },
                                onDeleteReminder = { reminder -> viewModel.deletePersonalReminder(reminder) },
                                isCurrentTab = activeNavMode == CalendarViewMode.EVENTS
                            )
                        }
                    }
                }
            }
        }
    }

    // Class or Assessment Detail BottomSheet
    selectedClassForDetail?.let { detailEvent ->
        if (detailEvent.eventType == EventType.EXAM || FaTopicCodec.isFaEvent(detailEvent)) {
            AssessmentCard(
                event = detailEvent,
                isReminderEnabled = detailEvent.id !in uiState.mutedAssessmentIds,
                isMasterAssessmentsEnabled = uiState.notifyAssessments,
                onToggleReminder = { enabled ->
                    viewModel.setAssessmentReminderEnabled(detailEvent.id, enabled)
                },
                onDismiss = { viewModel.closeClassDetail() },
                onOpenNotificationSettings = { viewModel.openSettingsToSection("notifications") }
            )
        } else {
            val isSyntheticOverlay = CompositeScheduleEngine.isOverlayEvent(detailEvent)
            ClassDetailSheet(
                event = detailEvent,
                assignments = detailAssignments,
                onDismiss = { viewModel.closeClassDetail() },
                onEditClick = if (isSyntheticOverlay) null else { ev -> viewModel.openEditFromClassDetail(ev) },
                onAddAssignment = { text ->
                    viewModel.addAssignment(
                        subject = detailEvent.subject,
                        date = detailEvent.date,
                        text = text,
                        teacher = detailEvent.faculty
                    )
                },
                onToggleAssignment = { item -> viewModel.toggleAssignmentDone(item) },
                onDeleteAssignment = { item -> viewModel.deleteAssignment(item) },
                overlayMeta = overlayMetaByEventId[detailEvent.id],
                onAssignmentClick = { item -> viewModel.openAssignmentDetail(item) }
            )
        }
    }

    // Assignment Floating Card (Assignments tab, Month given/due today, Widget taps)
    selectedAssignmentForDetail?.let { assignment ->
        AssignmentCard(
            assignment = assignment,
            postedBy = uiState.assignmentPostedByMap[assignment.id],
            onDismiss = { viewModel.closeAssignmentDetail() },
            onSave = { text, teacher, deadline, isDone, attachments ->
                viewModel.updateAssignmentDetails(
                    item = assignment,
                    text = text,
                    teacher = teacher,
                    deadline = deadline,
                    isDone = isDone,
                    attachments = attachments
                )
            },
            onToggleDone = { viewModel.toggleAssignmentDone(assignment) },
            onDelete = { viewModel.deleteAssignment(assignment) },
            onGoToClassDay = { dateIso -> viewModel.goToClassDay(dateIso) },
            onShowNotice = { msg -> viewModel.showNotice(msg) }
        )
    }

    // Add Assignment BottomSheet from Subject screen "+"
    if (uiState.isAddSubjectAssignmentOpen && uiState.selectedAssignmentSubjectKey != null) {
        val subjectTitle = uiState.selectedAssignmentSubjectName
            ?: assignmentSubjects.find { it.subjectKey == uiState.selectedAssignmentSubjectKey }?.displaySubject
            ?: uiState.selectedAssignmentSubjectKey!!
        AddSubjectAssignmentSheet(
            subjectName = subjectTitle,
            onDismiss = { viewModel.closeAddSubjectAssignment() },
            onAdd = { text, dateIso, teacher, deadline ->
                viewModel.addAssignment(
                    subject = subjectTitle,
                    date = dateIso,
                    text = text,
                    teacher = teacher,
                    deadline = deadline
                )
            }
        )
    }

    // Add / Edit Event BottomSheet
    if (uiState.isAddEditSheetOpen) {
        AddEditEventSheet(
            initialDate = uiState.selectedDate,
            event = uiState.editingEvent,
            holidays = allHolidays,
            allEvents = allEvents,
            defaultEventType = uiState.initialEventTypeForAdd,
            initialStartTime = uiState.initialStartTimeForAdd,
            onDismiss = { viewModel.closeAddEditSheet() },
            onSave = { toSave, force -> viewModel.saveEvent(toSave, force) },
            onToggleCancel = { viewModel.toggleSoftCancelEvent(it) },
            onDelete = { viewModel.deleteEvent(it) }
        )
    }

    // Syllabus Quick Dialog (when tapping "View syllabus" on exam cards)
    uiState.syllabusDialogEvent?.let { syllabusEvent ->
        SyllabusDialog(
            event = syllabusEvent,
            onDismiss = { viewModel.closeSyllabusDialog() }
        )
    }

    // Add / Edit Personal Reminder Sheet
    if (uiState.isPersonalReminderSheetOpen) {
        AddEditPersonalReminderSheet(
            initialDate = uiState.selectedDate,
            reminder = uiState.editingPersonalReminder,
            onDismiss = { viewModel.closePersonalReminderSheet() },
            onSave = { toSave -> viewModel.savePersonalReminder(toSave) },
            onDelete = { toDelete -> viewModel.deletePersonalReminder(toDelete) }
        )
    }

    // Scope Picker BottomSheet for recurring series edits / cancel / restore / delete
    uiState.pendingScopeRequest?.let { scopeReq ->
        EditScopeSheet(
            actionType = scopeReq.actionType,
            onlyThisCount = scopeReq.onlyThisCount,
            thisAndFollowingCount = scopeReq.thisAndFollowingCount,
            allInSeriesCount = scopeReq.allInSeriesCount,
            dateChanged = scopeReq.dateChanged,
            onSelectScope = { scope -> viewModel.selectScope(scope) },
            onDismiss = { viewModel.dismissScopePicker() }
        )
    }

    // Scoped Delete Confirmation Dialog
    uiState.pendingScopedDelete?.let { pendingDelete ->
        val count = pendingDelete.eventsToDelete.size
        val unit = if (count == 1) "class" else "classes"
        HyperDialog(
            title = "Delete $count $unit?",
            onDismissRequest = { viewModel.dismissScopedDelete() },
            confirmLabel = "Delete",
            onConfirm = { viewModel.confirmScopedDelete() },
            isDestructive = true,
            confirmTestTag = "dialog_confirm_scoped_delete_button",
            dismissTestTag = "dialog_cancel_scoped_delete_button"
        ) {
            Text(
                text = "This will delete $count $unit from your schedule. You can undo this right after.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }

    // CSV Import Dialog
    if (uiState.isCsvImportDialogOpen) {
        CsvImportDialog(
            isProcessing = uiState.isImportProcessing,
            stagedFiles = uiState.stagedOfflineFiles,
            batchFilter = uiState.offlineImportBatchFilter,
            onBatchFilterChange = { viewModel.setOfflineImportBatchFilter(it) },
            onAddStagedFiles = { viewModel.addStagedOfflineFiles(it) },
            onChangeFileType = { id, type -> viewModel.overrideStagedOfflineCsvType(id, type) },
            onRemoveStagedFile = { id -> viewModel.removeStagedOfflineCsvFile(id) },
            onConfirmBundleImport = { viewModel.confirmOfflineCsvBundleImport() },
            onOpenSetupGuide = { viewModel.openSetupGuide() },
            onDismiss = { viewModel.closeCsvImportDialog() },
            onImport = { content, tag -> viewModel.processCsvImport(content, tag) }
        )
    }

    // Conflict Resolution Dialog
    if (uiState.isConflictResolutionOpen) {
        ConflictResolutionDialog(
            conflicts = uiState.detectedConflicts,
            totalEvents = uiState.pendingImportEvents.size,
            onSkipConflicts = { viewModel.resolveImportSkipConflicts() },
            onReplaceConflicts = { viewModel.resolveImportReplaceConflicts() },
            onForceAll = { viewModel.resolveImportForceAll() },
            onDismiss = { viewModel.closeConflictResolution() }
        )
    }

    // Export CSV Dialog
    if (uiState.isExportDialogOpen && uiState.exportedCsvContent != null) {
        CsvExportDialog(
            csvContent = uiState.exportedCsvContent!!,
            onDismiss = { viewModel.closeExportDialog() }
        )
    }

    // Holiday Management Sheet
    if (uiState.isHolidayManagerOpen) {
        HolidayManagementSheet(
            holidays = allHolidays,
            onAddHoliday = { name, date, type, recurring, notes ->
                viewModel.addHoliday(name, date, type, recurring, notes)
            },
            onDeleteHoliday = { id -> viewModel.deleteHoliday(id) },
            onDismiss = { viewModel.closeHolidayManager() }
        )
    }

    // Package Management Dialog
    if (uiState.isPackageManagerOpen) {
        PackageManagerDialog(
            packages = packageTags,
            onDeletePackage = { tag -> viewModel.deletePackage(tag) },
            onDismiss = { viewModel.closePackageManager() }
        )
    }

    // Settings Year / Batch / CSV Picker Sheet
    if (uiState.isYearBatchPickerOpen) {
        YearAndBatchPickerSheet(
            currentProgramId = uiState.selectedProgramId,
            selectedBatch = uiState.selectedBuiltInBatch,
            rollNumberInput = uiState.rollNumberInput,
            hasExistingEvents = allEvents.isNotEmpty(),
            availablePrograms = uiState.availablePrograms,
            onRollNumberChange = { viewModel.onRollNumberChanged(it) },
            onSelectBatch = { viewModel.setSelectedBuiltInBatch(it) },
            onConfirmLoadProgram = { progId, batchCode ->
                viewModel.loadProgramTimetable(batch = batchCode, programId = progId)
            },
            onUseOwnCsv = { viewModel.openCsvImportDialog(fromProgramSetup = true) },
            onOpenSetupGuide = { viewModel.openSetupGuide() },
            onDismiss = { viewModel.closeYearBatchPicker() }
        )
    }

    // Setup Guide & Live Link Tester Sheet
    if (uiState.isSetupGuideOpen) {
        FeedSetupGuideSheet(
            initialUrl = if (FeedConfig.isManifestConfigured(uiState.manifestUrl)) uiState.manifestUrl else "",
            isTesting = uiState.isTestingFeedLink,
            testReport = uiState.linkTestReport,
            onTestLink = { viewModel.testFeedLink(it) },
            onUseManifestUrl = { viewModel.useTestedManifestUrl(it) },
            onCopiedNotice = { viewModel.showNotice(it) },
            onDismiss = { viewModel.closeSetupGuide() }
        )
    }

    // Feed Update Preview Sheet
    uiState.pendingFeedProposal?.let { proposal ->
        FeedChangePreviewSheet(
            proposal = proposal,
            onConfirmUpdate = { viewModel.confirmPendingFeedUpdate() },
            onDismiss = { viewModel.dismissPendingFeedUpdate() }
        )
    }
}

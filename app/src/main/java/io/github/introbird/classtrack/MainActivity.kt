package io.github.introbird.classtrack

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadManager
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.notifications.ClassTrackAlarmReceiver
import io.github.introbird.classtrack.ui.schedule.ScheduleScreen
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme

class MainActivity : ComponentActivity() {

    private var pendingTargetDateIso by mutableStateOf<String?>(null)
    private var pendingTargetPlannerTab by mutableStateOf<String?>(null)
    private var pendingTargetNavTab by mutableStateOf<String?>(null)
    private var pendingTargetAssignmentId by mutableStateOf<String?>(null)
    private var pendingTargetAnnouncementId by mutableStateOf<String?>(null)
    private var pendingTargetEventId by mutableStateOf<String?>(null)
    private var pendingSetupLinkUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureDeepLinkExtras(intent)
        AttachmentDownloadManager.cleanupPartialFilesAndRefresh(applicationContext)

        setContent {
            val scheduleViewModel: ScheduleViewModel = viewModel()
            val uiState by scheduleViewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            val systemDark = isSystemInDarkTheme()
            val lifecycleOwner = LocalLifecycleOwner.current
            androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_START) {
                        scheduleViewModel.checkFeedsOnForegroundIfStale()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }
            val activeTheme = remember(
                uiState.appearanceMode,
                uiState.lightThemeId,
                uiState.darkThemeId,
                systemDark
            ) {
                AppThemes.resolveActiveTheme(
                    appearanceMode = uiState.appearanceMode,
                    lightThemeId = uiState.lightThemeId,
                    darkThemeId = uiState.darkThemeId,
                    isSystemDark = systemDark
                )
            }
            val use24Hour = TimeFormatHelper.resolveUse24Hour(context, uiState.timeDisplayFormat)

            ClassTrackTheme(
                themeSpec = activeTheme,
                use24HourFormat = use24Hour,
                agendaStyle = uiState.agendaStyle,
                showSubjectBanners = uiState.showSubjectBanners
            ) {
                val targetDate = pendingTargetDateIso
                LaunchedEffect(targetDate) {
                    if (targetDate != null) {
                        scheduleViewModel.openDateFromNotification(targetDate)
                        pendingTargetDateIso = null
                    }
                }

                val targetPlannerTab = pendingTargetPlannerTab
                val targetAnnouncementId = pendingTargetAnnouncementId
                val targetEventId = pendingTargetEventId
                LaunchedEffect(targetPlannerTab, targetAnnouncementId, targetEventId) {
                    when {
                        targetPlannerTab == ClassTrackAlarmReceiver.PLANNER_TAB_ANNOUNCEMENTS ||
                            targetAnnouncementId != null -> {
                            scheduleViewModel.openPlannerAnnouncementsFromNotification(targetAnnouncementId)
                            pendingTargetPlannerTab = null
                            pendingTargetAnnouncementId = null
                        }
                        targetPlannerTab == ClassTrackAlarmReceiver.PLANNER_TAB_ASSESSMENTS ||
                            targetEventId != null -> {
                            scheduleViewModel.openPlannerAssessmentsFromWidget(targetEventId)
                            pendingTargetPlannerTab = null
                            pendingTargetEventId = null
                        }
                    }
                }

                val targetNavTab = pendingTargetNavTab
                val targetAssignmentId = pendingTargetAssignmentId
                LaunchedEffect(targetNavTab, targetAssignmentId) {
                    if (targetNavTab == ClassTrackAlarmReceiver.NAV_TAB_ASSIGNMENTS || targetAssignmentId != null) {
                        scheduleViewModel.openAssignmentsFromWidget(targetAssignmentId)
                        pendingTargetNavTab = null
                        pendingTargetAssignmentId = null
                    }
                }

                val incomingSetupUri = pendingSetupLinkUri
                LaunchedEffect(incomingSetupUri) {
                    if (incomingSetupUri != null) {
                        scheduleViewModel.handleIncomingSetupLink(incomingSetupUri)
                        pendingSetupLinkUri = null
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = activeTheme.screenBg
                ) {
                    ScheduleScreen(viewModel = scheduleViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureDeepLinkExtras(intent)
    }

    private fun captureDeepLinkExtras(intent: Intent?) {
        extractNotificationTargetDate(intent)?.let { pendingTargetDateIso = it }
        extractNotificationPlannerTab(intent)?.let { pendingTargetPlannerTab = it }
        extractTargetNavTab(intent)?.let { pendingTargetNavTab = it }
        extractTargetAssignmentId(intent)?.let { pendingTargetAssignmentId = it }
        extractTargetAnnouncementId(intent)?.let { pendingTargetAnnouncementId = it }
        extractTargetEventId(intent)?.let { pendingTargetEventId = it }
        intent?.dataString?.trim()?.takeIf { it.startsWith("classtrack://", ignoreCase = true) }?.let {
            pendingSetupLinkUri = it
        }
    }

    private fun extractNotificationTargetDate(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_DATE)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractNotificationPlannerTab(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_PLANNER_TAB)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractTargetNavTab(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_NAV_TAB)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractTargetAssignmentId(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_ASSIGNMENT_ID)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractTargetAnnouncementId(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_ANNOUNCEMENT_ID)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractTargetEventId(intent: Intent?): String? {
        return intent?.getStringExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_EVENT_ID)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }
}

package io.github.introbird.classtrack.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.introbird.classtrack.BuildConfig
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadManager
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassifier
import io.github.introbird.classtrack.domain.feed.BatteryOptimizationHelper
import io.github.introbird.classtrack.domain.feed.FeedCheckFrequency
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.timetable.EmptyTimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimeDisplayFormat
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.notifications.ReminderScheduler
import io.github.introbird.classtrack.ui.common.ExternalLinkOpener
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.common.HyperPillChips
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.common.HyperSettingRow
import io.github.introbird.classtrack.ui.schedule.ScheduleViewModel
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: ScheduleViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val use24Hour = LocalUse24HourFormat.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allHolidays by viewModel.allHolidays.collectAsStateWithLifecycle()
    val downloadStats by AttachmentDownloadManager.storageStats.collectAsStateWithLifecycle()
    var showClearConfirmation by remember { mutableStateOf(false) }
    var showDeleteDownloadsConfirmation by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AttachmentDownloadManager.refreshStorageStats(context)
    }
    var showManifestUrlDialog by remember { mutableStateOf(false) }
    var showLastCheckReportDialog by remember { mutableStateOf(false) }
    var showResetFeedsConfirmation by remember { mutableStateOf(false) }
    var showTimeFormatDialog by remember { mutableStateOf(false) }
    var showOpenSourceLicences by remember { mutableStateOf(false) }
    var isIgnoringBattery by remember {
        mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBattery = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var manifestUrlDraft by remember(uiState.manifestUrl) {
        mutableStateOf(if (FeedConfig.isManifestConfigured(uiState.manifestUrl)) uiState.manifestUrl else "")
    }
    var pendingNotificationToggle by remember { mutableStateOf<String?>(null) }
    var showNotificationRationale by remember { mutableStateOf(false) }

    val applyToggle: (String, Boolean) -> Unit = { toggleType, enabled ->
        when (toggleType) {
            "classes" -> viewModel.setNotifyClasses(enabled)
            "personal" -> viewModel.setNotifyPersonal(enabled)
            "deadlines" -> viewModel.setNotifyDeadlines(enabled)
            "assessments" -> viewModel.setNotifyAssessments(enabled)
            "announcements" -> viewModel.setNotifyAnnouncements(enabled)
            "schedule_changes" -> viewModel.setNotifyScheduleChanges(enabled)
            "recommended" -> if (enabled) viewModel.applyRecommendedAlertDefaults()
            "test" -> if (enabled) {
                val posted = ReminderScheduler.sendSampleNextClassNotification(context)
                viewModel.showNotice(
                    if (posted) "Sample Next-class alert posted." else "Allow notifications to preview alerts."
                )
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingNotificationToggle
        pendingNotificationToggle = null
        viewModel.recordAlertsPermissionResult(granted)
        if (granted && pending != null) {
            applyToggle(pending, true)
        } else {
            if (pending != null && pending != "test" && pending != "recommended") {
                applyToggle(pending, false)
            }
            viewModel.showNotice("Notification permission denied. Enable notifications in Android Settings to get alerts.")
        }
    }

    val handleNotificationSwitch: (String, Boolean) -> Unit = { toggleType, enabled ->
        if (!enabled) {
            applyToggle(toggleType, false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingNotificationToggle = toggleType
            showNotificationRationale = true
        } else {
            applyToggle(toggleType, true)
        }
    }

    BackHandler(onBack = onNavigateBack)

    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val dividerColor = if (theme.isDark) theme.surfaceVariantBg.copy(alpha = 0.7f) else theme.surfaceVariantBg

    val leadOptions = remember { listOf(5, 10, 15, 30) }
    val selectedProgram = remember(uiState.selectedProgramId, uiState.availablePrograms) {
        TimetableRegistry.findProgram(uiState.selectedProgramId, uiState.availablePrograms)
    }

    val expandedSections = uiState.expandedSettingsSections
    val listState = rememberLazyListState()
    val scrollTarget = uiState.settingsScrollTarget
    LaunchedEffect(scrollTarget) {
        if (scrollTarget != null) {
            val targetKey = when (scrollTarget) {
                "updates" -> "section_timetable_updates"
                else -> "section_$scrollTarget"
            }
            val targetIndex = listState.layoutInfo.totalItemsCount.takeIf { it > 0 }?.let {
                // Find dynamically after layout or via known key mapping
                val keysOrder = listOf(
                    "section_appearance",
                    "section_notifications",
                    "section_my_timetable",
                    "section_timetable_updates",
                    "section_advanced",
                    "section_about"
                )
                keysOrder.indexOf(targetKey).takeIf { idx -> idx >= 0 }
            } ?: listOf(
                "section_appearance",
                "section_notifications",
                "section_my_timetable",
                "section_timetable_updates",
                "section_advanced",
                "section_about"
            ).indexOf(targetKey)
            if (targetIndex >= 0) {
                if (uiState.enableEventEffects) {
                    listState.animateScrollToItem(targetIndex)
                } else {
                    listState.scrollToItem(targetIndex)
                }
            }
            viewModel.clearSettingsScrollTarget()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_screen")
        ) {
        // Settings Screen Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(controlBg)
                    .clickable { onNavigateBack() }
                    .testTag("settings_back_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = "Settings",
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                    color = textPrimary,
                    modifier = Modifier.testTag("settings_title")
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Appearance (with 4 inline tappable theme previews)
            item(key = "section_appearance") {
                HyperSectionCard(
                    sectionTitle = "Appearance",
                    collapsible = true,
                    expanded = expandedSections.contains("appearance"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("appearance") },
                    headerSummary = "${theme.id.displayName} · ${uiState.agendaStyle.label} · ${uiState.timeDisplayFormat.label}",
                    headerIcon = Icons.Default.Palette,
                    headerIconTint = theme.seminarAccent,
                    headerTestTag = "header_section_appearance"
                ) {
                    InlineThemePreviewGrid(
                        activeThemeId = theme.id,
                        onSelectTheme = { picked ->
                            if (picked.isDark) {
                                viewModel.setDarkTheme(picked)
                                viewModel.setAppearanceMode(io.github.introbird.classtrack.ui.theme.AppearanceMode.DARK)
                            } else {
                                viewModel.setLightTheme(picked)
                                viewModel.setAppearanceMode(io.github.introbird.classtrack.ui.theme.AppearanceMode.LIGHT)
                            }
                        }
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Palette,
                        iconTint = theme.seminarAccent,
                        title = "Theme",
                        subtitle = "${theme.id.displayName} · ${uiState.appearanceMode.label} · ${stringResource(R.string.settings_theme_more_options)}",
                        showChevron = true,
                        onClick = { viewModel.openThemesScreen() },
                        modifier = Modifier.testTag("row_settings_themes")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.AccessTime,
                        iconTint = theme.lectureAccent,
                        title = "Time format",
                        subtitle = uiState.timeDisplayFormat.label,
                        showChevron = true,
                        onClick = { showTimeFormatDialog = true },
                        modifier = Modifier.testTag("row_time_format")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    AgendaStyleSettingRow(
                        selectedStyle = uiState.agendaStyle,
                        onSelectStyle = { viewModel.setAgendaStyle(it) }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Image,
                        iconTint = theme.holidayAccent,
                        title = "Subject banners",
                        subtitle = "Tint class cards with soft subject color banners",
                        checked = uiState.showSubjectBanners,
                        onCheckedChange = { viewModel.setShowSubjectBanners(it) },
                        modifier = Modifier.testTag("switch_show_subject_banners")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.AutoAwesome,
                        iconTint = theme.personalAccent,
                        title = "Event effects",
                        subtitle = "Play gentle festive shimmer on campus event days",
                        checked = uiState.enableEventEffects,
                        onCheckedChange = { viewModel.setEnableEventEffects(it) },
                        modifier = Modifier.testTag("switch_enable_event_effects")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Lightbulb,
                        iconTint = theme.holidayAccent,
                        title = stringResource(R.string.tip_of_day_toggle_title),
                        subtitle = stringResource(R.string.tip_of_day_toggle_subtitle),
                        checked = uiState.showTipOfTheDay,
                        onCheckedChange = { viewModel.setShowTipOfTheDay(it) },
                        modifier = Modifier.testTag("switch_show_tip_of_the_day")
                    )
                }
            }

            // 2. Notifications
            item(key = "section_notifications") {
                val activeAlertCount = listOf(
                    uiState.notifyClasses,
                    uiState.notifyPersonal,
                    uiState.notifyDeadlines,
                    uiState.notifyAssessments,
                    uiState.notifyAnnouncements,
                    uiState.notifyScheduleChanges
                ).count { it }
                val notifSummary = if (activeAlertCount == 0) {
                    stringResource(R.string.notifications_summary_all_off)
                } else {
                    stringResource(R.string.notifications_summary_count, activeAlertCount, 6)
                }

                HyperSectionCard(
                    sectionTitle = "Notifications",
                    collapsible = true,
                    expanded = expandedSections.contains("notifications"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("notifications") },
                    headerSummary = notifSummary,
                    headerIcon = Icons.Default.NotificationsActive,
                    headerIconTint = theme.examAccent,
                    headerTestTag = "header_section_notifications"
                ) {
                    if (uiState.showRecommendedAlertsCard) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.18f else 0.10f))
                                .padding(12.dp)
                                .testTag("card_recommended_alerts"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.alerts_recommended_card_title),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textPrimary
                            )
                            Text(
                                text = stringResource(R.string.alerts_recommended_card_body),
                                fontSize = 12.sp,
                                color = textSecondary,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { viewModel.dismissRecommendedAlertsCard() },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_dismiss_recommended_alerts")
                                ) {
                                    Text(
                                        text = stringResource(R.string.alerts_onboarding_not_now),
                                        fontSize = 12.5.sp,
                                        color = textSecondary
                                    )
                                }
                                TextButton(
                                    onClick = { handleNotificationSwitch("recommended", true) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_turn_on_recommended_alerts")
                                ) {
                                    Text(
                                        text = stringResource(R.string.alerts_recommended_card_action),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.lectureAccent
                                    )
                                }
                            }
                        }
                    } else if (uiState.showQuietTurnOnAlertsCard) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(theme.surfaceVariantBg)
                                .padding(12.dp)
                                .testTag("card_quiet_turn_on_alerts"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.alerts_quiet_turn_on_title),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textPrimary
                            )
                            Text(
                                text = stringResource(R.string.alerts_quiet_turn_on_body),
                                fontSize = 12.sp,
                                color = textSecondary,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { viewModel.dismissQuietTurnOnAlertsCard() },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_dismiss_quiet_alerts")
                                ) {
                                    Text(
                                        text = stringResource(R.string.alerts_onboarding_not_now),
                                        fontSize = 12.5.sp,
                                        color = textSecondary
                                    )
                                }
                                TextButton(
                                    onClick = { handleNotificationSwitch("recommended", true) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_turn_on_quiet_alerts")
                                ) {
                                    Text(
                                        text = stringResource(R.string.alerts_recommended_card_action),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.lectureAccent
                                    )
                                }
                            }
                        }
                    }

                    HyperSettingRow(
                        icon = Icons.Default.NotificationsActive,
                        iconTint = theme.practicalAccent,
                        title = "Next class alerts",
                        subtitle = "${uiState.notifyLeadMinutes} min before class",
                        checked = uiState.notifyClasses,
                        onCheckedChange = { handleNotificationSwitch("classes", it) },
                        modifier = Modifier.testTag("switch_notify_classes")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Notifications,
                        iconTint = theme.personalAccent,
                        title = "Personal reminders",
                        subtitle = "Before your saved reminders",
                        checked = uiState.notifyPersonal,
                        onCheckedChange = { handleNotificationSwitch("personal", it) },
                        modifier = Modifier.testTag("switch_notify_personal")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        iconTint = theme.seminarAccent,
                        title = "Assignment deadlines",
                        subtitle = "Evening before and due morning",
                        checked = uiState.notifyDeadlines,
                        onCheckedChange = { handleNotificationSwitch("deadlines", it) },
                        modifier = Modifier.testTag("switch_notify_deadlines")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.School,
                        iconTint = theme.examAccent,
                        title = "Assessment reminders",
                        subtitle = "Evening before and 1 hour before",
                        checked = uiState.notifyAssessments,
                        onCheckedChange = { handleNotificationSwitch("assessments", it) },
                        modifier = Modifier.testTag("switch_notify_assessments")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Notifications,
                        iconTint = theme.lectureAccent,
                        title = "Announcements",
                        subtitle = "When new class notices arrive",
                        checked = uiState.notifyAnnouncements,
                        onCheckedChange = { handleNotificationSwitch("announcements", it) },
                        modifier = Modifier.testTag("switch_notify_announcements")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.CalendarMonth,
                        iconTint = theme.practicalAccent,
                        title = "Schedule changes",
                        subtitle = "When upcoming classes move or cancel",
                        checked = uiState.notifyScheduleChanges,
                        onCheckedChange = { handleNotificationSwitch("schedule_changes", it) },
                        modifier = Modifier.testTag("switch_notify_schedule_changes")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Alarm,
                                contentDescription = null,
                                tint = theme.lectureAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Lead time before classes",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        HyperPillChips(
                            items = leadOptions,
                            selectedItem = uiState.notifyLeadMinutes,
                            labelFor = { "$it min" },
                            onSelect = { viewModel.setNotifyLeadMinutes(it) },
                            scrollable = false,
                            tagFor = { "chip_lead_min_$it" }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Battery saving may delay alerts by a few minutes.",
                            fontSize = 11.5.sp,
                            color = textSecondary,
                            lineHeight = 16.sp
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.NotificationsActive,
                        iconTint = theme.lectureAccent,
                        title = "Send test notification",
                        subtitle = "Post one sample Next class alert now",
                        showChevron = true,
                        onClick = { handleNotificationSwitch("test", true) },
                        modifier = Modifier.testTag("row_send_test_notification")
                    )
                }
            }

            // 3. My timetable (includes Manifest URL & Set up your class / link tester)
            item(key = "section_my_timetable") {
                val manifestDisplay = FeedConfig.displayManifestUrl(uiState.manifestUrl)
                val isCustomCsv = TimetableRegistry.isCustomCsv(uiState.selectedProgramId)
                val isUnset = selectedProgram == EmptyTimetableProgram
                val programLabel = when {
                    isCustomCsv -> "Custom timetable files (CSV)"
                    isUnset -> "No class set up yet"
                    else -> selectedProgram.title
                }
                val detailSummary = when {
                    isCustomCsv -> "Loaded from CSV files"
                    isUnset -> "Connect a manifest link or import CSV files"
                    !selectedProgram.hasBatches -> selectedProgram.subtitle
                    uiState.rollNumberInput.isNotBlank() ->
                        "Batch ${uiState.selectedBuiltInBatch} · Roll ${uiState.rollNumberInput}"
                    uiState.selectedBuiltInBatch.isNotBlank() -> "Batch ${uiState.selectedBuiltInBatch} · Roll not set"
                    else -> selectedProgram.subtitle
                }

                HyperSectionCard(
                    sectionTitle = "My timetable",
                    collapsible = true,
                    expanded = expandedSections.contains("my_timetable"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("my_timetable") },
                    headerSummary = "$programLabel · $detailSummary",
                    headerIcon = Icons.Default.School,
                    headerIconTint = theme.practicalAccent,
                    headerTestTag = "header_section_my_timetable"
                ) {
                    HyperSettingRow(
                        icon = Icons.Default.School,
                        iconTint = theme.practicalAccent,
                        title = programLabel,
                        subtitle = detailSummary,
                        modifier = Modifier.testTag("row_my_timetable_summary")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.CalendarMonth,
                        iconTint = theme.lectureAccent,
                        title = "Change class or batch",
                        subtitle = "Switch program, roll number, batch, or CSV file",
                        showChevron = true,
                        onClick = { viewModel.openYearBatchPicker() },
                        modifier = Modifier.testTag("btn_change_year_or_batch")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Link,
                        iconTint = theme.lectureAccent,
                        title = "Manifest URL",
                        subtitle = manifestDisplay,
                        showChevron = true,
                        onClick = {
                            manifestUrlDraft = if (FeedConfig.isManifestConfigured(uiState.manifestUrl)) {
                                uiState.manifestUrl
                            } else {
                                ""
                            }
                            showManifestUrlDialog = true
                        },
                        modifier = Modifier.testTag("row_manifest_url")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.HelpOutline,
                        iconTint = theme.practicalAccent,
                        title = "Set up your class & link tester",
                        subtitle = "Sheet guide, CSV examples, and live link check",
                        showChevron = true,
                        onClick = { viewModel.openSetupGuide() },
                        modifier = Modifier.testTag("row_setup_guide_and_tester")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.AutoAwesome,
                        iconTint = theme.seminarAccent,
                        title = stringResource(R.string.ai_details_row_title),
                        subtitle = stringResource(R.string.ai_details_row_subtitle),
                        showChevron = true,
                        onClick = { viewModel.openAddDetailsWithAi() },
                        modifier = Modifier.testTag("row_add_details_with_ai")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Visibility,
                        iconTint = theme.lectureAccent,
                        title = "Show cancelled classes",
                        subtitle = "Keep cancelled sessions visible on schedule",
                        checked = uiState.showCancelledEvents,
                        onCheckedChange = { enabled ->
                            if (enabled != uiState.showCancelledEvents) {
                                viewModel.toggleShowCancelled()
                            }
                        },
                        modifier = Modifier.testTag("row_toggle_show_cancelled")
                    )
                }
            }

            // 4. Updates
            item(key = "section_timetable_updates") {
                val lastCheckText = remember(uiState.lastFeedCheckTimeMillis, use24Hour) {
                    if (uiState.lastFeedCheckTimeMillis <= 0L) {
                        "Never checked"
                    } else {
                        val dt = TimeFormatHelper.formatInstantDateTime(
                            epochMillis = uiState.lastFeedCheckTimeMillis,
                            includeYear = false,
                            use24Hour = use24Hour
                        )
                        "Last checked $dt"
                    }
                }
                val lastUpdateText = remember(uiState.lastFeedUpdatedTimeMillis, use24Hour) {
                    if (uiState.lastFeedUpdatedTimeMillis <= 0L) {
                        "Never updated"
                    } else {
                        val dt = TimeFormatHelper.formatInstantDateTime(
                            epochMillis = uiState.lastFeedUpdatedTimeMillis,
                            includeYear = false,
                            use24Hour = use24Hour
                        )
                        "Last updated $dt"
                    }
                }
                val timestampsLine = "$lastCheckText · $lastUpdateText"
                val versionSummary = remember(
                    uiState.installedTimetableVersion,
                    uiState.installedFaVersion,
                    uiState.installedNoClassVersion
                ) {
                    val parts = buildList {
                        if (uiState.installedTimetableVersion > 0) add("TT v${uiState.installedTimetableVersion}")
                        if (uiState.installedFaVersion > 0) add("FA v${uiState.installedFaVersion}")
                        if (uiState.installedNoClassVersion > 0) add("Cal v${uiState.installedNoClassVersion}")
                    }
                    if (parts.isEmpty()) "No feeds loaded yet" else parts.joinToString(" · ")
                }
                val reportSummary = uiState.lastCheckReport?.summaryLine?.takeIf { it.isNotBlank() }
                val checkSummarySubtitle = if (reportSummary != null) {
                    "$timestampsLine\n$reportSummary"
                } else {
                    "$timestampsLine · $versionSummary"
                }
                val nextCheckLabel = remember(
                    uiState.nextFeedCheckMillis,
                    uiState.autoUpdateFeeds,
                    uiState.manifestUrl,
                    use24Hour
                ) {
                    val nextMs = uiState.nextFeedCheckMillis
                    when {
                        !FeedConfig.isManifestConfigured(uiState.manifestUrl) ->
                            "Next check: Set a manifest URL to schedule"
                        !uiState.autoUpdateFeeds || nextMs == null ->
                            "Next check: Auto-update paused"
                        else -> {
                            val zone = ZoneId.systemDefault()
                            val zdt = Instant.ofEpochMilli(nextMs).atZone(zone)
                            val today = LocalDate.now(zone)
                            val dayText = when (zdt.toLocalDate()) {
                                today -> "Today"
                                today.plusDays(1) -> "Tomorrow"
                                else -> zdt.format(DateTimeFormatter.ofPattern("EEE d MMM"))
                            }
                            val timeText = TimeFormatHelper.formatInstantTime(nextMs, use24Hour)
                            "Next check: $dayText, $timeText"
                        }
                    }
                }

                HyperSectionCard(
                    sectionTitle = "Updates",
                    collapsible = true,
                    expanded = expandedSections.contains("updates"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("updates") },
                    headerSummary = checkSummarySubtitle,
                    headerIcon = Icons.Default.Sync,
                    headerIconTint = theme.lectureAccent,
                    headerTestTag = "header_section_updates"
                ) {
                    HyperSettingRow(
                        icon = Icons.Default.Sync,
                        iconTint = theme.practicalAccent,
                        title = if (uiState.isCheckingFeeds) "Checking for updates..." else "Check for updates",
                        subtitle = checkSummarySubtitle,
                        showChevron = true,
                        onClick = { viewModel.checkFeedsManually() },
                        modifier = Modifier.testTag("row_check_feed_updates")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Info,
                        iconTint = theme.lectureAccent,
                        title = "Last check report",
                        subtitle = when {
                            reportSummary != null && uiState.feedCheckHistory.isNotEmpty() ->
                                "$reportSummary · ${uiState.feedCheckHistory.size} checks logged"
                            reportSummary != null -> reportSummary
                            else -> "No check recorded yet · Tap to inspect feeds"
                        },
                        showChevron = true,
                        onClick = { showLastCheckReportDialog = true },
                        modifier = Modifier.testTag("row_last_check_report")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Refresh,
                        iconTint = theme.examAccent,
                        title = stringResource(R.string.settings_reset_feeds_title),
                        subtitle = stringResource(R.string.settings_reset_feeds_subtitle),
                        showChevron = true,
                        onClick = { showResetFeedsConfirmation = true },
                        modifier = Modifier.testTag("row_reset_downloaded_feeds")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.CloudDownload,
                        iconTint = theme.seminarAccent,
                        title = "Auto-update",
                        subtitle = uiState.feedCheckFrequency.description,
                        checked = uiState.autoUpdateFeeds,
                        onCheckedChange = { enabled ->
                            viewModel.setAutoUpdateFeeds(enabled)
                        },
                        modifier = Modifier.testTag("switch_feed_auto_update")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = theme.seminarAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Check frequency",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        HyperPillChips(
                            items = FeedCheckFrequency.entries,
                            selectedItem = uiState.feedCheckFrequency,
                            labelFor = { it.label },
                            onSelect = { viewModel.setFeedCheckFrequency(it) },
                            scrollable = true,
                            tagFor = { "chip_freq_${it.prefValue}" }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = nextCheckLabel,
                            fontSize = 11.5.sp,
                            color = textSecondary,
                            modifier = Modifier.testTag("text_next_feed_check")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.NewReleases,
                        iconTint = theme.lectureAccent,
                        title = stringResource(R.string.updates_app_version_title),
                        subtitle = stringResource(R.string.updates_app_version_disclosure),
                        checked = uiState.tellMeAboutNewVersions,
                        onCheckedChange = { enabled ->
                            viewModel.setTellMeAboutNewVersions(enabled)
                        },
                        modifier = Modifier.testTag("switch_tell_me_about_new_versions")
                    )

                    if (uiState.tellMeAboutNewVersions) {
                        val latestVer = uiState.latestAvailableVersion
                        val statusText = when {
                            uiState.isCheckingAppRelease ->
                                stringResource(R.string.updates_app_version_checking)
                            !latestVer.isNullOrBlank() ->
                                stringResource(R.string.updates_app_version_available, latestVer)
                            !uiState.appReleaseCheckError.isNullOrBlank() ->
                                stringResource(R.string.updates_app_version_error)
                            else ->
                                stringResource(R.string.updates_app_version_up_to_date, BuildConfig.VERSION_NAME)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 52.dp, end = 16.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                color = if (!latestVer.isNullOrBlank()) theme.lectureAccent else textSecondary,
                                fontWeight = if (!latestVer.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (!latestVer.isNullOrBlank()) {
                                TextButton(
                                    onClick = {
                                        val url = uiState.latestReleaseUrl
                                            ?: io.github.introbird.classtrack.domain.update.GitHubReleaseChecker.RELEASES_FALLBACK_URL
                                        ExternalLinkOpener.openWebLink(
                                            context = context,
                                            rawUrl = url,
                                            onNotice = { msg -> viewModel.showNotice(msg) }
                                        )
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_settings_open_release_page")
                                ) {
                                    Text(
                                        text = stringResource(R.string.updates_app_version_open_release),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.lectureAccent
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = { viewModel.checkLatestAppRelease(force = true) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_settings_check_app_version")
                                ) {
                                    Text(
                                        text = stringResource(R.string.updates_app_version_check_now),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.lectureAccent
                                    )
                                }
                            }
                        }
                    }

                    if (!isIgnoringBattery) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = dividerColor
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(theme.surfaceVariantBg)
                                .padding(12.dp)
                                .testTag("card_battery_reliability_hint"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Battery optimization is on",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary
                            )
                            Text(
                                text = "Scheduled checks and reminders may be delayed while Android optimizes battery for ClassTrack.",
                                fontSize = 12.sp,
                                color = textSecondary,
                                lineHeight = 16.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        if (!BatteryOptimizationHelper.openBatteryOptimizationSettings(context)) {
                                            viewModel.showNotice("Open Android Settings -> Apps -> ClassTrack -> Battery.")
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_battery_hint_open_settings")
                                ) {
                                    Text(
                                        text = "Battery settings",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.lectureAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Advanced (rare tools; Clear all data last with confirmation)
            item(key = "section_advanced") {
                HyperSectionCard(
                    sectionTitle = "Advanced",
                    collapsible = true,
                    expanded = expandedSections.contains("advanced"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("advanced") },
                    headerSummary = "Holidays (${allHolidays.size}), CSV tools & welcome setup",
                    headerIcon = Icons.Default.Tune,
                    headerIconTint = theme.holidayAccent,
                    headerTestTag = "header_section_advanced"
                ) {
                    HyperSettingRow(
                        icon = Icons.Default.EventBusy,
                        iconTint = theme.holidayAccent,
                        title = "Manage holidays",
                        subtitle = "${allHolidays.size} academic & personal breaks configured",
                        showChevron = true,
                        onClick = { viewModel.openHolidayManager() },
                        modifier = Modifier.testTag("row_manage_holidays")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.FileUpload,
                        iconTint = theme.lectureAccent,
                        title = "Import CSV timetable",
                        subtitle = "Add classes from a CSV spreadsheet",
                        showChevron = true,
                        onClick = { viewModel.openCsvImportDialog() },
                        modifier = Modifier.testTag("row_import_csv")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.FileDownload,
                        iconTint = theme.practicalAccent,
                        title = "Export timetable CSV",
                        subtitle = "Copy or save all scheduled events",
                        showChevron = true,
                        onClick = { viewModel.exportAllEventsToCsv() },
                        modifier = Modifier.testTag("row_export_csv")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Bookmark,
                        iconTint = theme.seminarAccent,
                        title = "Batch & package tags",
                        subtitle = "Review or remove imported event groups",
                        showChevron = true,
                        onClick = { viewModel.openPackageManager() },
                        modifier = Modifier.testTag("row_package_tags")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    val downloadedSubtitle = remember(downloadStats) {
                        when (downloadStats.fileCount) {
                            0 -> "No downloaded files"
                            1 -> "1 file · ${AttachmentLinkClassifier.formatByteSize(downloadStats.totalBytes)}"
                            else -> "${downloadStats.fileCount} files · ${AttachmentLinkClassifier.formatByteSize(downloadStats.totalBytes)}"
                        }
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        HyperSettingRow(
                            icon = Icons.Default.FolderOpen,
                            iconTint = theme.lectureAccent,
                            title = "Downloaded files",
                            subtitle = downloadedSubtitle,
                            modifier = Modifier.testTag("row_downloaded_files")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 54.dp, end = 12.dp, bottom = 6.dp)
                        ) {
                            TextButton(
                                onClick = { showDeleteDownloadsConfirmation = true },
                                enabled = downloadStats.fileCount > 0,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = theme.errorColor,
                                    disabledContentColor = theme.textSecondary.copy(alpha = 0.5f)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("btn_delete_downloaded_files")
                            ) {
                                Text(
                                    text = "Delete downloaded files",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Refresh,
                        iconTint = theme.practicalAccent,
                        title = "Show welcome screen again",
                        subtitle = "Set up a class link, batch, or offline CSV files",
                        showChevron = true,
                        onClick = { viewModel.reopenOnboarding() },
                        modifier = Modifier.testTag("row_show_welcome_again")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.DeleteForever,
                        iconTint = theme.examAccent,
                        title = "Clear all data",
                        titleColor = theme.examAccent,
                        subtitle = "Delete all local events and holidays",
                        onClick = { showClearConfirmation = true },
                        modifier = Modifier.testTag("row_clear_all_data")
                    )
                }
            }

            // 6. About
            item(key = "section_about") {
                HyperSectionCard(
                    sectionTitle = "About",
                    collapsible = true,
                    expanded = expandedSections.contains("about"),
                    onToggleExpanded = { viewModel.toggleSettingsSection("about") },
                    headerSummary = "v${BuildConfig.VERSION_NAME} · GPL-3.0 · Copyright (C) 2026 IntroBird",
                    headerIcon = Icons.Default.Info,
                    headerIconTint = theme.lectureAccent,
                    headerTestTag = "header_section_about"
                ) {
                    HyperSettingRow(
                        icon = Icons.Default.Info,
                        iconTint = theme.lectureAccent,
                        title = "ClassTrack v${BuildConfig.VERSION_NAME}",
                        subtitle = "Copyright (C) 2026 IntroBird · Developed by IntroBird",
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("badge_about_gpl")
                            ) {
                                Text(
                                    text = "GPL-3.0",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.practicalAccent
                                )
                            }
                        },
                        modifier = Modifier.testTag("row_about_classtrack")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.VerifiedUser,
                        iconTint = theme.practicalAccent,
                        title = "Privacy",
                        subtitle = stringResource(R.string.updates_app_version_privacy_note),
                        modifier = Modifier.testTag("row_about_privacy")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Code,
                        iconTint = theme.seminarAccent,
                        title = "Source code on GitHub",
                        subtitle = "github.com/shengdaana/ClassTrack",
                        showChevron = true,
                        onClick = {
                            ExternalLinkOpener.openWebLink(
                                context = context,
                                rawUrl = "https://github.com/shengdaana/ClassTrack",
                                onNotice = { msg -> viewModel.showNotice(msg) }
                            )
                        },
                        modifier = Modifier.testTag("row_about_github")
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = dividerColor
                    )

                    HyperSettingRow(
                        icon = Icons.Default.Description,
                        iconTint = theme.lectureAccent,
                        title = "Open-source licences",
                        subtitle = "Third-party libraries bundled in ClassTrack",
                        showChevron = true,
                        onClick = { showOpenSourceLicences = true },
                        modifier = Modifier.testTag("row_open_source_licences")
                    )
                }
            }
        }
    }

    if (showOpenSourceLicences) {
        OpenSourceLicencesScreen(
            onNavigateBack = { showOpenSourceLicences = false }
        )
    }
    }

    if (showTimeFormatDialog) {
        HyperDialog(
            title = "Time format",
            onDismissRequest = { showTimeFormatDialog = false },
            confirmLabel = "Done",
            onConfirm = { showTimeFormatDialog = false },
            confirmTestTag = "btn_close_time_format_dialog"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TimeDisplayFormat.entries.forEach { option ->
                    val isSelected = uiState.timeDisplayFormat == option
                    val subtitle = when (option) {
                        TimeDisplayFormat.FOLLOW_SYSTEM -> {
                            val system24 = TimeFormatHelper.resolveUse24Hour(context, option)
                            if (system24) "Currently 24-hour from phone settings" else "Currently 12-hour from phone settings"
                        }
                        TimeDisplayFormat.HOURS_12 -> "Example: 9:00 AM - 2:30 PM"
                        TimeDisplayFormat.HOURS_24 -> "Example: 09:00 - 14:30"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                viewModel.setTimeDisplayFormat(option)
                                showTimeFormatDialog = false
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .testTag("option_time_format_${option.prefValue}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = {
                                viewModel.setTimeDisplayFormat(option)
                                showTimeFormatDialog = false
                            },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = theme.lectureAccent,
                                unselectedColor = textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = textPrimary
                            )
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmation) {
        HyperDialog(
            title = "Clear all timetable data?",
            onDismissRequest = { showClearConfirmation = false },
            confirmLabel = "Delete everything",
            onConfirm = {
                viewModel.clearAllData()
                showClearConfirmation = false
            },
            isDestructive = true,
            confirmTestTag = "btn_confirm_clear_all",
            dismissTestTag = "btn_cancel_clear_all"
        ) {
            Text(
                text = "This removes all timetable events and holidays from this device. Assignments stay untouched.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }

    if (showDeleteDownloadsConfirmation) {
        HyperDialog(
            title = "Delete downloaded files?",
            onDismissRequest = { showDeleteDownloadsConfirmation = false },
            confirmLabel = "Delete",
            onConfirm = {
                val removed = AttachmentDownloadManager.deleteAllDownloads(context)
                showDeleteDownloadsConfirmation = false
                val msg = if (removed == 1) {
                    "Deleted 1 downloaded file."
                } else {
                    "Deleted downloaded files."
                }
                viewModel.showNotice(msg)
            },
            isDestructive = true,
            confirmTestTag = "btn_confirm_delete_downloads",
            dismissTestTag = "btn_cancel_delete_downloads"
        ) {
            Text(
                text = "This removes all saved attachment files from this phone. You can download them again anytime while online.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }

    if (showManifestUrlDialog) {
        HyperDialog(
            title = "Timetable manifest URL",
            onDismissRequest = { showManifestUrlDialog = false },
            confirmLabel = "Save",
            onConfirm = {
                viewModel.setManifestUrl(manifestUrlDraft)
                showManifestUrlDialog = false
            },
            dismissLabel = "Clear",
            onDismissAction = {
                viewModel.setManifestUrl("")
                showManifestUrlDialog = false
            },
            confirmTestTag = "btn_save_manifest_url",
            dismissTestTag = "btn_clear_manifest_url"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste an HTTPS link to your class timetable manifest CSV. Leave blank to clear.",
                    fontSize = 13.sp,
                    color = textSecondary,
                    lineHeight = 18.sp
                )
                OutlinedTextField(
                    value = manifestUrlDraft,
                    onValueChange = { manifestUrlDraft = it },
                    placeholder = { Text("https://example.org/classtrack/manifest.csv") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = theme.surfaceVariantBg,
                        unfocusedContainerColor = theme.surfaceVariantBg,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_manifest_url")
                )
            }
        }
    }

    if (showNotificationRationale) {
        HyperDialog(
            title = "Allow ClassTrack alerts?",
            onDismissRequest = {
                showNotificationRationale = false
                pendingNotificationToggle = null
            },
            confirmLabel = "Allow",
            onConfirm = {
                showNotificationRationale = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            confirmTestTag = "btn_confirm_notification_permission",
            dismissTestTag = "btn_cancel_notification_permission"
        ) {
            Text(
                text = "ClassTrack schedules alerts completely offline on your device before classes, personal duties, and assignment deadlines.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }

    if (showLastCheckReportDialog) {
        LastCheckReportDialog(
            report = uiState.lastCheckReport,
            history = uiState.feedCheckHistory,
            onDismiss = { showLastCheckReportDialog = false },
            onCopied = {
                viewModel.showNotice("Report copied to clipboard")
            }
        )
    }

    if (showResetFeedsConfirmation) {
        HyperDialog(
            title = stringResource(R.string.settings_reset_feeds_dialog_title),
            onDismissRequest = { showResetFeedsConfirmation = false },
            confirmLabel = stringResource(R.string.settings_reset_feeds_confirm),
            dismissLabel = stringResource(R.string.settings_reset_feeds_cancel),
            onConfirm = {
                showResetFeedsConfirmation = false
                viewModel.resetDownloadedFeedsAndReload()
            },
            confirmTestTag = "btn_confirm_reset_feeds",
            dismissTestTag = "btn_cancel_reset_feeds"
        ) {
            Text(
                text = stringResource(R.string.settings_reset_feeds_dialog_body),
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }
}

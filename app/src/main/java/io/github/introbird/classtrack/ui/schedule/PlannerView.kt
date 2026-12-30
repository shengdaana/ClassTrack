package io.github.introbird.classtrack.ui.schedule

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.introbird.classtrack.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.domain.common.AssessmentUrgencyHelper
import io.github.introbird.classtrack.domain.common.ShowPreviousHelper
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.HyperPillChip
import io.github.introbird.classtrack.ui.common.HyperPillChips
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.common.ShowPreviousToggleRow
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.schedule.components.EventQuickActionMenu
import io.github.introbird.classtrack.ui.schedule.components.ScheduleHeader
import io.github.introbird.classtrack.ui.schedule.components.announcementsListItems
import io.github.introbird.classtrack.ui.schedule.components.formatAssessmentDate
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import io.github.introbird.classtrack.ui.tips.TipOfTheDayCard
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ReminderListFilter {
    PENDING,
    ALL
}

@Composable
fun PlannerView(
    events: List<TimetableEvent>,
    announcements: List<FeedAnnouncement> = emptyList(),
    readAnnouncementIds: Set<String> = emptySet(),
    unreadAnnouncementCount: Int = 0,
    onMarkAnnouncementRead: (String) -> Unit = {},
    onMarkAnnouncementsRead: (Collection<String>) -> Unit = { ids -> ids.forEach(onMarkAnnouncementRead) },
    onShowNotice: (String) -> Unit = {},
    initialExpandedAnnouncementId: String? = null,
    onClearExpandedAnnouncementId: () -> Unit = {},
    plannerMode: PlannerTabMode,
    onSelectPlannerMode: (PlannerTabMode) -> Unit,
    selectedDate: LocalDate,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    showCancelledEvents: Boolean,
    onClassClick: (TimetableEvent) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSwitchViewMode: (CalendarViewMode) -> Unit,
    onOpenSettings: () -> Unit,
    onEditEvent: (TimetableEvent) -> Unit,
    onToggleCancelEvent: (TimetableEvent) -> Unit,
    onDeleteEvent: (TimetableEvent) -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    personalReminders: List<PersonalReminder> = emptyList(),
    onViewSyllabus: (TimetableEvent) -> Unit = onClassClick,
    onReminderClick: (PersonalReminder) -> Unit = {},
    onToggleReminderDone: (PersonalReminder) -> Unit = {},
    onDeleteReminder: (PersonalReminder) -> Unit = {},
    isCurrentTab: Boolean = true,
    showTipOfTheDay: Boolean = false,
    onOpenTips: () -> Unit = {},
    onDismissTipOfTheDay: () -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val today = remember { LocalDate.now() }
    val nowTime = remember { LocalTime.now() }
    val todayIso = remember(today) { today.format(DateTimeFormatter.ISO_LOCAL_DATE) }

    var reminderFilter by remember { mutableStateOf(ReminderListFilter.PENDING) }
    var showPreviousAssessments by remember { mutableStateOf(false) }
    var showPreviousAnnouncements by remember { mutableStateOf(false) }
    var showPreviousReminders by remember { mutableStateOf(false) }

    val pendingReminderCount = remember(personalReminders) {
        personalReminders.count { !it.isDone }
    }
    val upcomingAssessmentCount = remember(events, todayIso) {
        events.count { it.eventType == EventType.EXAM && !it.isCancelled && it.date >= todayIso }
    }

    var hasMarkedReadThisVisit by remember(plannerMode, isCurrentTab) { mutableStateOf(false) }
    LaunchedEffect(plannerMode, isCurrentTab) {
        if (isCurrentTab && plannerMode == PlannerTabMode.ANNOUNCEMENTS && !hasMarkedReadThisVisit) {
            hasMarkedReadThisVisit = true
            val unreadIds = announcements.mapNotNull { item ->
                item.id.takeIf { it !in readAnnouncementIds }
            }
            if (unreadIds.isNotEmpty()) {
                onMarkAnnouncementsRead(unreadIds)
            }
        }
    }

    val announcementsUnreadSubtitle = stringResource(R.string.announcements_unread_subtitle)
    val announcementsDefaultSubtitle = stringResource(R.string.announcements_default_subtitle)
    val announcementsActiveSubtitle = stringResource(R.string.announcements_active_subtitle)

    val subtitleText = when (plannerMode) {
        PlannerTabMode.ASSESSMENTS -> {
            if (upcomingAssessmentCount == 0) "Upcoming formative assessments"
            else "$upcomingAssessmentCount upcoming assessment${if (upcomingAssessmentCount == 1) "" else "s"}"
        }
        PlannerTabMode.ANNOUNCEMENTS -> {
            when {
                unreadAnnouncementCount > 0 -> announcementsUnreadSubtitle
                announcements.isEmpty() -> announcementsDefaultSubtitle
                else -> announcementsActiveSubtitle
            }
        }
        PlannerTabMode.MY_REMINDERS -> {
            "$pendingReminderCount pending personal reminder${if (pendingReminderCount == 1) "" else "s"}"
        }
    }

    val filteredAnnouncements = remember(announcements, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        if (trimmedQuery.isBlank()) {
            announcements
        } else {
            announcements.filter { item ->
                item.title.contains(trimmedQuery, ignoreCase = true) ||
                    item.body.contains(trimmedQuery, ignoreCase = true) ||
                    item.postedBy.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    val filteredReminders = remember(personalReminders, reminderFilter, searchQuery) {
        val trimmedQuery = searchQuery.trim()
        personalReminders.filter { reminder ->
            (reminderFilter == ReminderListFilter.ALL || !reminder.isDone) &&
                matchesReminderSearch(reminder, trimmedQuery)
        }.sortedWith(compareBy({ it.isDone }, { it.date }, { it.time }))
    }

    val filteredAssessments = remember(events, searchQuery, showCancelledEvents) {
        val trimmedQuery = searchQuery.trim()
        events.filter { event ->
            event.eventType == EventType.EXAM &&
                (showCancelledEvents || !event.isCancelled) &&
                matchesSearch(event, trimmedQuery)
        }.sortedWith(compareBy({ it.date }, { it.startTime }))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(theme.screenBg)
            .statusBarsPadding()
            .testTag("planner_view")
    ) {
        ScheduleHeader(
            title = "Planner",
            subtitle = subtitleText,
            selectedDate = selectedDate,
            currentViewMode = CalendarViewMode.EVENTS,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            selectedEventTypeFilter = null,
            onSelectEventTypeFilter = {},
            onSelectDate = onSelectDate,
            onSwitchViewMode = onSwitchViewMode,
            onOpenSettings = onOpenSettings,
            showFilterButton = false,
            showCalendarButton = false,
            isCurrentTab = isCurrentTab
        )

        // Mode switch pills: Assessments | Announcements | My reminders
        HyperPillChips(
            items = PlannerTabMode.entries,
            selectedItem = plannerMode,
            labelFor = { mode ->
                when (mode) {
                    PlannerTabMode.ASSESSMENTS -> "Assessments"
                    PlannerTabMode.ANNOUNCEMENTS -> "Announcements"
                    PlannerTabMode.MY_REMINDERS -> "My reminders"
                }
            },
            dotFor = { mode ->
                mode == PlannerTabMode.ANNOUNCEMENTS && unreadAnnouncementCount > 0
            },
            onSelect = onSelectPlannerMode,
            scrollable = true,
            unselectedContainerColor = theme.surfaceBg,
            tagFor = { mode ->
                when (mode) {
                    PlannerTabMode.ASSESSMENTS -> "planner_tab_assessments"
                    PlannerTabMode.ANNOUNCEMENTS -> "planner_tab_announcements"
                    PlannerTabMode.MY_REMINDERS -> "planner_tab_my_reminders"
                }
            },
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("planner_mode_switch")
        )

        HyperPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("planner_lazy_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showTipOfTheDay) {
                    item(key = "planner_tip_of_the_day") {
                        TipOfTheDayCard(
                            onOpenTips = onOpenTips,
                            onDismiss = onDismissTipOfTheDay
                        )
                    }
                }
                if (plannerMode == PlannerTabMode.ASSESSMENTS) {
                    if (filteredAssessments.isEmpty()) {
                        item(key = "empty_assessments_state") {
                            PlannerEmptyCard(
                                icon = Icons.Default.AssignmentTurnedIn,
                                title = "No assessments announced yet",
                                subtitle = "Synced formative assessments and manually added exams will appear here.",
                                theme = theme,
                                testTag = "empty_assessments_card"
                            )
                        }
                    } else {
                        val partitioned = ShowPreviousHelper.partitionAssessments(filteredAssessments, today)
                        val upcoming = partitioned.current
                        val past = partitioned.previous

                        if (upcoming.isNotEmpty()) {
                            items(upcoming, key = { "assess_${it.id}" }) { event ->
                                PlannerAssessmentCard(
                                    event = event,
                                    today = today,
                                    nowTime = nowTime,
                                    theme = theme,
                                    onClick = { onClassClick(event) },
                                    onViewSyllabus = { onViewSyllabus(event) },
                                    onEdit = onEditEvent,
                                    onToggleCancel = onToggleCancelEvent,
                                    onDelete = onDeleteEvent
                                )
                            }
                        }

                        if (past.isNotEmpty()) {
                            item(key = "assess_show_previous_toggle") {
                                ShowPreviousToggleRow(
                                    count = past.size,
                                    expanded = showPreviousAssessments,
                                    onToggle = { showPreviousAssessments = !showPreviousAssessments },
                                    testTag = "toggle_previous_assessments"
                                )
                            }
                            if (showPreviousAssessments) {
                                items(past.reversed(), key = { "past_assess_${it.id}" }) { event ->
                                    Box(modifier = Modifier.alpha(0.68f)) {
                                        PlannerAssessmentCard(
                                            event = event,
                                            today = today,
                                            nowTime = nowTime,
                                            theme = theme,
                                            onClick = { onClassClick(event) },
                                            onViewSyllabus = { onViewSyllabus(event) },
                                            onEdit = onEditEvent,
                                            onToggleCancel = onToggleCancelEvent,
                                            onDelete = onDeleteEvent
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (plannerMode == PlannerTabMode.ANNOUNCEMENTS) {
                    val partitionedAnnouncements = ShowPreviousHelper.partitionAnnouncements(
                        announcements = filteredAnnouncements,
                        readIds = readAnnouncementIds,
                        today = today
                    )
                    val expandPreviousForTarget = initialExpandedAnnouncementId != null &&
                        partitionedAnnouncements.previous.any { it.id == initialExpandedAnnouncementId }
                    announcementsListItems(
                        announcements = partitionedAnnouncements.current,
                        readIds = readAnnouncementIds,
                        today = today,
                        theme = theme,
                        onMarkRead = onMarkAnnouncementRead,
                        onShowNotice = onShowNotice,
                        initialExpandedAnnouncementId = initialExpandedAnnouncementId,
                        previousAnnouncements = partitionedAnnouncements.previous,
                        showPrevious = showPreviousAnnouncements || expandPreviousForTarget,
                        onToggleShowPrevious = { showPreviousAnnouncements = !showPreviousAnnouncements }
                    )
                } else {
                    item(key = "reminder_filter_chips") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HyperPillChip(
                                label = "Pending ($pendingReminderCount)",
                                selected = reminderFilter == ReminderListFilter.PENDING,
                                selectedContainerColor = theme.personalAccent,
                                selectedContentColor = theme.onCategoryAccent,
                                unselectedContainerColor = theme.surfaceBg,
                                onClick = { reminderFilter = ReminderListFilter.PENDING },
                                testTag = "chip_reminder_filter_pending",
                                modifier = Modifier.weight(1f)
                            )
                            HyperPillChip(
                                label = "All (${personalReminders.size})",
                                selected = reminderFilter == ReminderListFilter.ALL,
                                unselectedContainerColor = theme.surfaceBg,
                                onClick = { reminderFilter = ReminderListFilter.ALL },
                                testTag = "chip_reminder_filter_all",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (filteredReminders.isEmpty()) {
                        item(key = "empty_reminders_state") {
                            PlannerEmptyCard(
                                icon = Icons.Default.EventNote,
                                title = if (personalReminders.isEmpty()) {
                                    "No personal reminders yet"
                                } else {
                                    "No reminders match this filter"
                                },
                                subtitle = "Tap '+' below to add a study block, deadline, or personal reminder.",
                                theme = theme,
                                testTag = "empty_reminders_card"
                            )
                        }
                    } else {
                        val partitionedReminders = ShowPreviousHelper.partitionReminders(
                            reminders = filteredReminders,
                            nowDate = today,
                            nowTime = nowTime
                        )
                        partitionedReminders.current.groupBy { it.date }.forEach { (dateStr, remindersOnDate) ->
                            item(key = "rem_hdr_$dateStr") {
                                PlannerDateHeader(dateStr = dateStr, today = today, theme = theme)
                            }

                            items(remindersOnDate, key = { "rem_${it.id}" }) { reminder ->
                                PersonalReminderCard(
                                    reminder = reminder,
                                    theme = theme,
                                    onClick = { onReminderClick(reminder) },
                                    onToggleDone = { onToggleReminderDone(reminder) },
                                    onDelete = { onDeleteReminder(reminder) }
                                )
                            }
                        }

                        if (partitionedReminders.previous.isNotEmpty()) {
                            item(key = "rem_show_previous_toggle") {
                                ShowPreviousToggleRow(
                                    count = partitionedReminders.previous.size,
                                    expanded = showPreviousReminders,
                                    onToggle = { showPreviousReminders = !showPreviousReminders },
                                    testTag = "toggle_previous_reminders"
                                )
                            }
                            if (showPreviousReminders) {
                                partitionedReminders.previous.reversed().groupBy { it.date }.forEach { (dateStr, remindersOnDate) ->
                                    item(key = "prev_rem_hdr_$dateStr") {
                                        PlannerDateHeader(dateStr = dateStr, today = today, theme = theme)
                                    }
                                    items(remindersOnDate, key = { "prev_rem_${it.id}" }) { reminder ->
                                        Box(modifier = Modifier.alpha(0.68f)) {
                                            PersonalReminderCard(
                                                reminder = reminder,
                                                theme = theme,
                                                onClick = { onReminderClick(reminder) },
                                                onToggleDone = { onToggleReminderDone(reminder) },
                                                onDelete = { onDeleteReminder(reminder) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannerDateHeader(
    dateStr: String,
    today: LocalDate,
    theme: AppThemeSpec
) {
    val label = remember(dateStr, today) {
        try {
            val parsed = LocalDate.parse(dateStr)
            when {
                parsed == today -> "Today · ${parsed.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))}"
                parsed == today.plusDays(1) -> "Tomorrow · ${parsed.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))}"
                else -> parsed.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH))
            }
        } catch (_: Exception) {
            dateStr
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = theme.textSecondary,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun PlannerAssessmentCard(
    event: TimetableEvent,
    today: LocalDate,
    nowTime: LocalTime,
    theme: AppThemeSpec,
    onClick: () -> Unit,
    onViewSyllabus: () -> Unit,
    onEdit: (TimetableEvent) -> Unit,
    onToggleCancel: (TimetableEvent) -> Unit,
    onDelete: (TimetableEvent) -> Unit
) {
    val style = remember(event, theme) { theme.assessmentCardStyleFor(event) }
    val use24Hour = LocalUse24HourFormat.current
    val haptic = LocalHapticFeedback.current
    var showQuickMenu by remember { mutableStateOf(false) }

    val subjectLabel = remember(event, style.isPosting) { event.displaySubject(style.isPosting) }
    val badgeLabel = remember(event.examKind) { event.examBadgeLabel() }
    val (decodedTitle, decodedSyllabus) = remember(event.topic) { FaTopicCodec.decode(event.topic) }
    val urgencyInfo = remember(event.date, event.startTime, event.endTime, today, nowTime) {
        AssessmentUrgencyHelper.classify(event.date, event.startTime, event.endTime, today, nowTime)
    }
    val compactDate = remember(event.date) { formatAssessmentDate(event.date, includeYear = false) }
    val dateTimeLine = remember(compactDate, event.startTime, event.endTime, use24Hour) {
        "$compactDate · ${TimeFormatHelper.formatTimeRange(event.startTime, event.endTime, use24Hour)}"
    }
    val venueClean = event.venue?.trim()?.takeIf { it.isNotEmpty() }

    val badgeColors = remember(urgencyInfo?.urgency, theme) {
        theme.assessmentBadgeColors(urgencyInfo?.urgency)
    }
    val blockPrimaryLabel = when {
        urgencyInfo == null -> stringResource(R.string.urgency_past)
        urgencyInfo.isRunningNow -> stringResource(R.string.urgency_now)
        urgencyInfo.urgency == AssessmentUrgency.PAST -> stringResource(R.string.urgency_past)
        urgencyInfo.daysRemaining == 0L -> stringResource(R.string.urgency_today)
        else -> urgencyInfo.primaryText
    }
    val blockSecondaryLabel = when {
        urgencyInfo == null || urgencyInfo.secondaryText == null -> null
        urgencyInfo.daysRemaining == 1L -> stringResource(R.string.urgency_day_singular)
        else -> stringResource(R.string.urgency_day_plural)
    }
    val urgencyDescription = when {
        urgencyInfo == null || urgencyInfo.urgency == AssessmentUrgency.PAST -> stringResource(R.string.urgency_past)
        urgencyInfo.isRunningNow -> stringResource(R.string.urgency_now)
        urgencyInfo.daysRemaining == 0L -> stringResource(R.string.urgency_today)
        urgencyInfo.daysRemaining == 1L -> stringResource(R.string.urgency_one_day_cd)
        else -> stringResource(R.string.urgency_days_cd, urgencyInfo.daysRemaining.toInt())
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (event.isCancelled) Modifier.alpha(0.5f) else Modifier)
                .clip(RoundedCornerShape(28.dp))
                .background(style.containerColor)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showQuickMenu = true
                    }
                )
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("event_card_${event.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left 64dp circular solid urgency badge (always displays text, never color alone)
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(badgeColors.backgroundColor)
                    .semantics(mergeDescendants = true) {
                        contentDescription = urgencyDescription
                    }
                    .testTag("assessment_urgency_block_${event.id}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = blockPrimaryLabel,
                        fontSize = when {
                            blockSecondaryLabel == null -> 14.sp
                            blockPrimaryLabel.length >= 3 -> 17.sp
                            else -> 20.sp
                        },
                        lineHeight = if (blockSecondaryLabel == null) 16.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColors.foregroundColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                    if (blockSecondaryLabel != null) {
                        Text(
                            text = blockSecondaryLabel,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColors.foregroundColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Right subject-tinted content column
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = subjectLabel,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = style.titleColor,
                            textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (decodedTitle.isNotBlank()) {
                            Text(
                                text = "·",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = style.secondaryTextColor
                            )
                            Text(
                                text = decodedTitle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = style.titleColor,
                                textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (event.isCancelled) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(theme.errorContainerColor)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.cancelled_label),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.onErrorContainerColor
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(style.titleColor)
                                .padding(horizontal = 9.dp, vertical = 2.dp)
                                .testTag("planner_fa_badge_${event.id}")
                        ) {
                            Text(
                                text = badgeLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = style.containerColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = dateTimeLine,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = style.secondaryTextColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (venueClean != null || decodedSyllabus.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (venueClean != null) {
                            Text(
                                text = venueClean,
                                fontSize = 12.sp,
                                color = style.secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        if (decodedSyllabus.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = onViewSyllabus,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.textButtonColors(
                                    containerColor = style.titleColor.copy(alpha = 0.12f),
                                    contentColor = style.titleColor
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("btn_view_syllabus_${event.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MenuBook,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.view_syllabus),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        EventQuickActionMenu(
            expanded = showQuickMenu,
            event = event,
            onDismiss = { showQuickMenu = false },
            onOpen = { onClick() },
            onEdit = onEdit,
            onToggleCancel = onToggleCancel,
            onDelete = onDelete
        )
    }
}

@Composable
private fun PersonalReminderCard(
    reminder: PersonalReminder,
    theme: AppThemeSpec,
    onClick: () -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit
) {
    val use24Hour = LocalUse24HourFormat.current
    val formattedTime = remember(reminder.time, use24Hour) {
        TimeFormatHelper.formatTime(reminder.time, use24Hour)
    }
    val repeatLabel = when (reminder.repeatRule) {
        PersonalReminder.REPEAT_DAILY -> "Daily"
        PersonalReminder.REPEAT_WEEKLY -> "Weekly"
        else -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .then(if (reminder.isDone) Modifier.alpha(0.6f) else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .background(theme.surfaceBg)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("personal_reminder_card_${reminder.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = reminder.isDone,
            onCheckedChange = { onToggleDone() },
            colors = CheckboxDefaults.colors(
                checkedColor = theme.personalAccent,
                uncheckedColor = theme.textSecondary,
                checkmarkColor = theme.onCategoryAccent
            ),
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("reminder_done_checkbox_${reminder.id}")
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = reminder.title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    textDecoration = if (reminder.isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (repeatLabel != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(theme.personalAccent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = repeatLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.personalAccent
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reminder.isReminderEnabled && !reminder.isDone) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Reminder alert enabled",
                        tint = theme.personalAccent,
                        modifier = Modifier.size(13.dp)
                    )
                }
                val notesClean = reminder.notes?.trim()?.takeIf { it.isNotEmpty() }
                val meta = if (notesClean != null) "$formattedTime · $notesClean" else formattedTime
                Text(
                    text = meta,
                    fontSize = 12.5.sp,
                    color = theme.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("reminder_delete_${reminder.id}")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Delete reminder",
                tint = theme.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PlannerEmptyCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    theme: AppThemeSpec,
    testTag: String
) {
    HyperSectionCard(
        modifier = Modifier.testTag(testTag),
        contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(theme.screenBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = theme.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun matchesSearch(event: TimetableEvent, query: String): Boolean {
    if (query.isBlank()) return true
    return event.subject.contains(query, ignoreCase = true) ||
        (event.topic?.contains(query, ignoreCase = true) == true) ||
        (event.faculty?.contains(query, ignoreCase = true) == true) ||
        (event.venue?.contains(query, ignoreCase = true) == true)
}

private fun matchesReminderSearch(reminder: PersonalReminder, query: String): Boolean {
    if (query.isBlank()) return true
    return reminder.title.contains(query, ignoreCase = true) ||
        (reminder.notes?.contains(query, ignoreCase = true) == true)
}

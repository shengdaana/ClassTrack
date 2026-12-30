package io.github.introbird.classtrack.ui.schedule

import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.NoClassVisibilityHelper
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import io.github.introbird.classtrack.domain.timetable.PendingAssignmentMarkerHelper
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.schedule.components.DayAgendaCard
import io.github.introbird.classtrack.ui.schedule.components.EventDayBanner
import io.github.introbird.classtrack.ui.schedule.components.EventDayEffectsOverlay
import io.github.introbird.classtrack.ui.schedule.components.HolidayBanner
import io.github.introbird.classtrack.ui.schedule.components.NowCard
import io.github.introbird.classtrack.ui.schedule.components.ScheduleHeader
import io.github.introbird.classtrack.ui.schedule.components.WeekStrip
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Composable
fun DayAgendaView(
    selectedDate: LocalDate,
    events: List<TimetableEvent>,
    allEvents: List<TimetableEvent>,
    holidays: List<AcademicHoliday>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedEventTypeFilter: EventType?,
    onSelectEventTypeFilter: (EventType?) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSwipeWeek: (Int) -> Unit,
    onSwitchViewMode: (CalendarViewMode) -> Unit,
    onClassClick: (TimetableEvent) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    pendingAssignmentCounts: Map<Pair<String, String>, Int> = emptyMap(),
    overlayMetaByEventId: Map<String, OverlayEventMeta> = emptyMap(),
    pinnedAnnouncements: List<FeedAnnouncement> = emptyList(),
    dueTodayAssignmentsCount: Int = 0,
    onOpenPinnedAnnouncements: () -> Unit = {},
    onOpenDueTodayAssignments: () -> Unit = {},
    showScheduledOnNoClassDays: Boolean = false,
    onToggleShowScheduledOnNoClass: (() -> Unit)? = null,
    onEditEvent: ((TimetableEvent) -> Unit)? = null,
    onToggleCancelEvent: ((TimetableEvent) -> Unit)? = null,
    onDeleteEvent: ((TimetableEvent) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    enableEventEffects: Boolean = true,
    onViewSyllabus: ((TimetableEvent) -> Unit)? = null,
    isCurrentTab: Boolean = true,
    availableUpdateVersion: String? = null,
    onOpenUpdateReleasePage: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    hasUnreadTips: Boolean = false,
    onOpenTips: () -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current

    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    val visibleAllEvents = remember(allEvents, holidays, showScheduledOnNoClassDays) {
        NoClassVisibilityHelper.filterVisibleEvents(
            events = allEvents,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
    }

    // Days in current week with scheduled events
    val daysWithEvents = remember(visibleAllEvents) {
        visibleAllEvents.filter { !it.isCancelled }.mapNotNull { ev ->
            try {
                LocalDate.parse(ev.date)
            } catch (_: Exception) {
                null
            }
        }.toSet()
    }

    val dateIso = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val dayHoliday = holidays.find { it.date == dateIso }
    val taggedEvents = remember(events) {
        events.filter { !it.isCancelled && EventTagHelper.resolveTag(it) != null }
    }
    val primaryEventTag = remember(taggedEvents) {
        taggedEvents.firstOrNull()?.let { EventTagHelper.resolveTag(it) }
    }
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

    val lifecycleOwner = LocalLifecycleOwner.current
    var nowZoned by remember { mutableStateOf(ZonedDateTime.now()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, lifecycleEvent ->
            if (lifecycleEvent == Lifecycle.Event.ON_RESUME) {
                nowZoned = ZonedDateTime.now()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(selectedDate) {
        if (selectedDate == LocalDate.now()) {
            while (true) {
                val current = ZonedDateTime.now()
                nowZoned = current
                val millisIntoMinute = current.second * 1000L + current.nano / 1_000_000L
                val delayMs = (60_000L - millisIntoMinute).coerceIn(1_000L, 60_000L)
                delay(delayMs)
            }
        }
    }
    val inProgressEventId = remember(
        selectedDate,
        visibleAllEvents,
        holidays,
        showScheduledOnNoClassDays,
        nowZoned.toLocalDate(),
        nowZoned.hour,
        nowZoned.minute
    ) {
        val nowState = NowCardSelector.select(
            selectedDate = selectedDate,
            events = visibleAllEvents,
            nowDateTime = nowZoned,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
        (nowState as? NowCardState.InProgress)?.event?.id
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // --- 1. Shared Schedule Header ---
            ScheduleHeader(
                subtitle = selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                selectedDate = selectedDate,
                currentViewMode = CalendarViewMode.DAY,
                searchQuery = searchQuery,
                onSearchQueryChange = onSearchQueryChange,
                selectedEventTypeFilter = selectedEventTypeFilter,
                onSelectEventTypeFilter = onSelectEventTypeFilter,
                onSelectDate = onSelectDate,
                onSwitchViewMode = onSwitchViewMode,
                onOpenSettings = onOpenSettings,
                isCurrentTab = isCurrentTab,
                showTipsButton = true,
                hasUnreadTips = hasUnreadTips,
                onOpenTips = onOpenTips
            )

            // --- 2. Week Strip ---
            WeekStrip(
                selectedDate = selectedDate,
                onSelectDate = onSelectDate,
                onSwipeWeek = onSwipeWeek,
                daysWithEvents = daysWithEvents,
                animationsEnabled = animationsEnabled,
                modifier = Modifier.padding(bottom = 6.dp)
            )

            // --- 3. Main Content Scroll Area ---
            HyperPullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("day_agenda_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // Opt-in new version banner (Stage 6a)
                    if (!availableUpdateVersion.isNullOrBlank()) {
                        item(key = "day_app_update_banner") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.20f else 0.12f))
                                    .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("day_app_update_banner"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NewReleases,
                                    contentDescription = null,
                                    tint = theme.lectureAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                            R.string.updates_app_version_banner_title,
                                            availableUpdateVersion
                                        ),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TextButton(
                                        onClick = onOpenUpdateReleasePage,
                                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_day_update_open_release")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.updates_app_version_open_release),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = theme.lectureAccent
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismissUpdateBanner,
                                    modifier = Modifier.testTag("btn_day_update_dismiss")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.updates_app_version_banner_dismiss_cd),
                                        tint = textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Holiday Banner
                    if (dayHoliday != null) {
                        item(key = "holiday_banner_${dayHoliday.id}") {
                            Box(modifier = Modifier.padding(bottom = 12.dp)) {
                                HolidayBanner(
                                    holiday = dayHoliday,
                                    showScheduledOnNoClassDays = showScheduledOnNoClassDays,
                                    onToggleShowScheduledClasses = onToggleShowScheduledOnNoClass
                                )
                            }
                        }
                    }

                    // Pinned announcements strip
                    if (pinnedAnnouncements.isNotEmpty()) {
                        item(key = "day_pinned_announcements_strip") {
                            val topPinned = pinnedAnnouncements.first()
                            val extraCount = pinnedAnnouncements.size - 1
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(controlBg)
                                    .clickable { onOpenPinnedAnnouncements() }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("day_pinned_announcements_strip"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Pinned announcement",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (extraCount > 0) "Pinned · +$extraCount more" else "Pinned announcement",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = topPinned.title,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Open announcements",
                                    tint = textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // "Due today" quick chip when pending assignments are due today
                    if (dueTodayAssignmentsCount > 0 && selectedDate == LocalDate.now()) {
                        item(key = "day_due_today_chip") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(theme.examAccent.copy(alpha = if (theme.isDark) 0.22f else 0.13f))
                                        .clickable { onOpenDueTodayAssignments() }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("day_due_today_chip"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AssignmentLate,
                                        contentDescription = null,
                                        tint = theme.examAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "$dueTodayAssignmentsCount due today",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.examAccent
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "View assignments due today",
                                        tint = theme.examAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Event Day Banner (fest, competition, music, dance, sports, cultural)
                    if (taggedEvents.isNotEmpty()) {
                        item(key = "event_day_banner_$dateIso") {
                            Box(modifier = Modifier.padding(bottom = 12.dp)) {
                                EventDayBanner(
                                    taggedEvents = taggedEvents,
                                    theme = theme
                                )
                            }
                        }
                    }

                    // Now / Next Card (shown only on today, academic classes and tagged events)
                    if (selectedDate == LocalDate.now()) {
                        item(key = "now_next_card") {
                            Box(modifier = Modifier.padding(bottom = 12.dp)) {
                                NowCard(
                                    selectedDate = selectedDate,
                                    events = visibleAllEvents,
                                    onCardClick = onClassClick,
                                    holidays = holidays,
                                    showScheduledOnNoClassDays = showScheduledOnNoClassDays,
                                    overlayMetaByEventId = overlayMetaByEventId
                                )
                            }
                        }
                    }

                    // Event List or Empty State
                    if (events.isEmpty()) {
                        item(key = "empty_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(controlBg)
                                    .padding(vertical = 40.dp, horizontal = 24.dp)
                                    .testTag("empty_agenda_card"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(screenBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (dayHoliday != null) Icons.Default.EventBusy else Icons.Default.School,
                                            contentDescription = null,
                                            tint = textSecondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Text(
                                        text = "Nothing scheduled",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = textPrimary
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = if (dayHoliday != null) {
                                            "Enjoy your break or take time for self-study."
                                        } else {
                                            "Tap '+' below to schedule a session."
                                        },
                                        fontSize = 13.sp,
                                        color = textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(events, key = { _, item -> item.id }) { index, event ->
                            val hasConflict = remember(event, events) {
                                !event.isCancelled &&
                                    !FaTopicCodec.isFaEvent(event) &&
                                    events.any { other ->
                                        other.id != event.id &&
                                            !other.isCancelled &&
                                            !FaTopicCodec.isFaEvent(other) &&
                                            ConflictDetector.timesOverlap(
                                                other.startTime,
                                                other.endTime,
                                                event.startTime,
                                                event.endTime
                                            )
                                    }
                            }

                            DayAgendaCard(
                                event = event,
                                hasConflict = hasConflict,
                                onClick = onClassClick,
                                isFirst = index == 0,
                                isLast = index == events.lastIndex,
                                isInProgress = event.id == inProgressEventId,
                                pendingAssignmentCount = PendingAssignmentMarkerHelper.countPendingForEvent(
                                    event = event,
                                    pendingCounts = pendingAssignmentCounts
                                ),
                                overlayMeta = overlayMetaByEventId[event.id],
                                onEdit = onEditEvent,
                                onToggleCancel = onToggleCancelEvent,
                                onDelete = onDeleteEvent,
                                onViewSyllabus = onViewSyllabus
                            )
                        }
                    }
                }
            }
        }

        if (primaryEventTag != null && enableEventEffects && animationsEnabled) {
            EventDayEffectsOverlay(
                primaryTag = primaryEventTag,
                triggerKey = "${dateIso}_${primaryEventTag.wireName}",
                theme = theme
            )
        }
    }
}

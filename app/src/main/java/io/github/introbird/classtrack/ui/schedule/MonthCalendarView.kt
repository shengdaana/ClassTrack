package io.github.introbird.classtrack.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.timetable.DayPostingOverlay
import io.github.introbird.classtrack.domain.timetable.MonthGridCalculator
import io.github.introbird.classtrack.domain.timetable.MonthGridCell
import io.github.introbird.classtrack.domain.timetable.NoClassVisibilityHelper
import io.github.introbird.classtrack.domain.timetable.PendingAssignmentMarkerHelper
import io.github.introbird.classtrack.domain.timetable.PostingRange
import io.github.introbird.classtrack.domain.timetable.PostingRangeCalculator
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.common.HyperThemeDefaults
import io.github.introbird.classtrack.ui.schedule.components.EventCard
import io.github.introbird.classtrack.ui.schedule.components.HolidayBanner
import io.github.introbird.classtrack.ui.schedule.components.ScheduleHeader
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MonthCalendarView(
    selectedDate: LocalDate,
    allEvents: List<TimetableEvent>,
    holidays: List<AcademicHoliday>,
    showCancelledEvents: Boolean,
    selectedEventTypeFilter: EventType?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectEventTypeFilter: (EventType?) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToToday: () -> Unit,
    onSwitchViewMode: (CalendarViewMode) -> Unit,
    onClassClick: (TimetableEvent) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    pendingAssignmentCounts: Map<Pair<String, String>, Int> = emptyMap(),
    allAssignments: List<AssignmentItem> = emptyList(),
    assignmentPostedByMap: Map<String, String> = emptyMap(),
    onToggleAssignmentDone: ((AssignmentItem) -> Unit)? = null,
    onAssignmentClick: ((AssignmentItem) -> Unit)? = null,
    showScheduledOnNoClassDays: Boolean = false,
    onToggleShowScheduledOnNoClass: (() -> Unit)? = null,
    onEditEvent: ((TimetableEvent) -> Unit)? = null,
    onToggleCancelEvent: ((TimetableEvent) -> Unit)? = null,
    onDeleteEvent: ((TimetableEvent) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    showPostingsOverlay: Boolean = false,
    onToggleShowPostingsOverlay: (() -> Unit)? = null
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val todayTint = theme.surfaceVariantBg
    val selectedBg = theme.selectedDayPillBg
    val selectedFg = theme.selectedDayPillFg

    val currentMonth = remember(selectedDate) { YearMonth.from(selectedDate) }
    val today = remember { LocalDate.now() }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH) }
    val monthLabel = remember(currentMonth) { currentMonth.format(monthFormatter) }

    val gridRows = remember(
        currentMonth,
        allEvents,
        holidays,
        showCancelledEvents,
        selectedEventTypeFilter,
        searchQuery,
        showScheduledOnNoClassDays
    ) {
        MonthGridCalculator.buildMonthGrid(
            month = currentMonth,
            allEvents = allEvents,
            holidays = holidays,
            showCancelledEvents = showCancelledEvents,
            selectedEventTypeFilter = selectedEventTypeFilter,
            searchQuery = searchQuery,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
    }

    val selectedCellEvents = remember(
        selectedDate,
        allEvents,
        holidays,
        showCancelledEvents,
        selectedEventTypeFilter,
        searchQuery,
        showScheduledOnNoClassDays
    ) {
        val dateIso = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val filtered = MonthGridCalculator.filterEvents(
            events = allEvents.filter { it.date == dateIso },
            showCancelledEvents = showCancelledEvents,
            selectedEventTypeFilter = selectedEventTypeFilter,
            searchQuery = searchQuery
        ).sortedBy { it.startTime }
        NoClassVisibilityHelper.filterVisibleEvents(
            events = filtered,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
    }

    val selectedDateIso = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val dayHoliday = remember(holidays, selectedDateIso) {
        holidays.find { it.date == selectedDateIso }
    }
    val pendingAssignmentDates = remember(allAssignments) {
        PendingAssignmentMarkerHelper.buildPendingDates(allAssignments)
    }
    val monthDayAssignments = remember(allAssignments, selectedDateIso) {
        PendingAssignmentMarkerHelper.assignmentsForMonthDay(allAssignments, selectedDateIso)
    }
    val postingOverlay = remember(showPostingsOverlay, currentMonth, allEvents) {
        if (showPostingsOverlay) {
            PostingRangeCalculator.buildMonthOverlay(currentMonth, allEvents)
        } else {
            null
        }
    }

    var totalDrag by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .testTag("month_calendar_view")
    ) {
        ScheduleHeader(
            subtitle = monthLabel,
            selectedDate = selectedDate,
            currentViewMode = CalendarViewMode.MONTH,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            selectedEventTypeFilter = selectedEventTypeFilter,
            onSelectEventTypeFilter = onSelectEventTypeFilter,
            onSelectDate = onSelectDate,
            onSwitchViewMode = onSwitchViewMode,
            onOpenSettings = onOpenSettings
        )

        // Navigation row: < Month Year >   [Today]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .clickable { onPreviousMonth() }
                        .testTag("button_prev_month"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = monthLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .testTag("month_nav_label")
                )

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .clickable { onNextMonth() }
                        .testTag("button_next_month"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (onToggleShowPostingsOverlay != null) {
                val postingsCd = stringResource(R.string.month_postings_switch_cd)
                FilterChip(
                    selected = showPostingsOverlay,
                    onClick = onToggleShowPostingsOverlay,
                    label = {
                        Text(
                            text = stringResource(R.string.month_postings_switch),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (theme.isDark) 0.28f else 0.14f),
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        containerColor = controlBg,
                        labelColor = textPrimary
                    ),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .defaultMinSize(minHeight = 48.dp)
                        .semantics { contentDescription = postingsCd }
                        .testTag("month_postings_toggle")
                )
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(controlBg)
                    .clickable { onGoToToday() }
                    .padding(horizontal = 14.dp)
                    .testTag("button_month_today"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Today",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary
                )
            }
        }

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
                    .testTag("month_content_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // Monday-first rounded calendar card with swipe gesture
            item(key = "month_calendar_card") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(currentMonth) {
                            detectHorizontalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onDragEnd = {
                                    if (totalDrag > 60f) {
                                        onPreviousMonth()
                                    } else if (totalDrag < -60f) {
                                        onNextMonth()
                                    }
                                    totalDrag = 0f
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    totalDrag += dragAmount
                                }
                            )
                        },
                    shape = RoundedCornerShape(20.dp),
                    color = controlBg,
                    tonalElevation = 0.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayName ->
                                Text(
                                    text = dayName,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textSecondary
                                )
                            }
                        }

                        gridRows.forEach { weekRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                weekRow.forEach { cell ->
                                    MonthDayCell(
                                        cell = cell,
                                        isSelected = cell.date == selectedDate,
                                        isToday = cell.date == today,
                                        hasPendingAssignment = cell.date.toString() in pendingAssignmentDates,
                                        postingDay = postingOverlay?.byDate?.get(cell.date),
                                        theme = theme,
                                        selectedBg = selectedBg,
                                        selectedFg = selectedFg,
                                        todayTint = todayTint,
                                        textPrimary = textPrimary,
                                        textSecondary = textSecondary,
                                        onClick = { onSelectDate(cell.date) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (postingOverlay != null) {
                item(key = "month_postings_legend") {
                    MonthPostingsLegendCard(
                        ranges = postingOverlay.ranges,
                        unrecognizedCount = postingOverlay.unrecognizedRows.size,
                        highlightDate = today,
                        theme = theme
                    )
                }
            }

            // Selected Day Section Header
            item(key = "month_selected_day_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary,
                        modifier = Modifier.testTag("month_selected_day_title")
                    )
                    val activeCount = selectedCellEvents.count { !it.isCancelled }
                    Text(
                        text = "$activeCount ${if (activeCount == 1) "class" else "classes"}",
                        fontSize = 13.sp,
                        color = textSecondary
                    )
                }
            }

            if (dayHoliday != null) {
                item(key = "month_holiday_${dayHoliday.id}") {
                    HolidayBanner(
                        holiday = dayHoliday,
                        showScheduledOnNoClassDays = showScheduledOnNoClassDays,
                        onToggleShowScheduledClasses = onToggleShowScheduledOnNoClass
                    )
                }
            }

            if (selectedCellEvents.isEmpty()) {
                item(key = "month_empty_day") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(controlBg)
                            .padding(vertical = 32.dp, horizontal = 24.dp)
                            .testTag("empty_agenda_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(screenBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (dayHoliday != null) Icons.Default.EventBusy else Icons.Default.School,
                                    contentDescription = null,
                                    tint = textSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Nothing scheduled",
                                fontSize = 16.sp,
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
                items(selectedCellEvents, key = { it.id }) { event ->
                    val hasConflict = remember(event, selectedCellEvents) {
                        !event.isCancelled &&
                            !FaTopicCodec.isFaEvent(event) &&
                            selectedCellEvents.any { other ->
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
                    EventCard(
                        event = event,
                        hasConflict = hasConflict,
                        onClick = onClassClick,
                        pendingAssignmentCount = PendingAssignmentMarkerHelper.countPendingForEvent(
                            event = event,
                            pendingCounts = pendingAssignmentCounts
                        ),
                        onEdit = onEditEvent,
                        onToggleCancel = onToggleCancelEvent,
                        onDelete = onDeleteEvent
                    )
                }
            }

            if (monthDayAssignments.dueToday.isNotEmpty()) {
                item(key = "month_due_today_header") {
                    Text(
                        text = "Due today",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textSecondary,
                        modifier = Modifier
                            .padding(start = 4.dp, top = 6.dp)
                            .testTag("month_due_today_header")
                    )
                }
                items(monthDayAssignments.dueToday, key = { "due_${it.id}" }) { item ->
                    val postedBy = if (AssignmentFeedParser.isFeedAssignment(item)) {
                        assignmentPostedByMap[item.id] ?: "Faculty"
                    } else {
                        null
                    }
                    MonthDayAssignmentCard(
                        item = item,
                        postedBy = postedBy,
                        theme = theme,
                        onToggleDone = { onToggleAssignmentDone?.invoke(item) },
                        onClick = { onAssignmentClick?.invoke(item) },
                        modifier = Modifier.testTag("month_due_assignment_${item.id}")
                    )
                }
            }

            if (monthDayAssignments.givenToday.isNotEmpty()) {
                item(key = "month_given_today_header") {
                    Text(
                        text = "Given today",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textSecondary,
                        modifier = Modifier
                            .padding(start = 4.dp, top = 6.dp)
                            .testTag("month_given_today_header")
                    )
                }
                items(monthDayAssignments.givenToday, key = { "given_${it.id}" }) { item ->
                    val postedBy = if (AssignmentFeedParser.isFeedAssignment(item)) {
                        assignmentPostedByMap[item.id] ?: "Faculty"
                    } else {
                        null
                    }
                    MonthDayAssignmentCard(
                        item = item,
                        postedBy = postedBy,
                        theme = theme,
                        onToggleDone = { onToggleAssignmentDone?.invoke(item) },
                        onClick = { onAssignmentClick?.invoke(item) },
                        modifier = Modifier.testTag("month_given_assignment_${item.id}")
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun MonthDayAssignmentCard(
    item: AssignmentItem,
    postedBy: String?,
    theme: AppThemeSpec,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val subjectStyle = remember(item.subject, theme) {
        EventColorHelper.getColorStyleForSubject(item.subject, theme)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (item.isDone) Modifier.alpha(0.55f) else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .background(theme.surfaceBg)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = item.isDone,
            onCheckedChange = { onToggleDone() },
            colors = HyperThemeDefaults.checkboxColors(),
            modifier = Modifier.testTag("month_assignment_checkbox_${item.id}")
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(subjectStyle.baseColor)
                )
                Text(
                    text = item.subject,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subjectStyle.titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!postedBy.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(subjectStyle.containerColor)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("month_assignment_from_${item.id}")
                    ) {
                        Text(
                            text = "From $postedBy",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = subjectStyle.titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.text,
                fontSize = 14.5.sp,
                color = if (item.isDone) theme.textSecondary else theme.textPrimary,
                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.deadline.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Due ${item.deadline}",
                    fontSize = 11.5.sp,
                    color = theme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun MonthPostingsLegendCard(
    ranges: List<PostingRange>,
    unrecognizedCount: Int,
    highlightDate: LocalDate,
    theme: AppThemeSpec
) {
    val rangeDateFormatter = remember { DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = theme.surfaceBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("month_postings_legend_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.month_postings_legend_title),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textSecondary
            )

            if (ranges.isEmpty()) {
                Text(
                    text = stringResource(R.string.month_postings_none),
                    fontSize = 13.sp,
                    color = theme.textSecondary
                )
            } else {
                ranges.forEach { range ->
                    val style = EventColorHelper.getColorStyleForSubject(range.subject, theme)
                    val isActive = range.contains(highlightDate)
                    val dateLabel = if (range.startDate == range.endDate) {
                        range.startDate.format(rangeDateFormatter)
                    } else {
                        "${range.startDate.format(rangeDateFormatter)} – ${range.endDate.format(rangeDateFormatter)}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) style.containerColor.copy(alpha = 0.55f) else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(style.titleColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = range.subject,
                            fontSize = 13.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = theme.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = dateLabel,
                            fontSize = 12.sp,
                            color = theme.textSecondary
                        )
                        if (isActive) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(style.titleColor)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.month_postings_active),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = style.containerColor
                                )
                            }
                        }
                    }
                }
            }

            if (unrecognizedCount > 0) {
                Text(
                    text = stringResource(R.string.month_postings_unrecognized, unrecognizedCount),
                    fontSize = 11.5.sp,
                    color = theme.textSecondary
                )
            }
        }
    }
}

@Composable
private fun MonthDayCell(
    cell: MonthGridCell,
    isSelected: Boolean,
    isToday: Boolean,
    hasPendingAssignment: Boolean,
    postingDay: DayPostingOverlay?,
    theme: AppThemeSpec,
    selectedBg: Color,
    selectedFg: Color,
    todayTint: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeEvents = cell.dayEvents.filter { !it.isCancelled }
    val displayEvents = activeEvents.ifEmpty { cell.dayEvents }
    val visibleDots = displayEvents.take(3)
    val hasOverflow = displayEvents.size > 3

    val postingStyle = postingDay?.let {
        EventColorHelper.getColorStyleForSubject(it.primary.subject, theme)
    }

    val numberColor = when {
        isSelected -> selectedFg
        postingStyle != null && cell.isCurrentMonth -> postingStyle.titleColor
        cell.isCurrentMonth -> textPrimary
        else -> textSecondary.copy(alpha = 0.38f)
    }

    val cellBg = when {
        isSelected -> selectedBg
        postingStyle != null -> postingStyle.containerColor.copy(alpha = if (cell.isCurrentMonth) 0.72f else 0.32f)
        isToday -> todayTint
        else -> Color.Transparent
    }

    val borderModifier = if (postingDay?.isChangeDay == true && postingStyle != null && !isSelected) {
        Modifier.border(1.5.dp, postingStyle.titleColor, RoundedCornerShape(14.dp))
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cellBg)
            .then(borderModifier)
            .clickable { onClick() }
            .testTag("month_cell_${cell.date}"),
        contentAlignment = Alignment.Center
    ) {
        // Subtle pending assignment indicator in top left
        if (hasPendingAssignment) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 5.dp, start = 5.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) selectedFg else MaterialTheme.colorScheme.primary)
                    .testTag("month_assignment_dot_${cell.date}")
            )
        }

        // Amber holiday dot in top right
        if (cell.holiday != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(theme.holidayAccent)
                    .testTag("month_holiday_dot_${cell.date}")
            )
        }

        // Confirmed Phase 1 choice: overlap badge "+1" (or "+N") when two or more postings overlap
        if (postingDay != null && postingDay.extraCount > 0) {
            Text(
                text = "+${postingDay.extraCount}",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) selectedFg else (postingStyle?.titleColor ?: textPrimary),
                lineHeight = 9.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 3.dp)
                    .testTag("month_posting_overlap_${cell.date}")
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                fontSize = 13.5.sp,
                fontWeight = if (isSelected || isToday || postingDay?.isChangeDay == true) FontWeight.Bold else FontWeight.Medium,
                color = numberColor
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleDots.forEach { ev ->
                    val dotColor = if (isSelected) {
                        selectedFg.copy(alpha = 0.85f)
                    } else {
                        EventColorHelper.getColorStyle(ev, theme).titleColor
                    }
                    Box(
                        modifier = Modifier
                            .size(4.5.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
                if (hasOverflow) {
                    Text(
                        text = "+",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) selectedFg else textSecondary,
                        lineHeight = 9.sp
                    )
                }
            }
        }
    }
}

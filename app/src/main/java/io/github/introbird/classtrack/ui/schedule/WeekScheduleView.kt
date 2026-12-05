package io.github.introbird.classtrack.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.TimeSlotRow
import io.github.introbird.classtrack.domain.timetable.WeekGridCalculator
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.schedule.components.ScheduleHeader
import io.github.introbird.classtrack.ui.schedule.components.SlotOverflowSheet
import io.github.introbird.classtrack.ui.schedule.components.WeekListView
import io.github.introbird.classtrack.ui.schedule.components.WeekSlotGrid
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate

private data class OverflowSlotSelection(
    val date: LocalDate,
    val slot: TimeSlotRow,
    val events: List<TimetableEvent>
)

@Composable
fun WeekScheduleView(
    selectedDate: LocalDate,
    allEvents: List<TimetableEvent>,
    holidays: List<AcademicHoliday>,
    weekLayoutMode: WeekLayoutMode,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedEventTypeFilter: EventType?,
    onSelectEventTypeFilter: (EventType?) -> Unit,
    showCancelledEvents: Boolean,
    onSelectDate: (LocalDate) -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onSwipeWeek: (Int) -> Unit,
    onGoToToday: () -> Unit,
    onSetWeekLayoutMode: (WeekLayoutMode) -> Unit,
    onSwitchViewMode: (CalendarViewMode) -> Unit,
    onClassClick: (TimetableEvent) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    showScheduledOnNoClassDays: Boolean = false,
    onToggleShowScheduledOnNoClass: (() -> Unit)? = null,
    overlayMetaByEventId: Map<String, OverlayEventMeta> = emptyMap(),
    onEditEvent: ((TimetableEvent) -> Unit)? = null,
    onToggleCancelEvent: ((TimetableEvent) -> Unit)? = null,
    onDeleteEvent: ((TimetableEvent) -> Unit)? = null,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val selectedPillBg = theme.primaryBtnBg
    val selectedPillContent = theme.primaryBtnFg
    val toggleTrackBg = theme.surfaceVariantBg

    val today = remember { LocalDate.now() }
    val weekModel = remember(
        selectedDate,
        allEvents,
        holidays,
        showCancelledEvents,
        selectedEventTypeFilter,
        searchQuery,
        showScheduledOnNoClassDays
    ) {
        WeekGridCalculator.buildWeekGridModel(
            selectedDate = selectedDate,
            allEvents = allEvents,
            holidays = holidays,
            showCancelledEvents = showCancelledEvents,
            selectedEventTypeFilter = selectedEventTypeFilter,
            searchQuery = searchQuery,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
    }
    val rangeLabel = remember(weekModel.days) {
        WeekGridCalculator.formatWeekRangeSubtitle(weekModel.days)
    }

    var overflowSelection by remember { mutableStateOf<OverflowSlotSelection?>(null) }
    var totalDrag by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .testTag("week_schedule_view")
    ) {
        ScheduleHeader(
            subtitle = rangeLabel,
            selectedDate = selectedDate,
            currentViewMode = CalendarViewMode.WEEK,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            selectedEventTypeFilter = selectedEventTypeFilter,
            onSelectEventTypeFilter = onSelectEventTypeFilter,
            onSelectDate = onSelectDate,
            onSwitchViewMode = onSwitchViewMode,
            onOpenSettings = onOpenSettings
        )

        // Navigation row: < range >   [Today]  [Grid | List]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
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
                        .clickable { onPreviousWeek() }
                        .testTag("button_prev_week"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous week",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = rangeLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .weight(1f, fill = false)
                        .testTag("week_nav_range_label")
                )

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .clickable { onNextWeek() }
                        .testTag("button_next_week"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next week",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // "Today" pill
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .defaultMinSize(minWidth = 56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(controlBg)
                    .clickable { onGoToToday() }
                    .padding(horizontal = 12.dp)
                    .testTag("button_week_today"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Today",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Grid / List two-option toggle
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(toggleTrackBg)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val isGrid = weekLayoutMode == WeekLayoutMode.GRID
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (isGrid) selectedPillBg else Color.Transparent)
                        .clickable { onSetWeekLayoutMode(WeekLayoutMode.GRID) }
                        .testTag("toggle_week_layout_grid"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GridView,
                        contentDescription = "Grid view",
                        tint = if (isGrid) selectedPillContent else textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 30.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (!isGrid) selectedPillBg else Color.Transparent)
                        .clickable { onSetWeekLayoutMode(WeekLayoutMode.LIST) }
                        .testTag("toggle_week_layout_list"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "List view",
                        tint = if (!isGrid) selectedPillContent else textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        val hasUniversityNoClassInWeek = remember(weekModel.holidaysByDate) {
            weekModel.holidaysByDate.values.any { it.holidayType == HolidayType.UNIVERSITY }
        }
        if (hasUniversityNoClassInWeek && onToggleShowScheduledOnNoClass != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.holidayAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                        .clickable { onToggleShowScheduledOnNoClass() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("btn_toggle_noclass_classes"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showScheduledOnNoClassDays) "Hide no-class schedule" else "Show no-class schedule",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.holidayAccent
                    )
                }
            }
        }

        // Swipeable content area (Grid or List)
        HyperPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(weekModel.weekStart) {
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onDragEnd = {
                                if (totalDrag > 60f) {
                                    onSwipeWeek(-1)
                                } else if (totalDrag < -60f) {
                                    onSwipeWeek(1)
                                }
                                totalDrag = 0f
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                            }
                        )
                    }
            ) {
                when (weekLayoutMode) {
                    WeekLayoutMode.GRID -> {
                        WeekSlotGrid(
                            model = weekModel,
                            today = today,
                            onDayHeaderClick = { date ->
                                onSelectDate(date)
                                onSwitchViewMode(CalendarViewMode.DAY)
                            },
                            onClassClick = onClassClick,
                            onOverflowCellClick = { date, slot, events ->
                                overflowSelection = OverflowSlotSelection(date, slot, events)
                            },
                            onEditEvent = onEditEvent,
                            onToggleCancelEvent = onToggleCancelEvent,
                            onDeleteEvent = onDeleteEvent
                        )
                    }
                    WeekLayoutMode.LIST -> {
                        WeekListView(
                            model = weekModel,
                            today = today,
                            onDayHeaderClick = { date ->
                                onSelectDate(date)
                                onSwitchViewMode(CalendarViewMode.DAY)
                            },
                            onClassClick = onClassClick,
                            overlayMetaByEventId = overlayMetaByEventId,
                            onEditEvent = onEditEvent,
                            onToggleCancelEvent = onToggleCancelEvent,
                            onDeleteEvent = onDeleteEvent
                        )
                    }
                }
            }
        }
    }

    overflowSelection?.let { selection ->
        SlotOverflowSheet(
            date = selection.date,
            slot = selection.slot,
            events = selection.events,
            onSelectEvent = { chosen ->
                overflowSelection = null
                onClassClick(chosen)
            },
            onDismiss = { overflowSelection = null }
        )
    }
}

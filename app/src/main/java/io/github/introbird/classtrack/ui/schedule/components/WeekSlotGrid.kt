package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.timetable.SubjectShortNames
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.domain.timetable.TimeSlotRow
import io.github.introbird.classtrack.domain.timetable.WeekGridModel
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun WeekSlotGrid(
    model: WeekGridModel,
    today: LocalDate,
    onDayHeaderClick: (LocalDate) -> Unit,
    onClassClick: (TimetableEvent) -> Unit,
    onOverflowCellClick: (LocalDate, TimeSlotRow, List<TimetableEvent>) -> Unit,
    modifier: Modifier = Modifier,
    onEditEvent: ((TimetableEvent) -> Unit)? = null,
    onToggleCancelEvent: ((TimetableEvent) -> Unit)? = null,
    onDeleteEvent: ((TimetableEvent) -> Unit)? = null
) {
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val holidayAccent = theme.holidayAccent
    val todayHeaderTint = if (theme.isDark) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    }
    val emptyBg = theme.screenBg

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("week_slot_grid")
    ) {
        // Column headers: left narrow gutter + Mon..Sat (or Mon..Sun)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.width(42.dp))

            model.days.forEach { day ->
                val isToday = day == today
                val hasHoliday = model.holidaysByDate.containsKey(day)
                val dayLetter = when (day.dayOfWeek) {
                    DayOfWeek.MONDAY -> "Mon"
                    DayOfWeek.TUESDAY -> "Tue"
                    DayOfWeek.WEDNESDAY -> "Wed"
                    DayOfWeek.THURSDAY -> "Thu"
                    DayOfWeek.FRIDAY -> "Fri"
                    DayOfWeek.SATURDAY -> "Sat"
                    DayOfWeek.SUNDAY -> "Sun"
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isToday) todayHeaderTint else Color.Transparent)
                        .clickable { onDayHeaderClick(day) }
                        .padding(vertical = 6.dp)
                        .testTag("week_col_header_$day"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = dayLetter,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isToday) MaterialTheme.colorScheme.primary else textSecondary
                    )
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = day.dayOfMonth.toString(),
                        fontSize = 14.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isToday) MaterialTheme.colorScheme.primary else textPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    if (hasHoliday) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(holidayAccent)
                                .testTag("week_col_holiday_dot_$day")
                        )
                    } else {
                        Spacer(modifier = Modifier.size(5.dp))
                    }
                }
            }
        }

        if (model.slots.isEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("week_slot_grid_empty_scroll"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp)
            ) {
                item(key = "week_empty_item") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(controlBg)
                            .padding(vertical = 40.dp, horizontal = 24.dp)
                            .testTag("week_empty_state"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(emptyBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.School,
                                    contentDescription = null,
                                    tint = textSecondary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Nothing scheduled this week",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Switch weeks or tap '+' below to add a session.",
                                fontSize = 13.sp,
                                color = textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        } else {
            val rowHeight = if (model.slots.size <= 4) 78.dp else 70.dp
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("week_slot_grid_rows"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(model.slots, key = { "${it.startTime}_${it.endTime}" }) { slot ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight)
                            .testTag("week_slot_row_${slot.startTime}"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Narrow left startTime column (2 lines compact AM/PM when in 12h mode)
                        Text(
                            text = TimeFormatHelper.formatCompactGridTime(slot.startTime, use24Hour),
                            fontSize = if (use24Hour) 11.sp else 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = textSecondary,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(42.dp)
                                .padding(end = 2.dp)
                        )

                        model.days.forEach { day ->
                            val cellEvents = model.cells[day to slot].orEmpty()
                            if (cellEvents.isEmpty()) {
                                // Empty cells are blank (no tile, non-interactive)
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(rowHeight)
                                )
                            } else {
                                WeekGridTile(
                                    day = day,
                                    slot = slot,
                                    events = cellEvents,
                                    theme = theme,
                                    onClick = {
                                        if (cellEvents.size > 1) {
                                            onOverflowCellClick(day, slot, cellEvents)
                                        } else {
                                            onClassClick(cellEvents.first())
                                        }
                                    },
                                    onOpenPrimary = { onClassClick(cellEvents.first()) },
                                    onEdit = onEditEvent,
                                    onToggleCancel = onToggleCancelEvent,
                                    onDelete = onDeleteEvent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(rowHeight)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeekGridTile(
    day: LocalDate,
    slot: TimeSlotRow,
    events: List<TimetableEvent>,
    theme: AppThemeSpec,
    onClick: () -> Unit,
    onOpenPrimary: () -> Unit,
    onEdit: ((TimetableEvent) -> Unit)?,
    onToggleCancel: ((TimetableEvent) -> Unit)?,
    onDelete: ((TimetableEvent) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val first = events.first()
    val haptic = LocalHapticFeedback.current
    val style = EventColorHelper.getColorStyle(first, theme)
    val shortTitle = SubjectShortNames.shortName(first.displaySubject(style.isPosting))
    val extraCount = events.size - 1
    val badgeBg = theme.surfaceVariantBg
    var showMenu by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (first.isCancelled) Modifier.alpha(0.5f) else Modifier)
                .clip(RoundedCornerShape(14.dp))
                .background(style.containerColor)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        if (onEdit != null && onToggleCancel != null && onDelete != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showMenu = true
                        }
                    }
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .testTag("week_cell_${day}_${slot.startTime}")
        ) {
            val showVenue = maxHeight >= 58.dp && !first.venue.isNullOrBlank()

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = shortTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 13.sp,
                    color = style.titleColor,
                    textDecoration = if (first.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = if (showVenue) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )

                if (showVenue) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = first.venue.orEmpty(),
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        color = style.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val assessmentEvent = events.firstOrNull { FaTopicCodec.isFaEvent(it) || it.eventType == EventType.EXAM }
            if (extraCount > 0 || assessmentEvent != null) {
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (assessmentEvent != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(style.titleColor)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .testTag("week_cell_fa_badge_${day}_${slot.startTime}")
                        ) {
                            Text(
                                text = assessmentEvent.examBadgeLabel(),
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = style.containerColor
                            )
                        }
                    }
                    if (extraCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeBg.copy(alpha = 0.85f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                .testTag("week_cell_overflow_badge_${day}_${slot.startTime}")
                        ) {
                            Text(
                                text = "+$extraCount",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = style.titleColor
                            )
                        }
                    }
                }
            }
        }

        if (onEdit != null && onToggleCancel != null && onDelete != null) {
            EventQuickActionMenu(
                expanded = showMenu,
                event = first,
                onDismiss = { showMenu = false },
                onOpen = { onOpenPrimary() },
                onEdit = onEdit,
                onToggleCancel = onToggleCancel,
                onDelete = onDelete
            )
        }
    }
}

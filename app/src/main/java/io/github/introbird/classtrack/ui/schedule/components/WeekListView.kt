package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventBusy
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.domain.timetable.WeekGridModel
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class WeekListDaySection(
    val date: LocalDate,
    val events: List<TimetableEvent>,
    val holiday: AcademicHoliday?
)

@Composable
fun WeekListView(
    model: WeekGridModel,
    today: LocalDate,
    onDayHeaderClick: (LocalDate) -> Unit,
    onClassClick: (TimetableEvent) -> Unit,
    modifier: Modifier = Modifier,
    overlayMetaByEventId: Map<String, OverlayEventMeta> = emptyMap(),
    onEditEvent: ((TimetableEvent) -> Unit)? = null,
    onToggleCancelEvent: ((TimetableEvent) -> Unit)? = null,
    onDeleteEvent: ((TimetableEvent) -> Unit)? = null
) {
    val theme = LocalAppTheme.current
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val emptyBg = theme.screenBg
    val holidayAccent = theme.holidayAccent

    // Hide empty days except holidays (confirmed UX rule)
    val sections = remember(model) {
        (0L..6L).mapNotNull { offset ->
            val day = model.weekStart.plusDays(offset)
            val dayEvents = model.eventsByDate[day].orEmpty()
            val holiday = model.holidaysByDate[day]
            if (dayEvents.isNotEmpty() || holiday != null) {
                WeekListDaySection(date = day, events = dayEvents, holiday = holiday)
            } else {
                null
            }
        }
    }

    val headerFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH) }

    if (sections.isEmpty()) {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .testTag("week_list_view"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp)
        ) {
            item(key = "week_list_empty_item") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(controlBg)
                        .padding(vertical = 40.dp, horizontal = 24.dp)
                        .testTag("week_list_empty_state"),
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
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .testTag("week_list_view"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sections.forEach { section ->
                item(key = "header_${section.date}") {
                    val isToday = section.date == today
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onDayHeaderClick(section.date) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("week_list_day_header_${section.date}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = section.date.format(headerFormatter),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isToday) MaterialTheme.colorScheme.primary else textPrimary
                            )
                            if (isToday) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Today",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        if (section.holiday != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(holidayAccent)
                                )
                                Text(
                                    text = section.holiday.holidayName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = holidayAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (section.holiday != null && section.events.isEmpty()) {
                    item(key = "holiday_card_${section.date}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(holidayAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventBusy,
                                contentDescription = "Holiday",
                                tint = holidayAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = section.holiday.holidayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = textPrimary
                            )
                        }
                    }
                }

                items(section.events, key = { it.id }) { event ->
                    CompactWeekListEventRow(
                        event = event,
                        theme = theme,
                        overlayMeta = overlayMetaByEventId[event.id],
                        onClick = { onClassClick(event) },
                        onEdit = onEditEvent,
                        onToggleCancel = onToggleCancelEvent,
                        onDelete = onDeleteEvent
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactWeekListEventRow(
    event: TimetableEvent,
    theme: AppThemeSpec,
    overlayMeta: OverlayEventMeta?,
    onClick: () -> Unit,
    onEdit: ((TimetableEvent) -> Unit)?,
    onToggleCancel: ((TimetableEvent) -> Unit)?,
    onDelete: ((TimetableEvent) -> Unit)?
) {
    val style = EventColorHelper.getColorStyle(event, theme)
    val use24Hour = LocalUse24HourFormat.current
    val eventTag = remember(event) { EventTagHelper.resolveTag(event) }
    val formattedStart = remember(event.startTime, use24Hour) {
        TimeFormatHelper.formatTime(event.startTime, use24Hour)
    }
    val haptic = LocalHapticFeedback.current
    var showMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .then(if (event.isCancelled) Modifier.alpha(0.5f) else Modifier)
                .clip(RoundedCornerShape(16.dp))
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
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("week_list_event_${event.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formattedStart,
                fontSize = if (use24Hour) 13.sp else 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = style.titleColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.width(if (use24Hour) 46.dp else 58.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = SubjectVisualHelper.iconForEvent(event),
                        contentDescription = null,
                        tint = style.titleColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = event.displaySubject(style.isPosting),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = style.titleColor,
                        textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (eventTag != null) {
                        EventTagPill(
                            tag = eventTag,
                            textColor = style.titleColor,
                            backgroundColor = style.titleColor.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("week_list_tag_badge_${event.id}")
                        )
                    }
                    if (style.isPosting) {
                        PostingBadgePill(
                            textColor = style.titleColor,
                            modifier = Modifier.testTag("week_list_posting_badge_${event.id}")
                        )
                    }
                    if (FaTopicCodec.isFaEvent(event) || event.eventType == EventType.EXAM) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(style.titleColor)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("week_list_fa_badge_${event.id}")
                        ) {
                            Text(
                                text = event.examBadgeLabel(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = style.containerColor
                            )
                        }
                    }
                }
                val replacesSub = overlayMeta?.replacesSubject?.takeIf { it.isNotBlank() }
                val secondaryLine = listOfNotNull(
                    event.venue?.takeIf { it.isNotBlank() },
                    replacesSub?.let { "Replaces $it" }
                ).joinToString(" · ")
                if (secondaryLine.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = secondaryLine,
                        fontSize = 12.sp,
                        color = style.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (onEdit != null && onToggleCancel != null && onDelete != null) {
            EventQuickActionMenu(
                expanded = showMenu,
                event = event,
                onDismiss = { showMenu = false },
                onOpen = { onClick() },
                onEdit = onEdit,
                onToggleCancel = onToggleCancel,
                onDelete = onDelete
            )
        }
    }
}

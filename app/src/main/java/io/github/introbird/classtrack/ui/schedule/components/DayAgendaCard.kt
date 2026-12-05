package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.SubjectGradientBanner
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.AgendaStyle
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAgendaStyle
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalShowSubjectBanners
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import io.github.introbird.classtrack.ui.theme.ResolvedEventStyle

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DayAgendaCard(
    event: TimetableEvent,
    hasConflict: Boolean,
    onClick: (TimetableEvent) -> Unit,
    modifier: Modifier = Modifier,
    isFirst: Boolean = false,
    isLast: Boolean = false,
    isInProgress: Boolean = false,
    pendingAssignmentCount: Int = 0,
    overlayMeta: OverlayEventMeta? = null,
    onEdit: ((TimetableEvent) -> Unit)? = null,
    onToggleCancel: ((TimetableEvent) -> Unit)? = null,
    onDelete: ((TimetableEvent) -> Unit)? = null,
    onViewSyllabus: ((TimetableEvent) -> Unit)? = null,
    agendaStyleOverride: AgendaStyle? = null
) {
    val theme = LocalAppTheme.current
    val agendaStyle = agendaStyleOverride ?: LocalAgendaStyle.current
    val use24Hour = LocalUse24HourFormat.current
    val showSubjectBanners = LocalShowSubjectBanners.current
    val haptic = LocalHapticFeedback.current
    val style = remember(event, theme) { theme.styleForEvent(event) }
    var showQuickMenu by remember { mutableStateOf(false) }

    val inlineTimeRange = remember(event.startTime, event.endTime, use24Hour) {
        TimeFormatHelper.formatCompactTimeRange(event.startTime, event.endTime, use24Hour)
    }
    val eventTag = remember(event) { EventTagHelper.resolveTag(event) }
    val isAssessment = event.eventType == EventType.EXAM || FaTopicCodec.isFaEvent(event)
    val (decodedTitle, decodedSyllabus) = remember(event.topic, isAssessment) {
        if (isAssessment) FaTopicCodec.decode(event.topic) else ("" to "")
    }
    val displaySubject = remember(event.subject, style.isPosting) {
        event.displaySubject(style.isPosting)
    }
    val nowAccent = remember(event, theme, isInProgress) {
        if (isInProgress && !event.isCancelled) theme.nowHighlightAccent(event) else null
    }

    val openQuickMenuOrNull: (() -> Unit)? = remember(onEdit, onToggleCancel, onDelete, event) {
        if (onEdit != null && onToggleCancel != null && onDelete != null) {
            {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showQuickMenu = true
            }
        } else {
            null
        }
    }

    when (agendaStyle) {
        AgendaStyle.ICON_TIMELINE -> {
            IconTimelineAgendaItem(
                event = event,
                theme = theme,
                style = style,
                displaySubject = displaySubject,
                inlineTimeRange = inlineTimeRange,
                hasConflict = hasConflict,
                isFirst = isFirst,
                isLast = isLast,
                nowAccent = nowAccent,
                pendingAssignmentCount = pendingAssignmentCount,
                overlayMeta = overlayMeta,
                eventTag = eventTag,
                isAssessment = isAssessment,
                decodedTitle = decodedTitle,
                decodedSyllabus = decodedSyllabus,
                showSubjectBanners = showSubjectBanners,
                onClick = { onClick(event) },
                onLongClick = openQuickMenuOrNull,
                onViewSyllabus = onViewSyllabus,
                modifier = modifier
            )
        }

        AgendaStyle.ACCENT_BAR -> {
            AccentBarAgendaItem(
                event = event,
                theme = theme,
                style = style,
                displaySubject = displaySubject,
                inlineTimeRange = inlineTimeRange,
                hasConflict = hasConflict,
                isLast = isLast,
                nowAccent = nowAccent,
                pendingAssignmentCount = pendingAssignmentCount,
                overlayMeta = overlayMeta,
                eventTag = eventTag,
                isAssessment = isAssessment,
                decodedTitle = decodedTitle,
                decodedSyllabus = decodedSyllabus,
                onClick = { onClick(event) },
                onLongClick = openQuickMenuOrNull,
                onViewSyllabus = onViewSyllabus,
                modifier = modifier
            )
        }
    }

    if (onEdit != null && onToggleCancel != null && onDelete != null) {
        EventQuickActionMenu(
            expanded = showQuickMenu,
            event = event,
            onDismiss = { showQuickMenu = false },
            onOpen = onClick,
            onEdit = onEdit,
            onToggleCancel = onToggleCancel,
            onDelete = onDelete
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IconTimelineAgendaItem(
    event: TimetableEvent,
    theme: AppThemeSpec,
    style: ResolvedEventStyle,
    displaySubject: String,
    inlineTimeRange: String,
    hasConflict: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    nowAccent: Color?,
    pendingAssignmentCount: Int,
    overlayMeta: OverlayEventMeta?,
    eventTag: io.github.introbird.classtrack.domain.timetable.EventTag?,
    isAssessment: Boolean,
    decodedTitle: String,
    decodedSyllabus: String,
    showSubjectBanners: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onViewSyllabus: ((TimetableEvent) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val circleColors = remember(event, theme) { theme.agendaCircleColorsFor(event) }
    val matchedIcon = remember(event.subject, event.topic) {
        SubjectVisualHelper.iconOrNullForEvent(event)
    }
    val fallbackInitial = remember(displaySubject) {
        SubjectVisualHelper.fallbackInitialForSubject(displaySubject)
    }
    val (pillBg, pillFg) = remember(style, theme) {
        theme.agendaTypePillColors(style, AgendaStyle.ICON_TIMELINE)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .testTag("event_item_row_${event.id}"),
        verticalAlignment = Alignment.Top
    ) {
        // Left timeline rail (~42dp)
        Column(
            modifier = Modifier
                .width(42.dp)
                .fillMaxHeight()
                .testTag("agenda_icon_rail_${event.id}"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isFirst) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(6.dp)
                        .background(theme.outlineVariantColor)
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .then(
                        if (nowAccent != null) {
                            Modifier
                                .border(width = 2.dp, color = nowAccent, shape = CircleShape)
                                .testTag("agenda_in_progress_ring_${event.id}")
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .then(if (event.isCancelled) Modifier.alpha(0.55f) else Modifier)
                        .clip(CircleShape)
                        .background(circleColors.backgroundColor)
                        .testTag("agenda_icon_circle_${event.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (matchedIcon != null) {
                        Icon(
                            imageVector = matchedIcon,
                            contentDescription = null,
                            tint = circleColors.foregroundColor,
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("agenda_icon_glyph_${event.id}")
                        )
                    } else {
                        Text(
                            text = fallbackInitial,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = circleColors.foregroundColor,
                            modifier = Modifier.testTag("agenda_icon_letter_${event.id}")
                        )
                    }
                }
            }

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(theme.outlineVariantColor)
                        .testTag("agenda_timeline_line_${event.id}")
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (!isLast) 10.dp else 0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (event.isCancelled) Modifier.alpha(0.55f) else Modifier)
                    .clip(RoundedCornerShape(18.dp))
                    .background(style.containerColor)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                    .testTag("event_card_${event.id}")
            ) {
                if (showSubjectBanners) {
                    SubjectGradientBanner(
                        event = event,
                        theme = theme,
                        iconSize = 52.dp,
                        softTintOnly = true,
                        modifier = Modifier.matchParentSize()
                    )
                }

                AgendaCardInnerContent(
                    event = event,
                    displaySubject = displaySubject,
                    isPosting = style.isPosting,
                    titleColor = style.titleColor,
                    secondaryColor = style.secondaryTextColor,
                    badgeContentColor = style.titleColor,
                    pillBg = pillBg,
                    pillFg = pillFg,
                    inlineTimeRange = inlineTimeRange,
                    hasConflict = hasConflict,
                    pendingAssignmentCount = pendingAssignmentCount,
                    overlayMeta = overlayMeta,
                    eventTag = eventTag,
                    isAssessment = isAssessment,
                    decodedTitle = decodedTitle,
                    decodedSyllabus = decodedSyllabus,
                    onClick = onClick,
                    onViewSyllabus = onViewSyllabus,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccentBarAgendaItem(
    event: TimetableEvent,
    theme: AppThemeSpec,
    style: ResolvedEventStyle,
    displaySubject: String,
    inlineTimeRange: String,
    hasConflict: Boolean,
    isLast: Boolean,
    nowAccent: Color?,
    pendingAssignmentCount: Int,
    overlayMeta: OverlayEventMeta?,
    eventTag: io.github.introbird.classtrack.domain.timetable.EventTag?,
    isAssessment: Boolean,
    decodedTitle: String,
    decodedSyllabus: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onViewSyllabus: ((TimetableEvent) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val barColor = remember(event, theme, nowAccent) {
        when {
            event.isCancelled -> theme.cancelledAccentBarColor()
            nowAccent != null -> nowAccent
            else -> theme.agendaAccentBarColorFor(event)
        }
    }
    val (pillBg, pillFg) = remember(style, theme) {
        theme.agendaTypePillColors(style, AgendaStyle.ACCENT_BAR)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = if (!isLast) 12.dp else 0.dp)
            .testTag("event_item_row_${event.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .then(if (event.isCancelled) Modifier.alpha(0.55f) else Modifier)
                .clip(RoundedCornerShape(16.dp))
                .background(theme.surfaceContainerColor)
                .then(
                    if (nowAccent != null) {
                        Modifier
                            .border(width = 1.5.dp, color = nowAccent, shape = RoundedCornerShape(16.dp))
                            .testTag("agenda_in_progress_bar_${event.id}")
                    } else {
                        Modifier
                    }
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag("event_card_${event.id}")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .fillMaxHeight()
                        .background(barColor)
                        .testTag("agenda_accent_bar_${event.id}")
                )

                AgendaCardInnerContent(
                    event = event,
                    displaySubject = displaySubject,
                    isPosting = style.isPosting,
                    titleColor = theme.textPrimary,
                    secondaryColor = theme.textSecondary,
                    badgeContentColor = theme.textPrimary,
                    pillBg = pillBg,
                    pillFg = pillFg,
                    inlineTimeRange = inlineTimeRange,
                    hasConflict = hasConflict,
                    pendingAssignmentCount = pendingAssignmentCount,
                    overlayMeta = overlayMeta,
                    eventTag = eventTag,
                    isAssessment = isAssessment,
                    decodedTitle = decodedTitle,
                    decodedSyllabus = decodedSyllabus,
                    onClick = onClick,
                    onViewSyllabus = onViewSyllabus,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 13.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun AgendaCardInnerContent(
    event: TimetableEvent,
    displaySubject: String,
    isPosting: Boolean,
    titleColor: Color,
    secondaryColor: Color,
    badgeContentColor: Color,
    pillBg: Color,
    pillFg: Color,
    inlineTimeRange: String,
    hasConflict: Boolean,
    pendingAssignmentCount: Int,
    overlayMeta: OverlayEventMeta?,
    eventTag: io.github.introbird.classtrack.domain.timetable.EventTag?,
    isAssessment: Boolean,
    decodedTitle: String,
    decodedSyllabus: String,
    onClick: () -> Unit,
    onViewSyllabus: ((TimetableEvent) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displaySubject,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 8.dp)
            ) {
                if (eventTag != null) {
                    EventTagPill(
                        tag = eventTag,
                        textColor = badgeContentColor,
                        backgroundColor = badgeContentColor.copy(alpha = 0.13f),
                        modifier = Modifier.testTag("event_tag_badge_${event.id}")
                    )
                }

                when {
                    isAssessment -> {
                        Text(
                            text = event.examBadgeLabel(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .testTag("event_fa_badge_${event.id}")
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    isPosting -> {
                        Text(
                            text = "Posting",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .testTag("event_posting_badge_${event.id}")
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    event.eventType != EventType.HOLIDAY -> {
                        Text(
                            text = event.eventType.name.lowercase().replaceFirstChar { it.uppercase() },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .testTag("event_type_pill_${event.id}")
                                .clip(RoundedCornerShape(50))
                                .background(pillBg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                if (pendingAssignmentCount > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeContentColor.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("event_pending_badge_${event.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = "$pendingAssignmentCount pending assignments",
                            tint = badgeContentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = pendingAssignmentCount.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeContentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (hasConflict && !event.isCancelled) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Scheduling Conflict",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(3.dp))

        val venueText = if (!event.venue.isNullOrBlank()) " · ${event.venue}" else ""
        Text(
            text = "$inlineTimeRange$venueText",
            fontSize = 12.sp,
            color = secondaryColor,
            softWrap = true,
            modifier = Modifier.testTag("event_time_range_${event.id}")
        )

        val subtitleTopic = if (isAssessment) {
            decodedTitle.trim().takeIf { it.isNotEmpty() }
        } else {
            event.topic?.trim()?.takeIf { it.isNotEmpty() }?.replace("\n", " · ")
        }
        if (subtitleTopic != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitleTopic,
                fontSize = 12.sp,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        val replacesSub = overlayMeta?.replacesSubject?.takeIf { it.isNotBlank() }
        val noteText = overlayMeta?.changeNote?.takeIf { it.isNotBlank() }
        val metaLine = listOfNotNull(
            replacesSub?.let { "Replaces $it" },
            noteText
        ).joinToString(" · ")
        if (metaLine.isNotEmpty()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = metaLine,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = titleColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("event_replaces_label_${event.id}")
            )
        }

        if (isAssessment && decodedSyllabus.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = { onViewSyllabus?.invoke(event) ?: onClick() },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = badgeContentColor.copy(alpha = 0.12f),
                    contentColor = badgeContentColor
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
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "View syllabus",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

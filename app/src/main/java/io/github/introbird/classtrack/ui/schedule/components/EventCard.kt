package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextAlign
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
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.SubjectGradientBanner
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalShowSubjectBanners
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EventCard(
    event: TimetableEvent,
    hasConflict: Boolean,
    onClick: (TimetableEvent) -> Unit,
    modifier: Modifier = Modifier,
    pendingAssignmentCount: Int = 0,
    overlayMeta: OverlayEventMeta? = null,
    onEdit: ((TimetableEvent) -> Unit)? = null,
    onToggleCancel: ((TimetableEvent) -> Unit)? = null,
    onDelete: ((TimetableEvent) -> Unit)? = null,
    onViewSyllabus: ((TimetableEvent) -> Unit)? = null,
    showInlineTimeRange: Boolean = false
) {
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val showSubjectBanners = LocalShowSubjectBanners.current
    val haptic = LocalHapticFeedback.current
    val style = EventColorHelper.getColorStyle(event, theme)
    val timeLabelColor = theme.textSecondary
    var showQuickMenu by remember { mutableStateOf(false) }

    val formattedStartTime = remember(event.startTime, use24Hour) {
        TimeFormatHelper.formatTime(event.startTime, use24Hour)
    }
    val formattedEndTime = remember(event.endTime, use24Hour) {
        TimeFormatHelper.formatTime(event.endTime, use24Hour)
    }
    val inlineTimeRange = remember(event.startTime, event.endTime, use24Hour) {
        TimeFormatHelper.formatCompactTimeRange(event.startTime, event.endTime, use24Hour)
    }
    val eventTag = remember(event) { EventTagHelper.resolveTag(event) }
    val isAssessment = event.eventType == EventType.EXAM || FaTopicCodec.isFaEvent(event)
    val (decodedTitle, decodedSyllabus) = remember(event.topic, isAssessment) {
        if (isAssessment) FaTopicCodec.decode(event.topic) else ("" to "")
    }

    val cardContent: @Composable (Modifier) -> Unit = { containerModifier ->
        Box(modifier = containerModifier) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .then(if (event.isCancelled) Modifier.alpha(0.5f) else Modifier)
                    .clip(RoundedCornerShape(20.dp))
                    .background(style.containerColor)
                    .combinedClickable(
                        onClick = { onClick(event) },
                        onLongClick = {
                            if (onEdit != null && onToggleCancel != null && onDelete != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showQuickMenu = true
                            }
                        }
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = SubjectVisualHelper.iconForEvent(event),
                                contentDescription = null,
                                tint = style.titleColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = event.displaySubject(style.isPosting),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = style.titleColor,
                                textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 6.dp)
                        ) {
                            if (eventTag != null) {
                                EventTagPill(
                                    tag = eventTag,
                                    textColor = style.titleColor,
                                    backgroundColor = style.titleColor.copy(alpha = 0.14f),
                                    modifier = Modifier.testTag("event_tag_badge_${event.id}")
                                )
                            }

                            if (style.isPosting) {
                                PostingBadgePill(
                                    textColor = style.titleColor,
                                    modifier = Modifier.testTag("event_posting_badge_${event.id}")
                                )
                            } else if (!isAssessment && event.eventType != EventType.HOLIDAY) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(style.titleColor.copy(alpha = 0.12f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = event.eventType.name.lowercase().replaceFirstChar { it.uppercase() },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = style.titleColor
                                    )
                                }
                            }

                            if (isAssessment) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(style.titleColor)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                        .testTag("event_fa_badge_${event.id}")
                                ) {
                                    Text(
                                        text = event.examBadgeLabel(),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = style.containerColor
                                    )
                                }
                            }

                            if (pendingAssignmentCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(style.titleColor.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("event_pending_badge_${event.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Checklist,
                                        contentDescription = "$pendingAssignmentCount pending assignments",
                                        tint = style.titleColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = pendingAssignmentCount.toString(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = style.titleColor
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

                    Spacer(modifier = Modifier.height(4.dp))

                    val venueText = if (!event.venue.isNullOrBlank()) " · ${event.venue}" else ""
                    if (showInlineTimeRange) {
                        Text(
                            text = "$inlineTimeRange$venueText",
                            fontSize = 12.sp,
                            color = style.secondaryTextColor,
                            softWrap = true,
                            modifier = Modifier.testTag("event_time_range_${event.id}")
                        )
                    } else {
                        Text(
                            text = "Until $formattedEndTime$venueText",
                            fontSize = 12.sp,
                            color = style.secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                            color = style.secondaryTextColor,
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
                            color = style.titleColor.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("event_replaces_label_${event.id}")
                        )
                    }
                    if (isAssessment && decodedSyllabus.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = { onViewSyllabus?.invoke(event) ?: onClick(event) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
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
    }

    if (showInlineTimeRange) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("event_item_row_${event.id}")
        ) {
            cardContent(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .testTag("event_item_row_${event.id}"),
            verticalAlignment = Alignment.Top
        ) {
            // Start time label: right-aligned column (wider for 12-hour AM/PM)
            Text(
                text = formattedStartTime,
                fontSize = if (use24Hour) 12.sp else 11.5.sp,
                color = timeLabelColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .width(if (use24Hour) 44.dp else 58.dp)
                    .padding(top = 12.dp)
            )

            Spacer(modifier = Modifier.width(10.dp))

            cardContent(Modifier.weight(1f))
        }
    }
}

@Composable
fun PostingBadgePill(
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(textColor.copy(alpha = 0.15f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = "Posting",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
    }
}

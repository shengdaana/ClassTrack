package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime

@Composable
fun NowCard(
    selectedDate: LocalDate,
    events: List<TimetableEvent>,
    onCardClick: (TimetableEvent) -> Unit,
    modifier: Modifier = Modifier,
    holidays: List<AcademicHoliday> = emptyList(),
    showScheduledOnNoClassDays: Boolean = false,
    suppressedEventIds: Set<String> = emptySet(),
    overlayMetaByEventId: Map<String, OverlayEventMeta> = emptyMap()
) {
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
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

    LaunchedEffect(Unit) {
        while (true) {
            val current = ZonedDateTime.now()
            nowZoned = current
            val millisIntoMinute = current.second * 1000L + current.nano / 1_000_000L
            val delayMs = (60_000L - millisIntoMinute).coerceIn(1_000L, 60_000L)
            delay(delayMs)
        }
    }

    val state = remember(
        selectedDate,
        events,
        holidays,
        showScheduledOnNoClassDays,
        suppressedEventIds,
        nowZoned.toLocalDate(),
        nowZoned.hour,
        nowZoned.minute
    ) {
        NowCardSelector.select(
            selectedDate = selectedDate,
            events = events,
            nowDateTime = nowZoned,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays,
            suppressedEventIds = suppressedEventIds
        )
    }

    when (state) {
        NowCardState.Hidden -> return

        NowCardState.DoneForToday -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(theme.surfaceBg)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("now_card_done_today"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircleOutline,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Done for today",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary
                )
            }
        }

        is NowCardState.InProgress -> {
            val event = state.event
            val style = EventColorHelper.getNowCardStyle(event, theme)
            val remainingText = "${NowCardSelector.formatDuration(state.remainingMinutes)} left"
            val tag = remember(event) { EventTagHelper.resolveTag(event) }
            val timeRange = remember(event.startTime, event.endTime, use24Hour) {
                TimeFormatHelper.formatTimeRange(event.startTime, event.endTime, use24Hour)
            }

            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(style.containerColor)
                    .clickable { onCardClick(event) }
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .testTag("now_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(style.badgeBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Now",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = style.badgeTextColor
                                )
                            }
                            if (tag != null) {
                                EventTagPill(
                                    tag = tag,
                                    textColor = style.badgeTextColor,
                                    backgroundColor = style.badgeBg.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Text(
                            text = remainingText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = style.secondaryTextColor
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = SubjectVisualHelper.iconForEvent(event),
                            contentDescription = null,
                            tint = style.titleColor,
                            modifier = Modifier.size(22.dp)
                        )
                        val isPosting = EventColorHelper.getColorStyle(event, theme).isPosting
                        Text(
                            text = event.displaySubject(isPosting),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = style.titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val venueText = if (!event.venue.isNullOrBlank()) " · ${event.venue}" else ""
                    val replacesSub = overlayMetaByEventId[event.id]?.replacesSubject?.takeIf { it.isNotBlank() }
                    val detailLine = buildString {
                        append(timeRange)
                        append(venueText)
                        if (replacesSub != null) append(" · Replaces $replacesSub")
                    }
                    Text(
                        text = detailLine,
                        fontSize = 13.sp,
                        color = style.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = style.progressColor,
                        trackColor = style.trackColor
                    )
                }
            }
        }

        is NowCardState.UpNext -> {
            val event = state.event
            val style = EventColorHelper.getNowCardStyle(event, theme)
            val countdownText = "Up next · in ${NowCardSelector.formatDuration(state.minutesUntilStart)}"
            val tag = remember(event) { EventTagHelper.resolveTag(event) }
            val timeRange = remember(event.startTime, event.endTime, use24Hour) {
                TimeFormatHelper.formatTimeRange(event.startTime, event.endTime, use24Hour)
            }

            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(style.containerColor)
                    .clickable { onCardClick(event) }
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .testTag("now_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (theme.usesSubjectNowCardTint) {
                            Text(
                                text = countdownText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = style.titleColor
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(style.badgeBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = countdownText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = style.badgeTextColor
                                )
                            }
                        }
                        if (tag != null) {
                            EventTagPill(
                                tag = tag,
                                textColor = if (theme.usesSubjectNowCardTint) style.titleColor else style.badgeTextColor,
                                backgroundColor = if (theme.usesSubjectNowCardTint) style.titleColor.copy(alpha = 0.14f) else style.badgeBg.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = SubjectVisualHelper.iconForEvent(event),
                            contentDescription = null,
                            tint = style.titleColor,
                            modifier = Modifier.size(22.dp)
                        )
                        val isPosting = EventColorHelper.getColorStyle(event, theme).isPosting
                        Text(
                            text = event.displaySubject(isPosting),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = style.titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val venueText = if (!event.venue.isNullOrBlank()) " · ${event.venue}" else ""
                    val replacesSub = overlayMetaByEventId[event.id]?.replacesSubject?.takeIf { it.isNotBlank() }
                    val detailLine = buildString {
                        append(timeRange)
                        append(venueText)
                        if (replacesSub != null) append(" · Replaces $replacesSub")
                    }
                    Text(
                        text = detailLine,
                        fontSize = 13.sp,
                        color = style.secondaryTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

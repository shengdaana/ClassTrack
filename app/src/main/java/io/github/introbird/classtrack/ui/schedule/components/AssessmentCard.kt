package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssessmentCard(
    event: TimetableEvent,
    isReminderEnabled: Boolean,
    isMasterAssessmentsEnabled: Boolean,
    onToggleReminder: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpenNotificationSettings: () -> Unit = {},
    onEnableMasterAssessments: (() -> Unit)? = null
) {
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val colorStyle = remember(event, theme) { EventColorHelper.getColorStyle(event, theme) }
    val isFa = remember(event.originSource) { FaTopicCodec.isFaEvent(event) }
    val badgeLabel = remember(event.examKind) { event.examBadgeLabel() }
    val subjectLabel = remember(event, colorStyle.isPosting) { event.displaySubject(colorStyle.isPosting) }
    val (decodedTitle, decodedSyllabus) = remember(event.topic) { FaTopicCodec.decode(event.topic) }
    val syllabusLines = remember(decodedSyllabus) { parseAssessmentSyllabusTopics(decodedSyllabus) }
    val today = remember { LocalDate.now() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val daysTileText = remember(event.date, today) {
        formatAssessmentDaysToGo(event.date, today)
    }
    val formattedDate = remember(event.date) {
        formatAssessmentDate(event.date, includeYear = true)
    }
    val venueClean = event.venue?.trim()?.takeIf { it.isNotEmpty() }
    val subtitleLine = remember(subjectLabel, venueClean) {
        if (venueClean != null) "$subjectLabel · $venueClean" else subjectLabel
    }
    val displayTitle = decodedTitle.ifBlank {
        if (isFa) "Formative Assessment" else subjectLabel
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = theme.screenBg,
        contentColor = theme.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = theme.outlineColor) },
        modifier = Modifier.testTag("assessment_floating_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp)
        ) {
                // Header: FA / Exam tag + close button (NO pencil edit button)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorStyle.containerColor)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                .testTag("assessment_card_tag")
                        ) {
                            Text(
                                text = badgeLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorStyle.titleColor
                            )
                        }

                        if (event.isCancelled) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(theme.errorContainerColor)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Cancelled",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.onErrorContainerColor
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("assessment_card_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = theme.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Title
                Text(
                    text = displayTitle,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    lineHeight = 27.sp,
                    modifier = Modifier.testTag("assessment_card_title")
                )

                Spacer(modifier = Modifier.height(4.dp))

                // "subject · venue"
                Text(
                    text = subtitleLine,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = colorStyle.titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("assessment_card_subtitle")
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Two tiles: "N days to go" and Date + Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.84f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(theme.surfaceBg)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("assessment_card_countdown_tile")
                    ) {
                        Text(
                            text = "Countdown",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = daysTileText,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary,
                            maxLines = 2
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.16f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(theme.surfaceBg)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("assessment_card_schedule_tile")
                    ) {
                        Text(
                            text = formattedDate,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textSecondary,
                            maxLines = 2
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${TimeFormatHelper.formatTime(event.startTime, use24Hour)} to ${TimeFormatHelper.formatTime(event.endTime, use24Hour)}",
                            fontSize = 14.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary,
                            maxLines = 2
                        )
                    }
                }

                // Full syllabus lines
                if (syllabusLines.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(theme.surfaceBg)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                            .testTag("assessment_card_syllabus"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MenuBook,
                                contentDescription = null,
                                tint = colorStyle.titleColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Syllabus",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textSecondary
                            )
                        }

                        syllabusLines.forEach { line ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "•",
                                    fontSize = 14.sp,
                                    color = colorStyle.titleColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = line,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = theme.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Per-FA "Remind me" toggle switch
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(theme.surfaceBg)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = null,
                            tint = colorStyle.titleColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remind me",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = theme.textPrimary
                            )
                            Text(
                                text = when {
                                    !isMasterAssessmentsEnabled -> "Assessment alerts are off in Settings"
                                    isReminderEnabled -> "Evening before & 1 hour before"
                                    else -> "Muted for this assessment"
                                },
                                fontSize = 12.sp,
                                color = theme.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isMasterAssessmentsEnabled && isReminderEnabled,
                            enabled = isMasterAssessmentsEnabled,
                            onCheckedChange = onToggleReminder,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = theme.switchCheckedThumb,
                                checkedTrackColor = theme.switchCheckedTrack,
                                uncheckedThumbColor = theme.switchUncheckedThumb,
                                uncheckedTrackColor = theme.switchUncheckedTrack
                            ),
                            modifier = Modifier.testTag("assessment_card_remind_switch")
                        )
                    }
                    if (!isMasterAssessmentsEnabled) {
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (onEnableMasterAssessments != null) {
                                TextButton(
                                    onClick = onEnableMasterAssessments,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_assessment_turn_on_now")
                                ) {
                                    Text(
                                        text = androidx.compose.ui.res.stringResource(
                                            io.github.introbird.classtrack.R.string.assessment_turn_on_alerts
                                        ),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.examAccent
                                    )
                                }
                            }
                            TextButton(
                                onClick = onOpenNotificationSettings,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("btn_assessment_turn_on_settings")
                            ) {
                                Text(
                                    text = androidx.compose.ui.res.stringResource(
                                        io.github.introbird.classtrack.R.string.assessment_turn_on_settings
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.linkAccentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }

fun formatAssessmentCountdown(dateIso: String, today: LocalDate): String? {
    val parsed = try {
        LocalDate.parse(dateIso.trim())
    } catch (_: Exception) {
        return null
    }
    val days = ChronoUnit.DAYS.between(today, parsed)
    return when {
        days < 0L -> "Past"
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "in $days days"
    }
}

fun formatAssessmentDaysToGo(dateIso: String, today: LocalDate): String {
    val parsed = try {
        LocalDate.parse(dateIso.trim())
    } catch (_: Exception) {
        return dateIso
    }
    val days = ChronoUnit.DAYS.between(today, parsed)
    return when {
        days < 0L -> "Past"
        days == 0L -> "Today"
        days == 1L -> "Tomorrow"
        else -> "$days days to go"
    }
}

fun formatAssessmentDate(dateIso: String, includeYear: Boolean = false): String {
    return try {
        val pattern = if (includeYear) "EEE d MMM yyyy" else "EEE d MMM"
        LocalDate.parse(dateIso.trim()).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
    } catch (_: Exception) {
        dateIso
    }
}

fun parseAssessmentSyllabusTopics(rawSyllabus: String): List<String> {
    if (rawSyllabus.isBlank()) return emptyList()
    return rawSyllabus
        .split(';', '\n', '\r')
        .map { it.trim().trimStart('•', '-', ' ') }
        .filter { it.isNotEmpty() }
}

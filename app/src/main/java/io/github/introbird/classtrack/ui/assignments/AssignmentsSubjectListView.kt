package io.github.introbird.classtrack.ui.assignments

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.schedule.SubjectAssignmentSummary
import io.github.introbird.classtrack.ui.schedule.components.SettingsHeaderButton
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.tips.TipOfTheDayCard

@Composable
fun AssignmentsSubjectListView(
    subjects: List<SubjectAssignmentSummary>,
    onSubjectClick: (SubjectAssignmentSummary) -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    isCurrentTab: Boolean = true,
    showTipOfTheDay: Boolean = false,
    onOpenTips: () -> Unit = {},
    onDismissTipOfTheDay: () -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    val totalPending = remember(subjects) { subjects.sumOf { it.pendingCount } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // Header aligned with ScheduleHeader / PlannerView typography and horizontal rhythm
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Assignments",
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                    color = textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("assignments_screen_title")
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (subjects.isEmpty()) {
                        "Tasks across your classes"
                    } else {
                        "$totalPending pending across ${subjects.size} ${if (subjects.size == 1) "subject" else "subjects"}"
                    },
                    fontSize = 13.sp,
                    color = textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SettingsHeaderButton(onClick = onOpenSettings, isCurrentTab = isCurrentTab)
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
                    .testTag("assignments_subject_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showTipOfTheDay) {
                    item(key = "assignments_tip_of_the_day") {
                        TipOfTheDayCard(
                            onOpenTips = onOpenTips,
                            onDismiss = onDismissTipOfTheDay
                        )
                    }
                }
                if (subjects.isEmpty()) {
                    item(key = "assignments_empty") {
                        AssignmentsEmptyCard(
                            theme = theme
                        )
                    }
                } else {
                    items(subjects, key = { it.subjectKey }) { summary ->
                        SubjectSummaryCard(
                            summary = summary,
                            theme = theme,
                            controlBg = controlBg,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onClick = { onSubjectClick(summary) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectSummaryCard(
    summary: SubjectAssignmentSummary,
    theme: AppThemeSpec,
    controlBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit
) {
    val dotColor = remember(summary.displaySubject, theme) {
        EventColorHelper.getBaseColorForSubject(summary.displaySubject, theme)
    }
    val style = remember(summary.displaySubject, theme) {
        EventColorHelper.getColorStyleForSubject(summary.displaySubject, theme)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(controlBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("subject_card_${summary.subjectKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = summary.displaySubject,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!summary.primaryFeedPostedBy.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(style.containerColor)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                            .testTag("subject_from_pill_${summary.subjectKey}")
                    ) {
                        Text(
                            text = "From ${summary.primaryFeedPostedBy}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = style.titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${summary.pendingCount} pending",
                    fontSize = 13.sp,
                    fontWeight = if (summary.pendingCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (summary.pendingCount > 0) style.titleColor else textSecondary
                )
                Text(
                    text = "${summary.doneCount} done",
                    fontSize = 13.sp,
                    color = textSecondary
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Open ${summary.displaySubject}",
            tint = textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AssignmentsEmptyCard(
    theme: AppThemeSpec
) {
    HyperSectionCard(
        modifier = Modifier.testTag("empty_assignments_card"),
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
                    imageVector = Icons.AutoMirrored.Filled.Assignment,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "No assignments yet.",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Tap a class on your schedule to add one.",
                fontSize = 13.sp,
                color = theme.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

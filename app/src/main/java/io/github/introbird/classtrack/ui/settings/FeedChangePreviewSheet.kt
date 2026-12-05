package io.github.introbird.classtrack.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.feed.FeedUpdateProposal
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedChangePreviewSheet(
    proposal: FeedUpdateProposal,
    onConfirmUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val diff = proposal.timetableDiff
    val totalChanges = proposal.totalChanges
    val unit = if (totalChanges == 1) "change" else "changes"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = theme.screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("feed_change_preview_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = theme.practicalAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Timetable update ready",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.textPrimary
                    )
                    Text(
                        text = "$totalChanges $unit: ${proposal.summaryText}",
                        fontSize = 13.sp,
                        color = theme.textSecondary
                    )
                }
            }

            if (proposal.requiresSafetyConfirmation && diff != null) {
                val pct = (diff.changeRatio * 100).roundToInt()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.examAccent.copy(alpha = if (theme.isDark) 0.22f else 0.12f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = theme.examAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Large update ($pct% of classes affected). Review before updating—your edited classes, personal reminders, and assignments will stay safe.",
                        fontSize = 12.5.sp,
                        color = theme.textPrimary,
                        lineHeight = 17.sp
                    )
                }
            }

            HyperSectionCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (diff != null) {
                        PreviewStatRow(label = "Added classes", value = "${diff.added}", color = theme.practicalAccent)
                        PreviewStatRow(label = "Updated classes", value = "${diff.updated}", color = theme.lectureAccent)
                        PreviewStatRow(label = "Cancelled classes", value = "${diff.cancelled}", color = theme.examAccent)
                        if (diff.keptEdited > 0) {
                            PreviewStatRow(
                                label = "Edited classes kept untouched",
                                value = "${diff.keptEdited}",
                                color = theme.seminarAccent
                            )
                        }
                    }
                    if (proposal.changesCount > 0) {
                        PreviewStatRow(
                            label = "Schedule change overrides",
                            value = "${proposal.changesCount}",
                            color = theme.lectureAccent
                        )
                    }
                    if (proposal.faChangeCount > 0) {
                        PreviewStatRow(
                            label = "Assessment feed changes",
                            value = "${proposal.faChangeCount}",
                            color = theme.examAccent
                        )
                    }
                    if (proposal.noClassChangeCount > 0) {
                        PreviewStatRow(
                            label = "University no-class days",
                            value = "${proposal.noClassChangeCount}",
                            color = theme.holidayAccent
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = theme.textSecondary),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_dismiss_feed_update")
                ) {
                    Text(
                        text = "Not now",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Button(
                    onClick = onConfirmUpdate,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryBtnBg,
                        contentColor = theme.primaryBtnFg
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_confirm_feed_update")
                ) {
                    Text(
                        text = "Update",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewStatRow(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            color = theme.textSecondary
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}

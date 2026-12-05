package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.timetable.EditScope
import io.github.introbird.classtrack.domain.timetable.ScopedActionType
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScopeSheet(
    actionType: ScopedActionType,
    onlyThisCount: Int,
    thisAndFollowingCount: Int,
    allInSeriesCount: Int,
    dateChanged: Boolean = false,
    onSelectScope: (EditScope) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val title = when (actionType) {
        ScopedActionType.EDIT -> "Save changes to"
        ScopedActionType.CANCEL -> "Cancel classes"
        ScopedActionType.RESTORE -> "Restore classes"
        ScopedActionType.DELETE -> "Delete classes"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("edit_scope_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                    modifier = Modifier.testTag("edit_scope_title")
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("scope_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel",
                        tint = textSecondary
                    )
                }
            }

            if (dateChanged && actionType == ScopedActionType.EDIT) {
                Text(
                    text = "Date change applies to 'Only this class' and is ignored for wider scopes.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            ScopeOptionCard(
                label = "Only this class",
                subtitle = "$onlyThisCount class",
                containerColor = controlBg,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                isDestructive = actionType == ScopedActionType.DELETE,
                onClick = { onSelectScope(EditScope.ONLY_THIS) },
                testTag = "scope_option_only_this"
            )

            ScopeOptionCard(
                label = "This and following",
                subtitle = "$thisAndFollowingCount ${if (thisAndFollowingCount == 1) "class" else "classes"}",
                containerColor = controlBg,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                isDestructive = actionType == ScopedActionType.DELETE,
                onClick = { onSelectScope(EditScope.THIS_AND_FOLLOWING) },
                testTag = "scope_option_this_and_following"
            )

            ScopeOptionCard(
                label = "All classes in the series",
                subtitle = "$allInSeriesCount ${if (allInSeriesCount == 1) "class" else "classes"}",
                containerColor = controlBg,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                isDestructive = actionType == ScopedActionType.DELETE,
                onClick = { onSelectScope(EditScope.ALL_IN_SERIES) },
                testTag = "scope_option_all_in_series"
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ScopeOptionCard(
    label: String,
    subtitle: String,
    containerColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    isDestructive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDestructive) MaterialTheme.colorScheme.error else textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = textSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

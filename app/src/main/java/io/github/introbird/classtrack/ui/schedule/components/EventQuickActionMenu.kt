package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun EventQuickActionMenu(
    expanded: Boolean,
    event: TimetableEvent,
    onDismiss: () -> Unit,
    onOpen: (TimetableEvent) -> Unit,
    onEdit: (TimetableEvent) -> Unit,
    onToggleCancel: (TimetableEvent) -> Unit,
    onDelete: (TimetableEvent) -> Unit
) {
    val theme = LocalAppTheme.current
    val eventStyle = EventColorHelper.getColorStyle(event, theme)
    val containerBg = theme.surfaceBg
    val textColor = theme.textPrimary
    val primaryAccent = theme.linkAccentColor
    val destructiveAccent = theme.errorColor

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = containerBg
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(eventStyle.containerColor)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = event.subject,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = eventStyle.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (eventStyle.isPosting) {
                        PostingBadgePill(textColor = eventStyle.titleColor)
                    }
                }
                Text(
                    text = "${event.startTime} - ${event.endTime}",
                    fontSize = 11.sp,
                    color = eventStyle.secondaryTextColor,
                    maxLines = 1
                )
            }
        }
        DropdownMenuItem(
            text = { Text("Open", color = textColor) },
            leadingIcon = {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = textColor)
            },
            onClick = {
                onDismiss()
                onOpen(event)
            },
            modifier = Modifier.testTag("quick_action_open")
        )
        DropdownMenuItem(
            text = { Text("Edit", color = textColor) },
            leadingIcon = {
                Icon(Icons.Default.Edit, contentDescription = null, tint = primaryAccent)
            },
            onClick = {
                onDismiss()
                onEdit(event)
            },
            modifier = Modifier.testTag("quick_action_edit")
        )
        DropdownMenuItem(
            text = {
                Text(
                    text = if (event.isCancelled) "Restore session" else "Cancel session",
                    color = textColor
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = if (event.isCancelled) Icons.Default.Restore else Icons.Default.Cancel,
                    contentDescription = null,
                    tint = if (event.isCancelled) primaryAccent else destructiveAccent
                )
            },
            onClick = {
                onDismiss()
                onToggleCancel(event)
            },
            modifier = Modifier.testTag("quick_action_toggle_cancel")
        )
        DropdownMenuItem(
            text = { Text("Delete", color = destructiveAccent) },
            leadingIcon = {
                Icon(Icons.Default.Delete, contentDescription = null, tint = destructiveAccent)
            },
            onClick = {
                onDismiss()
                onDelete(event)
            },
            modifier = Modifier.testTag("quick_action_delete")
        )
    }
}

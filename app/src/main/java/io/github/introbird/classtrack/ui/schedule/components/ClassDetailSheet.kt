package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.domain.feed.OverlayEventMeta
import io.github.introbird.classtrack.domain.timetable.EventTagHelper
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.HyperThemeDefaults
import io.github.introbird.classtrack.ui.common.SubjectGradientBanner
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassDetailSheet(
    event: TimetableEvent,
    assignments: List<AssignmentItem>,
    onDismiss: () -> Unit,
    onEditClick: ((TimetableEvent) -> Unit)?,
    onAddAssignment: (String) -> Unit,
    onToggleAssignment: (AssignmentItem) -> Unit,
    onDeleteAssignment: (AssignmentItem) -> Unit,
    overlayMeta: OverlayEventMeta? = null,
    onAssignmentClick: (AssignmentItem) -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val colorStyle = remember(event, theme) { EventColorHelper.getColorStyle(event, theme) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val eventTag = remember(event) { EventTagHelper.resolveTag(event) }

    var newAssignmentText by remember(event.id) { mutableStateOf("") }

    val formattedDate = remember(event.date) {
        try {
            LocalDate.parse(event.date).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))
        } catch (_: Exception) {
            event.date
        }
    }
    val formattedTimeRange = remember(event.startTime, event.endTime, use24Hour) {
        TimeFormatHelper.formatTimeRange(event.startTime, event.endTime, use24Hour)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("class_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // Gradient Banner Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
            ) {
                SubjectGradientBanner(
                    event = event,
                    theme = theme,
                    iconSize = 72.dp,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colorStyle.titleColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = SubjectVisualHelper.iconForEvent(event),
                            contentDescription = null,
                            tint = colorStyle.titleColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = event.displaySubject(colorStyle.isPosting),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorStyle.titleColor,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_subject_title")
                    )
                    if (onEditClick != null) {
                        IconButton(
                            onClick = { onEditClick(event) },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .testTag("detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit class",
                                tint = colorStyle.titleColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("detail_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colorStyle.secondaryTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            val replacesSub = overlayMeta?.replacesSubject?.takeIf { it.isNotBlank() }
            val changeNote = overlayMeta?.changeNote?.takeIf { it.isNotBlank() }
            if (event.isCancelled || event.isEdited || colorStyle.isPosting || eventTag != null || replacesSub != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (eventTag != null) {
                        EventTagPill(
                            tag = eventTag,
                            textColor = colorStyle.titleColor,
                            backgroundColor = colorStyle.containerColor,
                            modifier = Modifier.testTag("detail_event_tag_badge")
                        )
                    }
                    if (colorStyle.isPosting) {
                        PostingBadgePill(
                            textColor = colorStyle.titleColor,
                            modifier = Modifier.testTag("detail_posting_badge")
                        )
                    }
                    if (replacesSub != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorStyle.containerColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("detail_replaces_badge")
                        ) {
                            Text(
                                text = "Replaces $replacesSub",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorStyle.titleColor
                            )
                        }
                    }
                    if (event.isCancelled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = if (theme.isDark) 0.24f else 0.14f))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("detail_cancelled_label")
                        ) {
                            Text(
                                text = "Cancelled",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (event.isEdited) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorStyle.containerColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("detail_edited_label")
                        ) {
                            Text(
                                text = "Edited",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorStyle.titleColor
                            )
                        }
                    }
                }
            }

            if (!event.topic.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = event.topic,
                    fontSize = 14.sp,
                    color = textSecondary,
                    modifier = Modifier.testTag("detail_topic_line")
                )
            }
            if (changeNote != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = changeNote,
                    fontSize = 13.5.sp,
                    color = colorStyle.titleColor,
                    modifier = Modifier.testTag("detail_change_note_line")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Details Card
            ClassDetailsCard(
                formattedDate = formattedDate,
                timeRange = formattedTimeRange,
                venue = event.venue,
                faculty = event.faculty,
                controlBg = controlBg,
                textPrimary = textPrimary,
                textSecondary = textSecondary
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Assignments Section
            Text(
                text = "Assignments",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = textPrimary
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newAssignmentText,
                    onValueChange = { newAssignmentText = it },
                    label = { Text(stringResource(R.string.class_detail_add_assignment_label)) },
                    placeholder = { Text(stringResource(R.string.add_assignment_text_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = textSecondary.copy(alpha = 0.35f),
                        focusedTextColor = textPrimary,
                        unfocusedTextColor = textPrimary,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedLabelColor = textSecondary,
                        focusedContainerColor = controlBg,
                        unfocusedContainerColor = controlBg
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (newAssignmentText.isNotBlank()) {
                                onAddAssignment(newAssignmentText.trim())
                                newAssignmentText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_add_assignment")
                )

                Button(
                    onClick = {
                        val trimmed = newAssignmentText.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddAssignment(trimmed)
                            newAssignmentText = ""
                        }
                    },
                    enabled = newAssignmentText.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = textSecondary.copy(alpha = 0.22f),
                        disabledContentColor = textSecondary.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("button_add_assignment")
                ) {
                    Text(
                        text = stringResource(R.string.add_assignment_submit),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (assignments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(controlBg)
                        .padding(vertical = 18.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = stringResource(R.string.class_detail_add_assignment_empty),
                        fontSize = 13.sp,
                        color = textSecondary
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    assignments.forEach { item ->
                        AssignmentRow(
                            item = item,
                            containerColor = controlBg,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            linkAccentColor = theme.linkAccentColor,
                            onToggle = { onToggleAssignment(item) },
                            onDelete = { onDeleteAssignment(item) },
                            onOpenDetail = { onAssignmentClick(item) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ClassDetailsCard(
    formattedDate: String,
    timeRange: String,
    venue: String?,
    faculty: String?,
    controlBg: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(controlBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DetailInfoRow(
            icon = Icons.Default.CalendarToday,
            text = formattedDate,
            textColor = textPrimary,
            iconTint = textSecondary
        )
        DetailInfoRow(
            icon = Icons.Default.Schedule,
            text = timeRange,
            textColor = textPrimary,
            iconTint = textSecondary
        )
        if (!venue.isNullOrBlank()) {
            DetailInfoRow(
                icon = Icons.Default.LocationOn,
                text = venue,
                textColor = textPrimary,
                iconTint = textSecondary
            )
        }
        if (!faculty.isNullOrBlank()) {
            DetailInfoRow(
                icon = Icons.Default.Person,
                text = faculty,
                textColor = textPrimary,
                iconTint = textSecondary
            )
        }
    }
}

@Composable
private fun DetailInfoRow(
    icon: ImageVector,
    text: String,
    textColor: Color,
    iconTint: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
private fun AssignmentRow(
    item: AssignmentItem,
    containerColor: Color,
    textPrimary: Color,
    textSecondary: Color,
    linkAccentColor: Color,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val isFeedAssignment = remember(item.id) {
        AssignmentFeedParser.isFeedAssignment(item)
    }
    val attachmentCount = remember(item.attachments) {
        AssignmentAttachmentHelper.decode(item.attachments).size
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .clickable(onClick = onOpenDetail)
            .padding(start = 6.dp, end = if (isFeedAssignment && attachmentCount == 0) 14.dp else 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("assignment_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = item.isDone,
            onCheckedChange = { onToggle() },
            colors = HyperThemeDefaults.checkboxColors(),
            modifier = Modifier.testTag("assignment_checkbox_${item.id}")
        )
        Text(
            text = item.text,
            fontSize = 14.sp,
            color = if (item.isDone) textSecondary else textPrimary,
            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
        )
        if (attachmentCount > 0) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenDetail)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AttachFile,
                    contentDescription = "Open $attachmentCount assignment attachments",
                    tint = linkAccentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = attachmentCount.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = linkAccentColor,
                    modifier = Modifier.testTag("assignment_attachments_chip_${item.id}")
                )
            }
        }
        if (!isFeedAssignment) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("assignment_delete_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete assignment",
                    tint = textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

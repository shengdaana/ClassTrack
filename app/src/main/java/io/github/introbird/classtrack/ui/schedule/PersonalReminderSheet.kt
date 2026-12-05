package io.github.introbird.classtrack.ui.schedule

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private val REPEAT_OPTIONS = listOf(
    PersonalReminder.REPEAT_NONE to "Once",
    PersonalReminder.REPEAT_DAILY to "Daily",
    PersonalReminder.REPEAT_WEEKLY to "Weekly"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditPersonalReminderSheet(
    initialDate: LocalDate,
    reminder: PersonalReminder?,
    onDismiss: () -> Unit,
    onSave: (PersonalReminder) -> Unit,
    onDelete: ((PersonalReminder) -> Unit)? = null
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(reminder) { mutableStateOf(reminder?.title ?: "") }
    var notes by remember(reminder) { mutableStateOf(reminder?.notes ?: "") }
    var dateStr by remember(reminder, initialDate) {
        mutableStateOf(reminder?.date ?: initialDate.format(DateTimeFormatter.ISO_LOCAL_DATE))
    }
    var timeStr by remember(reminder) { mutableStateOf(reminder?.time ?: "18:00") }
    var repeatRule by remember(reminder) {
        mutableStateOf(reminder?.repeatRule ?: PersonalReminder.REPEAT_NONE)
    }
    var isReminderEnabled by remember(reminder) {
        mutableStateOf(reminder?.isReminderEnabled ?: true)
    }
    var titleError by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = theme.screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("personal_reminder_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (reminder == null) "New reminder" else "Edit reminder",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    modifier = Modifier.testTag("reminder_sheet_title")
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("reminder_sheet_close_icon")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = theme.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            HyperTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = "Title *",
                placeholder = "e.g. Bring lab record, Study block",
                containerColor = theme.surfaceBg,
                textColor = theme.textPrimary,
                secondaryTextColor = theme.textSecondary,
                isError = titleError,
                errorMessage = if (titleError) "Title is required" else null,
                modifier = Modifier.testTag("input_reminder_title")
            )

            Spacer(modifier = Modifier.height(12.dp))

            HyperTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (optional)",
                placeholder = "Room, details, or checklist",
                containerColor = theme.surfaceBg,
                textColor = theme.textPrimary,
                secondaryTextColor = theme.textSecondary,
                singleLine = false,
                modifier = Modifier.testTag("input_reminder_notes")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val parsedDate = remember(dateStr, initialDate) {
                    try {
                        LocalDate.parse(dateStr.trim())
                    } catch (_: Exception) {
                        initialDate
                    }
                }
                val formattedDate = remember(parsedDate) {
                    parsedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
                }

                HyperPickerField(
                    label = "Date",
                    value = formattedDate,
                    icon = Icons.Default.CalendarToday,
                    containerColor = theme.surfaceBg,
                    textColor = theme.textPrimary,
                    secondaryTextColor = theme.textSecondary,
                    onClick = {
                        DatePickerDialog(
                            context,
                            { _, year, month, dayOfMonth ->
                                dateStr = LocalDate.of(year, month + 1, dayOfMonth)
                                    .format(DateTimeFormatter.ISO_LOCAL_DATE)
                            },
                            parsedDate.year,
                            parsedDate.monthValue - 1,
                            parsedDate.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_reminder_date")
                )

                HyperPickerField(
                    label = "Time",
                    value = TimeFormatHelper.formatTime(timeStr, use24Hour),
                    icon = Icons.Default.Schedule,
                    containerColor = theme.surfaceBg,
                    textColor = theme.textPrimary,
                    secondaryTextColor = theme.textSecondary,
                    onClick = {
                        val parts = timeStr.split(":")
                        val h = parts.getOrNull(0)?.toIntOrNull() ?: 18
                        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                        TimePickerDialog(
                            context,
                            { _, selectedHour, selectedMinute ->
                                timeStr = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute)
                            },
                            h,
                            m,
                            use24Hour
                        ).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_reminder_time")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Repeat",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textSecondary,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                REPEAT_OPTIONS.forEach { (rule, label) ->
                    val selected = repeatRule == rule
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) MaterialTheme.colorScheme.primary else theme.surfaceBg)
                            .clickable { repeatRule = rule }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("chip_reminder_repeat_${rule.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else theme.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(theme.surfaceBg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsNone,
                    contentDescription = null,
                    tint = theme.personalAccent,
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
                        text = if (isReminderEnabled) "Notify before reminder time" else "Notifications muted",
                        fontSize = 12.sp,
                        color = theme.textSecondary
                    )
                }
                Switch(
                    checked = isReminderEnabled,
                    onCheckedChange = { isReminderEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = theme.switchCheckedThumb,
                        checkedTrackColor = theme.switchCheckedTrack,
                        uncheckedThumbColor = theme.switchUncheckedThumb,
                        uncheckedTrackColor = theme.switchUncheckedTrack
                    ),
                    modifier = Modifier.testTag("switch_reminder_enabled")
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) {
                        titleError = true
                        return@Button
                    }
                    onSave(
                        PersonalReminder(
                            id = reminder?.id ?: UUID.randomUUID().toString(),
                            title = trimmedTitle,
                            notes = notes.trim().ifEmpty { null },
                            date = dateStr.trim(),
                            time = timeStr.trim(),
                            repeatRule = repeatRule,
                            isReminderEnabled = isReminderEnabled,
                            isDone = reminder?.isDone ?: false,
                            createdAt = reminder?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("button_save_personal_reminder")
            ) {
                Text(
                    text = "Save",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (reminder != null && onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("button_delete_personal_reminder")
                    ) {
                        Text(
                            text = "Delete",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("button_close_reminder_sheet")
                ) {
                    Text(
                        text = "Close",
                        fontSize = 14.sp,
                        color = theme.textSecondary
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && reminder != null && onDelete != null) {
        HyperDialog(
            title = "Delete reminder?",
            onDismissRequest = { showDeleteConfirm = false },
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                onDelete(reminder)
            },
            isDestructive = true,
            confirmTestTag = "confirm_delete_personal_reminder"
        ) {
            Text(
                text = "Remove \"${reminder.title}\" from your reminders?",
                fontSize = 14.sp,
                color = theme.textSecondary
            )
        }
    }
}

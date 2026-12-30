package io.github.introbird.classtrack.ui.assignments

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSubjectAssignmentSheet(
    subjectName: String?,
    availableSubjects: List<String> = emptyList(),
    isSubjectLocked: Boolean = true,
    animationsEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onAdd: (
        subject: String,
        text: String,
        dateIso: String,
        teacher: String?,
        deadline: String?,
        remindEveningBefore: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val today = remember { LocalDate.now() }
    val isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    val subjectOptions = remember(availableSubjects, subjectName) {
        buildList {
            subjectName?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            availableSubjects
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { if (none { existing -> existing.equals(it, ignoreCase = true) }) add(it) }
        }.sortedBy { it.lowercase() }
    }

    var selectedSubject by remember(subjectName) {
        mutableStateOf(subjectName?.trim().orEmpty())
    }
    var isSubjectMenuExpanded by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(today.format(isoFormatter)) }
    var teacher by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf("") }
    var remindEveningBefore by remember { mutableStateOf(true) }
    var showMoreOptions by remember { mutableStateOf(false) }

    val colorStyle = remember(selectedSubject, theme) {
        if (selectedSubject.isNotBlank()) {
            EventColorHelper.getColorStyleForSubject(selectedSubject, theme)
        } else {
            null
        }
    }

    val canSubmit = text.isNotBlank() && selectedSubject.isNotBlank()
    val lockedEffective = isSubjectLocked && !subjectName.isNullOrBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = theme.surfaceBg,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag("add_subject_assignment_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.add_assignment_title),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary
                        )
                        if (lockedEffective && selectedSubject.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = selectedSubject,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorStyle?.titleColor ?: theme.textSecondary
                            )
                        }
                    }

                    val closeDesc = stringResource(R.string.add_assignment_close_desc)
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = closeDesc }
                            .testTag("add_assignment_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = closeDesc,
                            tint = theme.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Subject picker (locked when opened from a class/subject screen)
                if (lockedEffective) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(theme.screenBg)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("add_assignment_subject_locked")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = colorStyle?.titleColor ?: theme.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = selectedSubject,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedSubject,
                            onValueChange = { selectedSubject = it },
                            label = { Text(stringResource(R.string.add_assignment_subject_label)) },
                            placeholder = { Text(stringResource(R.string.add_assignment_subject_placeholder)) },
                            singleLine = true,
                            trailingIcon = {
                                if (subjectOptions.isNotEmpty()) {
                                    IconButton(
                                        onClick = { isSubjectMenuExpanded = !isSubjectMenuExpanded },
                                        modifier = Modifier.testTag("add_assignment_subject_dropdown_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = stringResource(R.string.add_assignment_subject_label),
                                            tint = theme.textSecondary
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = theme.textSecondary.copy(alpha = 0.35f),
                                focusedTextColor = theme.textPrimary,
                                unfocusedTextColor = theme.textPrimary,
                                focusedLabelColor = MaterialTheme.colorScheme.primary,
                                unfocusedLabelColor = theme.textSecondary,
                                focusedContainerColor = theme.screenBg,
                                unfocusedContainerColor = theme.screenBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_new_assignment_subject")
                        )

                        DropdownMenu(
                            expanded = isSubjectMenuExpanded,
                            onDismissRequest = { isSubjectMenuExpanded = false }
                        ) {
                            subjectOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option) },
                                    onClick = {
                                        selectedSubject = option
                                        isSubjectMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.add_assignment_text_label)) },
                    placeholder = { Text(stringResource(R.string.add_assignment_text_placeholder)) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = theme.textSecondary.copy(alpha = 0.35f),
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        focusedLabelColor = MaterialTheme.colorScheme.primary,
                        unfocusedLabelColor = theme.textSecondary,
                        focusedContainerColor = theme.screenBg,
                        unfocusedContainerColor = theme.screenBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_new_assignment_text")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.add_assignment_deadline_label),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))

                val tomorrowIso = remember(today) { today.plusDays(1).format(isoFormatter) }
                val in3DaysIso = remember(today) { today.plusDays(3).format(isoFormatter) }
                val nextWeekIso = remember(today) { today.plusDays(7).format(isoFormatter) }
                val isCustomDeadline = deadline.isNotBlank() &&
                    deadline != tomorrowIso &&
                    deadline != in3DaysIso &&
                    deadline != nextWeekIso

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DeadlineChoiceChip(
                        label = stringResource(R.string.add_assignment_deadline_none),
                        selected = deadline.isBlank(),
                        testTag = "deadline_chip_none",
                        onClick = { deadline = "" }
                    )
                    DeadlineChoiceChip(
                        label = stringResource(R.string.add_assignment_deadline_tomorrow),
                        selected = deadline == tomorrowIso,
                        testTag = "deadline_chip_tomorrow",
                        onClick = { deadline = tomorrowIso }
                    )
                    DeadlineChoiceChip(
                        label = stringResource(R.string.add_assignment_deadline_3_days),
                        selected = deadline == in3DaysIso,
                        testTag = "deadline_chip_3_days",
                        onClick = { deadline = in3DaysIso }
                    )
                    DeadlineChoiceChip(
                        label = stringResource(R.string.add_assignment_deadline_next_week),
                        selected = deadline == nextWeekIso,
                        testTag = "deadline_chip_next_week",
                        onClick = { deadline = nextWeekIso }
                    )
                    DeadlineChoiceChip(
                        label = if (isCustomDeadline) {
                            formatAssignmentDateHeader(deadline)
                        } else {
                            stringResource(R.string.add_assignment_deadline_pick)
                        },
                        selected = isCustomDeadline,
                        testTag = "input_new_assignment_deadline",
                        onClick = {
                            val initial = parseDateOrToday(deadline)
                            DatePickerDialog(
                                context,
                                { _, year, month, dayOfMonth ->
                                    deadline = LocalDate.of(year, month + 1, dayOfMonth)
                                        .format(isoFormatter)
                                },
                                initial.year,
                                initial.monthValue - 1,
                                initial.dayOfMonth
                            ).show()
                        }
                    )
                }

                // Remind me the evening before — ONLY shown when a deadline is chosen
                AnimatedVisibility(
                    visible = deadline.isNotBlank(),
                    enter = if (animationsEnabled) fadeIn(tween(150)) + expandVertically(tween(150)) else fadeIn(snap()),
                    exit = if (animationsEnabled) fadeOut(tween(110)) + shrinkVertically(tween(110)) else fadeOut(snap())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(theme.screenBg)
                            .clickable { remindEveningBefore = !remindEveningBefore }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("row_remind_evening_before"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.add_assignment_remind_evening),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = remindEveningBefore,
                            onCheckedChange = { remindEveningBefore = it },
                            modifier = Modifier.testTag("switch_remind_evening_before")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Collapsible More options (Class date + optional Teacher)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showMoreOptions = !showMoreOptions }
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .testTag("toggle_more_options"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.add_assignment_more_options),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showMoreOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(R.string.add_assignment_more_options),
                        tint = theme.textSecondary
                    )
                }

                AnimatedVisibility(
                    visible = showMoreOptions,
                    enter = if (animationsEnabled) fadeIn(tween(150)) + expandVertically(tween(150)) else fadeIn(snap()),
                    exit = if (animationsEnabled) fadeOut(tween(110)) + shrinkVertically(tween(110)) else fadeOut(snap())
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                    ) {
                        HyperPickerField(
                            label = stringResource(R.string.add_assignment_class_date),
                            value = formatAssignmentDateHeader(dateIso),
                            icon = Icons.Default.CalendarToday,
                            containerColor = theme.screenBg,
                            textColor = theme.textPrimary,
                            secondaryTextColor = theme.textSecondary,
                            onClick = {
                                val initial = parseDateOrToday(dateIso)
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        dateIso = LocalDate.of(year, month + 1, dayOfMonth)
                                            .format(isoFormatter)
                                    },
                                    initial.year,
                                    initial.monthValue - 1,
                                    initial.dayOfMonth
                                ).show()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_new_assignment_date")
                        )

                        HyperTextField(
                            value = teacher,
                            onValueChange = { teacher = it },
                            label = stringResource(R.string.add_assignment_teacher_optional),
                            placeholder = stringResource(R.string.add_assignment_teacher_placeholder),
                            containerColor = theme.screenBg,
                            textColor = theme.textPrimary,
                            secondaryTextColor = theme.textSecondary,
                            modifier = Modifier.testTag("input_new_assignment_teacher")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = theme.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.add_assignment_private_hint),
                        fontSize = 12.sp,
                        color = theme.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (!canSubmit) return@Button
                        onAdd(
                            selectedSubject.trim(),
                            text.trim(),
                            dateIso,
                            teacher.trim().ifEmpty { null },
                            deadline.trim().ifEmpty { null },
                            deadline.isNotBlank() && remindEveningBefore
                        )
                        onDismiss()
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = theme.textSecondary.copy(alpha = 0.22f),
                        disabledContentColor = theme.textSecondary.copy(alpha = 0.7f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("button_save_new_assignment")
                ) {
                    Text(
                        text = stringResource(R.string.add_assignment_submit),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun DeadlineChoiceChip(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (theme.isDark) 0.28f else 0.14f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            containerColor = theme.screenBg,
            labelColor = theme.textPrimary
        ),
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    )
}

private fun parseDateOrToday(isoDate: String): LocalDate {
    return try {
        if (isoDate.isBlank()) LocalDate.now() else LocalDate.parse(isoDate.trim())
    } catch (_: Exception) {
        LocalDate.now()
    }
}

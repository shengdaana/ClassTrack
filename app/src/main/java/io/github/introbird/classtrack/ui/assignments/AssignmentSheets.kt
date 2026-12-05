package io.github.introbird.classtrack.ui.assignments

import android.app.DatePickerDialog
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSubjectAssignmentSheet(
    subjectName: String,
    onDismiss: () -> Unit,
    onAdd: (text: String, dateIso: String, teacher: String?, deadline: String?) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val colorStyle = remember(subjectName, theme) {
        EventColorHelper.getColorStyleForSubject(subjectName, theme)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)) }
    var teacher by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf("") }
    var textError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("add_subject_assignment_sheet")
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "New assignment",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subjectName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorStyle.titleColor
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("add_assignment_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            HyperTextField(
                value = text,
                onValueChange = {
                    text = it
                    textError = it.isBlank()
                },
                label = "Assignment *",
                placeholder = "e.g. Read chapter notes",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                singleLine = false,
                isError = textError,
                errorMessage = if (textError) "Assignment text is required" else null,
                modifier = Modifier.testTag("input_new_assignment_text")
            )

            Spacer(modifier = Modifier.height(12.dp))

            HyperPickerField(
                label = "Class date",
                value = formatAssignmentDateHeader(dateIso),
                icon = Icons.Default.CalendarToday,
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                onClick = {
                    val initial = parseDateOrToday(dateIso)
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            dateIso = LocalDate.of(year, month + 1, dayOfMonth)
                                .format(DateTimeFormatter.ISO_LOCAL_DATE)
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

            Spacer(modifier = Modifier.height(12.dp))

            HyperTextField(
                value = teacher,
                onValueChange = { teacher = it },
                label = "Teacher (optional)",
                placeholder = "e.g. Prof. A. Mehta",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_new_assignment_teacher")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HyperPickerField(
                    label = "Deadline (optional)",
                    value = if (deadline.isBlank()) "No deadline" else formatAssignmentDateHeader(deadline),
                    icon = Icons.Default.Event,
                    containerColor = controlBg,
                    textColor = if (deadline.isBlank()) textSecondary else textPrimary,
                    secondaryTextColor = textSecondary,
                    onClick = {
                        val initial = parseDateOrToday(deadline)
                        DatePickerDialog(
                            context,
                            { _, year, month, dayOfMonth ->
                                deadline = LocalDate.of(year, month + 1, dayOfMonth)
                                    .format(DateTimeFormatter.ISO_LOCAL_DATE)
                            },
                            initial.year,
                            initial.monthValue - 1,
                            initial.dayOfMonth
                        ).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_new_assignment_deadline")
                )

                if (deadline.isNotBlank()) {
                    TextButton(
                        onClick = { deadline = "" },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("button_clear_new_deadline")
                    ) {
                        Text(
                            text = "Clear",
                            fontSize = 13.sp,
                            color = textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) {
                        textError = true
                        return@Button
                    }
                    onAdd(
                        trimmed,
                        dateIso,
                        teacher.trim().ifEmpty { null },
                        deadline.trim().ifEmpty { null }
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("button_save_new_assignment")
            ) {
                Text(
                    text = "Add assignment",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun parseDateOrToday(isoDate: String): LocalDate {
    return try {
        if (isoDate.isBlank()) LocalDate.now() else LocalDate.parse(isoDate.trim())
    } catch (_: Exception) {
        LocalDate.now()
    }
}

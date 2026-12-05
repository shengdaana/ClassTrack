package io.github.introbird.classtrack.ui.holidays

import android.app.DatePickerDialog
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.common.HyperPillChips
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidayManagementSheet(
    holidays: List<AcademicHoliday>,
    onAddHoliday: (name: String, date: String, type: HolidayType, isRecurring: Boolean, notes: String?) -> Unit,
    onDeleteHoliday: (holidayId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val primaryBtnBg = theme.primaryBtnBg
    val primaryBtnFg = theme.primaryBtnFg
    val holidayAccent = theme.holidayAccent

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddHolidayDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("holiday_management_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(holidayAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EventBusy,
                            contentDescription = null,
                            tint = holidayAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Academic Holidays",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textPrimary
                        )
                        Text(
                            text = "${holidays.size} holidays configured",
                            fontSize = 12.sp,
                            color = textSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { showAddHolidayDialog = true },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryBtnBg,
                    contentColor = primaryBtnFg
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("button_open_add_holiday")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Academic or Personal Holiday", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (holidays.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(controlBg)
                        .padding(vertical = 36.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No holidays registered.",
                        fontSize = 14.sp,
                        color = textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(holidays, key = { it.id }) { holiday ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(controlBg)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(holidayAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = holiday.holidayType.name.lowercase().replaceFirstChar { it.uppercase() },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = holidayAccent
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatHolidayDate(holiday.date),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = textSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = holiday.holidayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textPrimary
                                )
                                if (!holiday.notes.isNullOrBlank()) {
                                    Text(
                                        text = holiday.notes,
                                        fontSize = 12.sp,
                                        color = textSecondary
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onDeleteHoliday(holiday.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_delete_holiday_${holiday.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Holiday",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showAddHolidayDialog) {
        AddHolidayDialog(
            onDismiss = { showAddHolidayDialog = false },
            onAdd = { name, date, type, recurring, notes ->
                onAddHoliday(name, date, type, recurring, notes)
                showAddHolidayDialog = false
            }
        )
    }
}

@Composable
fun AddHolidayDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, date: String, type: HolidayType, isRecurring: Boolean, notes: String?) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val fieldBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    var name by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)) }
    var type by remember { mutableStateOf(HolidayType.NATIONAL) }
    var isRecurring by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    HyperDialog(
        title = "Add Academic Holiday",
        onDismissRequest = onDismiss,
        confirmLabel = "Add",
        confirmEnabled = name.isNotBlank() && date.isNotBlank(),
        onConfirm = {
            if (name.isNotBlank() && date.isNotBlank()) {
                onAdd(name, date, type, isRecurring, notes.ifBlank { null })
            }
        },
        confirmTestTag = "button_confirm_add_holiday"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HyperTextField(
                value = name,
                onValueChange = { name = it },
                label = "Holiday Name *",
                placeholder = "e.g. Independence Day, Semester Break",
                containerColor = fieldBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_holiday_name")
            )

            HyperPickerField(
                label = "Date *",
                value = formatHolidayDate(date),
                icon = Icons.Default.CalendarToday,
                containerColor = fieldBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                onClick = {
                    val current = parseHolidayDateOrToday(date)
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            date = LocalDate.of(year, month + 1, dayOfMonth)
                                .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        },
                        current.year,
                        current.monthValue - 1,
                        current.dayOfMonth
                    ).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_holiday_date")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Holiday Type",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = textSecondary
                )
                HyperPillChips(
                    items = HolidayType.entries,
                    selectedItem = type,
                    labelFor = { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
                    onSelect = { type = it },
                    selectedContainerColor = theme.holidayAccent,
                    selectedContentColor = theme.onCategoryAccent,
                    unselectedContainerColor = fieldBg,
                    tagFor = { "holiday_type_${it.name.lowercase()}" }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(fieldBg)
                    .clickable { isRecurring = !isRecurring }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Checkbox(
                    checked = isRecurring,
                    onCheckedChange = { isRecurring = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        uncheckedColor = textSecondary
                    )
                )
                Text(
                    text = "Annual Recurring Holiday",
                    fontSize = 13.sp,
                    color = textPrimary
                )
            }

            HyperTextField(
                value = notes,
                onValueChange = { notes = it },
                label = "Notes (optional)",
                placeholder = "e.g. Campus closed",
                containerColor = fieldBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary
            )
        }
    }
}

private fun formatHolidayDate(isoDate: String): String {
    return try {
        LocalDate.parse(isoDate.trim())
            .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
    } catch (_: Exception) {
        isoDate
    }
}

private fun parseHolidayDateOrToday(isoDate: String): LocalDate {
    return try {
        LocalDate.parse(isoDate.trim())
    } catch (_: Exception) {
        LocalDate.now()
    }
}

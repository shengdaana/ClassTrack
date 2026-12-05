package io.github.introbird.classtrack.ui.schedule

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.feed.CsvDetectedType
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.OfflineCsvBatchImporter
import io.github.introbird.classtrack.domain.feed.OfflineStagedCsvFile
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.schedule.components.HyperCategoryChips
import io.github.introbird.classtrack.ui.schedule.components.HyperColorChips
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditEventSheet(
    initialDate: LocalDate,
    event: TimetableEvent?,
    holidays: List<AcademicHoliday>,
    allEvents: List<TimetableEvent>,
    onDismiss: () -> Unit,
    onSave: (TimetableEvent, Boolean) -> Unit,
    defaultEventType: EventType = EventType.LECTURE,
    initialStartTime: String? = null,
    onToggleCancel: ((TimetableEvent) -> Unit)? = null,
    onDelete: ((TimetableEvent) -> Unit)? = null
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDeleteConfirmation by remember { mutableStateOf(false) }

    val resolvedInitialStart = remember(event, initialStartTime) {
        event?.startTime ?: initialStartTime?.takeIf { it.isNotBlank() } ?: "09:00"
    }
    val resolvedInitialEnd = remember(event, resolvedInitialStart) {
        event?.endTime ?: computeDefaultEndTime(resolvedInitialStart)
    }

    val initialSafeType = remember(event, defaultEventType) {
        val raw = event?.eventType ?: defaultEventType
        if (event == null && raw == EventType.PERSONAL) EventType.LECTURE else raw
    }
    var eventType by remember(event, initialSafeType) { mutableStateOf(initialSafeType) }
    var colorHex by remember(event) { mutableStateOf(event?.color) }
    var subject by remember(event) { mutableStateOf(event?.subject ?: "") }
    var topic by remember(event) { mutableStateOf(event?.topic ?: "") }
    var faculty by remember(event) { mutableStateOf(event?.faculty ?: "") }
    var venue by remember(event) { mutableStateOf(event?.venue ?: "") }
    var dateStr by remember(event, initialDate) {
        mutableStateOf(event?.date ?: initialDate.format(DateTimeFormatter.ISO_LOCAL_DATE))
    }
    var startTime by remember(event, resolvedInitialStart) { mutableStateOf(resolvedInitialStart) }
    var endTime by remember(event, resolvedInitialEnd) { mutableStateOf(resolvedInitialEnd) }
    var packageTag by remember(event) { mutableStateOf(event?.packageTag ?: "") }
    var hasTouchedSchedule by remember(event) { mutableStateOf(event != null) }

    var subjectError by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val sMinutes = ConflictDetector.parseMinutes(startTime)
    val eMinutes = ConflictDetector.parseMinutes(endTime)
    val hasInvalidTimeRange = sMinutes == -1 || eMinutes == -1 || eMinutes <= sMinutes

    // Non-blocking schedule conflict preview (holidays & overlaps)
    val liveWarnings = remember(dateStr, startTime, endTime, eventType, holidays, allEvents, event?.id) {
        val list = mutableListOf<String>()
        val hol = holidays.find { it.date == dateStr }
        if (hol != null && eventType != EventType.HOLIDAY) {
            list.add("Date is marked as Holiday: '${hol.holidayName}'")
        }
        val overlap = allEvents.find { ex ->
            ex.id != event?.id &&
                ex.date == dateStr &&
                !ex.isCancelled &&
                !FaTopicCodec.isFaEvent(ex) &&
                (event == null || !FaTopicCodec.isFaEvent(event)) &&
                ConflictDetector.timesOverlap(ex.startTime, ex.endTime, startTime, endTime)
        }
        if (overlap != null) {
            list.add("Overlaps with '${overlap.subject}' (${TimeFormatHelper.formatTimeRange(overlap.startTime, overlap.endTime, use24Hour)})")
        }
        list
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("add_edit_event_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (event == null) "New class" else "Edit class",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                    modifier = Modifier.testTag("edit_sheet_title")
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("edit_sheet_close_icon")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Live Conflict Warning (shown when editing or after user picks date/time)
            if (hasTouchedSchedule && liveWarnings.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = if (theme.isDark) 0.35f else 0.55f))
                        .padding(14.dp)
                        .testTag("edit_conflict_warning")
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Conflict",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Scheduling conflict",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                            liveWarnings.forEach { msg ->
                                Text(
                                    text = "• $msg",
                                    fontSize = 12.sp,
                                    color = textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Category Pills
            HyperCategoryChips(
                selectedType = eventType,
                onSelectType = { eventType = it },
                unselectedContainerColor = controlBg,
                unselectedTextColor = textSecondary,
                secondaryTextColor = textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Color Swatches
            HyperColorChips(
                selectedColorHex = colorHex,
                onSelectColorHex = { colorHex = it },
                unselectedContainerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Subject (full width)
            HyperTextField(
                value = subject,
                onValueChange = {
                    subject = it
                    subjectError = it.isBlank()
                    if (!subjectError && validationError?.contains("subject", ignoreCase = true) == true) {
                        validationError = null
                    }
                },
                label = "Subject *",
                placeholder = "e.g. Gross Anatomy, Pathology",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                isError = subjectError,
                errorMessage = if (subjectError) "Subject is required" else null,
                modifier = Modifier.testTag("input_subject")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Topic (full width)
            HyperTextField(
                value = topic,
                onValueChange = { topic = it },
                label = "Topic (optional)",
                placeholder = "e.g. Axilla dissection, Practical / SGL",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_topic")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Date Picker Field (formatted, no typed input)
            HyperPickerField(
                label = "Date",
                value = formatDisplayDate(dateStr),
                icon = Icons.Default.CalendarToday,
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                onClick = {
                    val current = parseLocalDateOrDefault(dateStr, initialDate)
                    DatePickerDialog(
                        context,
                        { _, year, month, dayOfMonth ->
                            dateStr = LocalDate.of(year, month + 1, dayOfMonth)
                                .format(DateTimeFormatter.ISO_LOCAL_DATE)
                            hasTouchedSchedule = true
                            validationError = null
                        },
                        current.year,
                        current.monthValue - 1,
                        current.dayOfMonth
                    ).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_date")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Start & End Time Pickers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HyperPickerField(
                    label = "Start",
                    value = TimeFormatHelper.formatTime(startTime, use24Hour),
                    icon = Icons.Default.Schedule,
                    containerColor = controlBg,
                    textColor = textPrimary,
                    secondaryTextColor = textSecondary,
                    isError = hasInvalidTimeRange && validationError != null,
                    onClick = {
                        val (hour, minute) = parseHourMinute(startTime, 9, 0)
                        TimePickerDialog(
                            context,
                            { _, selectedHour, selectedMinute ->
                                startTime = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute)
                                hasTouchedSchedule = true
                                validationError = null
                            },
                            hour,
                            minute,
                            use24Hour
                        ).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_start_time")
                )

                HyperPickerField(
                    label = "End",
                    value = TimeFormatHelper.formatTime(endTime, use24Hour),
                    icon = Icons.Default.Schedule,
                    containerColor = controlBg,
                    textColor = textPrimary,
                    secondaryTextColor = textSecondary,
                    isError = hasInvalidTimeRange && validationError != null,
                    onClick = {
                        val (hour, minute) = parseHourMinute(endTime, 10, 0)
                        TimePickerDialog(
                            context,
                            { _, selectedHour, selectedMinute ->
                                endTime = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute)
                                hasTouchedSchedule = true
                                validationError = null
                            },
                            hour,
                            minute,
                            use24Hour
                        ).show()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_end_time")
                )
            }

            if (hasInvalidTimeRange) {
                Text(
                    text = "End time (${TimeFormatHelper.formatTime(endTime, use24Hour)}) must be after start time (${TimeFormatHelper.formatTime(startTime, use24Hour)})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Venue (full width)
            HyperTextField(
                value = venue,
                onValueChange = { venue = it },
                label = "Venue",
                placeholder = "e.g. Lecture Gallery 1/2",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_venue")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Faculty (full width, stacked)
            HyperTextField(
                value = faculty,
                onValueChange = { faculty = it },
                label = "Faculty",
                placeholder = "e.g. Prof. Sengupta",
                containerColor = controlBg,
                textColor = textPrimary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_faculty")
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Package / Batch Tag at bottom as small secondary field
            HyperTextField(
                value = packageTag,
                onValueChange = { packageTag = it },
                label = "Package / Batch Tag (optional)",
                placeholder = "e.g. H1_2026-27",
                fontSize = 13.sp,
                containerColor = controlBg,
                textColor = textSecondary,
                secondaryTextColor = textSecondary,
                modifier = Modifier.testTag("input_package_tag")
            )

            if (!validationError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("edit_validation_error")
                ) {
                    Text(
                        text = validationError!!,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Full-width primary Save pill
            Button(
                onClick = {
                    val trimmedSubject = subject.trim()
                    if (trimmedSubject.isEmpty()) {
                        subjectError = true
                        validationError = "Please enter a subject before saving."
                        return@Button
                    }
                    val validDate = try {
                        LocalDate.parse(dateStr.trim()).format(DateTimeFormatter.ISO_LOCAL_DATE)
                    } catch (_: Exception) {
                        null
                    }
                    if (validDate == null) {
                        validationError = "Please select a valid date."
                        return@Button
                    }
                    val startMin = ConflictDetector.parseMinutes(startTime.trim())
                    val endMin = ConflictDetector.parseMinutes(endTime.trim())
                    if (startMin == -1 || endMin == -1) {
                        validationError = "Please select valid start and end times."
                        return@Button
                    }
                    if (endMin <= startMin) {
                        validationError = "End time (${TimeFormatHelper.formatTime(endTime, use24Hour)}) must be after start time (${TimeFormatHelper.formatTime(startTime, use24Hour)})."
                        return@Button
                    }

                    validationError = null
                    val toSave = TimetableEvent(
                        id = event?.id ?: UUID.randomUUID().toString(),
                        date = validDate,
                        startTime = startTime.trim(),
                        endTime = endTime.trim(),
                        subject = trimmedSubject,
                        topic = topic.trim().ifEmpty { null },
                        faculty = faculty.trim().ifEmpty { null },
                        venue = venue.trim().ifEmpty { null },
                        seriesId = event?.seriesId,
                        color = colorHex,
                        eventType = eventType,
                        originSource = event?.originSource ?: "MANUAL",
                        packageTag = packageTag.trim().ifEmpty { null },
                        isCancelled = event?.isCancelled ?: false,
                        isEdited = event?.isEdited ?: false,
                        slotKey = event?.slotKey,
                        createdAt = event?.createdAt ?: System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    )
                    onSave(toSave, liveWarnings.isNotEmpty())
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("button_save_event")
            ) {
                Text(
                    text = if (hasTouchedSchedule && liveWarnings.isNotEmpty()) "Save anyway" else "Save",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Quiet Close text button
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("button_close_event_sheet")
            ) {
                Text(
                    text = "Close",
                    fontSize = 14.sp,
                    color = textSecondary
                )
            }

            // Small secondary text actions when editing an existing class
            if (event != null && (onToggleCancel != null || onDelete != null)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onToggleCancel != null) {
                        TextButton(
                            onClick = {
                                onToggleCancel(event)
                            },
                            modifier = Modifier.testTag("sheet_button_toggle_cancel")
                        ) {
                            Text(
                                text = if (event.isCancelled) "Restore session" else "Cancel session",
                                fontSize = 13.sp,
                                color = if (event.isCancelled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (onDelete != null) {
                        TextButton(
                            onClick = {
                                if (event.seriesId.isNullOrBlank()) {
                                    showDeleteConfirmation = true
                                } else {
                                    onDelete(event)
                                }
                            },
                            modifier = Modifier.testTag("sheet_button_delete_event")
                        ) {
                            Text(
                                text = "Delete session",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmation && event != null && onDelete != null) {
        HyperDialog(
            title = "Delete 1 class?",
            onDismissRequest = { showDeleteConfirmation = false },
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirmation = false
                onDelete(event)
            },
            isDestructive = true,
            confirmTestTag = "dialog_confirm_delete_button"
        ) {
            Text(
                text = "Are you sure you want to delete '${event.subject}'?",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }
}

private fun formatDisplayDate(isoDate: String): String {
    return try {
        LocalDate.parse(isoDate.trim())
            .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
    } catch (_: Exception) {
        isoDate
    }
}

private fun parseLocalDateOrDefault(isoDate: String, fallback: LocalDate): LocalDate {
    return try {
        LocalDate.parse(isoDate.trim())
    } catch (_: Exception) {
        fallback
    }
}

private fun parseHourMinute(hhMm: String, defaultHour: Int, defaultMinute: Int): Pair<Int, Int> {
    val parts = hhMm.trim().split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: defaultHour
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: defaultMinute
    return hour to minute
}

private fun computeDefaultEndTime(start: String): String {
    return try {
        val (hour, minute) = parseHourMinute(start, 9, 0)
        val parsed = LocalTime.of(hour, minute)
        val end = if (parsed.hour >= 23) LocalTime.of(23, 59) else parsed.plusHours(1)
        end.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
    } catch (_: Exception) {
        "10:00"
    }
}

@Composable
fun CsvImportDialog(
    isProcessing: Boolean = false,
    stagedFiles: List<OfflineStagedCsvFile> = emptyList(),
    batchFilter: String = "",
    onBatchFilterChange: (String) -> Unit = {},
    onAddStagedFiles: (List<OfflineStagedCsvFile>) -> Unit = {},
    onChangeFileType: (fileId: String, type: CsvDetectedType) -> Unit = { _, _ -> },
    onRemoveStagedFile: (fileId: String) -> Unit = {},
    onConfirmBundleImport: () -> Unit = {},
    onOpenSetupGuide: () -> Unit = {},
    onDismiss: () -> Unit,
    onImport: (String, String) -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val fieldBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val primaryBtnBg = theme.primaryBtnBg
    val primaryBtnFg = theme.primaryBtnFg

    var showPasteMode by remember { mutableStateOf(false) }
    var csvContent by remember { mutableStateOf("") }
    var packageTag by remember {
        mutableStateOf("Schedule_${LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)}")
    }

    val openMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val newlyStaged = mutableListOf<OfflineStagedCsvFile>()
            var oversizedCount = 0
            for (uri in uris) {
                try {
                    var fileName: String? = null
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx != -1 && cursor.moveToFirst()) {
                            fileName = cursor.getString(nameIdx)
                        }
                    }
                    val resolvedName = fileName ?: uri.lastPathSegment ?: "schedule.csv"
                    val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(FeedConfig.MAX_DOWNLOAD_BYTES + 1)
                        var total = 0
                        while (total < buffer.size) {
                            val read = stream.read(buffer, total, buffer.size - total)
                            if (read <= 0) break
                            total += read
                        }
                        if (total > FeedConfig.MAX_DOWNLOAD_BYTES) {
                            oversizedCount++
                            null
                        } else {
                            buffer.copyOf(total)
                        }
                    } ?: continue

                    val text = String(rawBytes, StandardCharsets.UTF_8)
                    val clean = if (text.startsWith("\uFEFF")) text.substring(1) else text
                    val staged = OfflineCsvBatchImporter.stageFile(
                        id = "${resolvedName}_${System.nanoTime()}",
                        fileName = resolvedName,
                        csvContent = clean,
                        byteSize = rawBytes.size
                    )
                    newlyStaged.add(staged)
                } catch (e: Exception) {
                    Toast.makeText(context, "Could not read file: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            if (oversizedCount > 0) {
                Toast.makeText(context, "$oversizedCount file(s) skipped (2 MB limit)", Toast.LENGTH_SHORT).show()
            }
            if (newlyStaged.isNotEmpty()) {
                onAddStagedFiles(newlyStaged)
            }
        }
    }

    val canConfirmFiles = !showPasteMode && stagedFiles.any { it.isValid }
    val canConfirmPaste = showPasteMode && csvContent.isNotBlank()

    HyperDialog(
        title = "Import CSV files",
        onDismissRequest = { if (!isProcessing) onDismiss() },
        confirmLabel = if (isProcessing) "Processing..." else "Import",
        confirmEnabled = (canConfirmFiles || canConfirmPaste) && !isProcessing,
        onConfirm = {
            if (isProcessing) return@HyperDialog
            if (showPasteMode && csvContent.isNotBlank()) {
                onImport(csvContent, packageTag)
            } else if (stagedFiles.any { it.isValid }) {
                onConfirmBundleImport()
            }
        },
        confirmTestTag = "button_confirm_csv_import"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Pick one or multiple CSV files (manifest, batches, pattern, rotation, changes, FA, holidays, announcements, assignments).",
                fontSize = 12.5.sp,
                color = textSecondary,
                lineHeight = 17.sp
            )

            Button(
                onClick = {
                    showPasteMode = false
                    openMultipleLauncher.launch(
                        arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
                    )
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryBtnBg,
                    contentColor = primaryBtnFg
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("button_import_from_file"),
                enabled = !isProcessing
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (stagedFiles.isEmpty()) "Choose CSV files" else "Add more CSV files",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (stagedFiles.isNotEmpty() && !showPasteMode) {
                stagedFiles.forEach { file ->
                    StagedCsvFileRow(
                        file = file,
                        enabled = !isProcessing,
                        onSelectType = { newType -> onChangeFileType(file.id, newType) },
                        onRemove = { onRemoveStagedFile(file.id) }
                    )
                }

                HyperTextField(
                    value = batchFilter,
                    onValueChange = { if (!isProcessing) onBatchFilterChange(it) },
                    label = "Optional batch filter (blank = all rows)",
                    placeholder = "e.g. A1 or H1",
                    containerColor = fieldBg,
                    textColor = textPrimary,
                    secondaryTextColor = textSecondary,
                    modifier = Modifier.testTag("input_offline_batch_filter")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { showPasteMode = !showPasteMode },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_toggle_paste_csv")
                ) {
                    Icon(
                        imageVector = if (showPasteMode) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = theme.lectureAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showPasteMode) "Use selected files" else "Paste CSV text",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.lectureAccent
                    )
                }

                TextButton(
                    onClick = onOpenSetupGuide,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_csv_open_setup_guide")
                ) {
                    Icon(
                        imageVector = Icons.Default.HelpOutline,
                        contentDescription = null,
                        tint = textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Formats",
                        fontSize = 12.5.sp,
                        color = textSecondary
                    )
                }
            }

            if (showPasteMode) {
                HyperTextField(
                    value = packageTag,
                    onValueChange = { if (!isProcessing) packageTag = it },
                    label = "Batch / Package Tag",
                    placeholder = "e.g. Semester_Schedule",
                    containerColor = fieldBg,
                    textColor = textPrimary,
                    secondaryTextColor = textSecondary,
                    modifier = Modifier.testTag("input_batch_package_tag")
                )

                HyperTextField(
                    value = csvContent,
                    onValueChange = { if (!isProcessing) csvContent = it },
                    label = "CSV Raw Data",
                    placeholder = "date,startTime,endTime,subject,...",
                    containerColor = fieldBg,
                    textColor = textPrimary,
                    secondaryTextColor = textSecondary,
                    singleLine = false,
                    modifier = Modifier.testTag("input_csv_raw")
                )
            }

            if (isProcessing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Parsing and importing files...",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun StagedCsvFileRow(
    file: OfflineStagedCsvFile,
    enabled: Boolean,
    onSelectType: (CsvDetectedType) -> Unit,
    onRemove: () -> Unit
) {
    val theme = LocalAppTheme.current
    var typeMenuOpen by remember { mutableStateOf(false) }
    val statusAccent = if (file.isValid) theme.practicalAccent else theme.examAccent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(theme.screenBg)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("staged_csv_${file.fileName}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (file.isValid) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = statusAccent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = file.fileName,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
            val subtitle = file.inspection.error
                ?: file.inspection.summaryText.ifBlank { "${file.inspection.dataRowCount} rows" }
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = if (file.inspection.error != null) theme.examAccent else theme.textSecondary,
                lineHeight = 15.sp
            )
            Box {
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(theme.surfaceVariantBg)
                        .clickable(enabled = enabled) { typeMenuOpen = true }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Type: ${file.selectedType.displayLabel}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.textPrimary
                    )
                }
                DropdownMenu(
                    expanded = typeMenuOpen,
                    onDismissRequest = { typeMenuOpen = false }
                ) {
                    CsvDetectedType.entries
                        .filter { it != CsvDetectedType.UNKNOWN }
                        .forEach { candidate ->
                            DropdownMenuItem(
                                text = { Text(candidate.displayLabel) },
                                onClick = {
                                    typeMenuOpen = false
                                    onSelectType(candidate)
                                }
                            )
                        }
                }
            }
        }
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Remove file",
                tint = theme.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun ConflictResolutionDialog(
    conflicts: List<ConflictDetector.Conflict>,
    totalEvents: Int,
    onSkipConflicts: () -> Unit,
    onReplaceConflicts: () -> Unit,
    onForceAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val fieldBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val primaryBtnBg = theme.primaryBtnBg
    val primaryBtnFg = theme.primaryBtnFg

    HyperDialog(
        title = "Timetable Conflicts Detected",
        onDismissRequest = onDismiss,
        confirmLabel = null,
        dismissLabel = "Cancel import"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Found ${conflicts.size} conflicts in $totalEvents imported events. Choose how to proceed:",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )

            conflicts.take(5).forEach { conflict ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = if (theme.isDark) 0.3f else 0.45f))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = conflict.type.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = conflict.newEvent.date,
                            fontSize = 11.sp,
                            color = textSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    val use24HourDialog = LocalUse24HourFormat.current
                    Text(
                        text = "New: ${conflict.newEvent.subject} (${TimeFormatHelper.formatTimeRange(conflict.newEvent.startTime, conflict.newEvent.endTime, use24HourDialog)})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary
                    )
                    Text(
                        text = conflict.message,
                        fontSize = 12.sp,
                        color = textSecondary
                    )
                }
            }

            if (conflicts.size > 5) {
                Text(
                    text = "+ ${conflicts.size - 5} more conflicts...",
                    fontSize = 12.sp,
                    color = textSecondary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSkipConflicts,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryBtnBg,
                    contentColor = primaryBtnFg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("button_conflict_skip")
            ) {
                Text("Skip Conflicting Events (Safe)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            Button(
                onClick = onReplaceConflicts,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = fieldBg,
                    contentColor = textPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("button_conflict_replace")
            ) {
                Text("Cancel Overlapping & Import New", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }

            TextButton(
                onClick = onForceAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("button_conflict_force_all")
            ) {
                Text(
                    "Force Import All (Ignore Overlaps)",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun CsvExportDialog(
    csvContent: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val fieldBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(csvContent.toByteArray(StandardCharsets.UTF_8))
                    outputStream.flush()
                }
                Toast.makeText(context, "Saved timetable_export.csv successfully!", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to save file: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    HyperDialog(
        title = "Export Timetable CSV",
        onDismissRequest = onDismiss,
        confirmLabel = "Copy CSV",
        dismissLabel = "Close",
        onConfirm = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("ClassTrack Timetable CSV", csvContent)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "CSV copied to clipboard!", Toast.LENGTH_SHORT).show()
            onDismiss()
        },
        confirmTestTag = "button_copy_csv"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Save to your device, share, or copy raw CSV data:",
                fontSize = 13.sp,
                color = textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { createDocumentLauncher.launch("timetable_export.csv") },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fieldBg,
                        contentColor = textPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("button_save_csv_file")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save file", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Timetable Export")
                            putExtra(Intent.EXTRA_TEXT, csvContent)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Timetable CSV"))
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = fieldBg,
                        contentColor = textPrimary
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("button_share_csv")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", fontSize = 12.sp)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(fieldBg)
                    .padding(12.dp)
            ) {
                Text(
                    text = csvContent,
                    fontSize = 11.sp,
                    color = textPrimary,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun PackageManagerDialog(
    packages: List<String>,
    onDeletePackage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val fieldBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    HyperDialog(
        title = "Batch & Package Tags",
        onDismissRequest = onDismiss,
        confirmLabel = "Done",
        dismissLabel = null,
        onConfirm = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Deleting a tag removes all classes belonging to that batch or import package.",
                fontSize = 13.sp,
                color = textSecondary
            )

            if (packages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(fieldBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No tagged batches found.",
                        fontSize = 14.sp,
                        color = textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(packages) { tag ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(fieldBg)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textPrimary
                                )
                                Text(
                                    text = "Batch / package tag",
                                    fontSize = 12.sp,
                                    color = textSecondary
                                )
                            }
                            IconButton(
                                onClick = { onDeletePackage(tag) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("btn_delete_pkg_$tag")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Batch",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

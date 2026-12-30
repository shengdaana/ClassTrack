package io.github.introbird.classtrack.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.data.model.ImportedEventDetail
import io.github.introbird.classtrack.domain.details.DetailsCsvParser
import io.github.introbird.classtrack.domain.details.DetailsImportReport
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.nio.charset.StandardCharsets

@Composable
fun AddDetailsWithAiScreen(
    savedDetails: List<ImportedEventDetail>,
    lastImportReport: DetailsImportReport?,
    onImportCsv: (String) -> Unit,
    onClearAll: () -> Unit,
    onClearSubject: (String) -> Unit,
    onNotice: (String) -> Unit,
    onNavigateBack: () -> Unit
) {
    BackHandler { onNavigateBack() }
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val promptText = stringResource(R.string.ai_details_prompt_text)

    var csvDraft by remember { mutableStateOf("") }
    var reportExpanded by remember { mutableStateOf(true) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingClearSubject by remember { mutableStateOf<Pair<String, String>?>(null) }

    val distinctSubjects = remember(savedDetails) {
        savedDetails.map { it.normalizedSubject to it.displaySubject }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    val openCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > DetailsCsvParser.MAX_BYTES) {
                        onNotice("File is larger than 1 MB.")
                        return@rememberLauncherForActivityResult
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            if (bytes != null) {
                csvDraft = bytes.toString(StandardCharsets.UTF_8)
                onImportCsv(csvDraft)
            }
        } catch (_: Exception) {
            onNotice("Could not read that CSV file.")
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val csv = DetailsCsvParser.exportToCsv(savedDetails)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(StandardCharsets.UTF_8))
            }
            onNotice("Exported ${savedDetails.size} detail(s).")
        } catch (_: Exception) {
            onNotice("Could not export details CSV.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("add_details_with_ai_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(theme.surfaceBg)
                    .clickable { onNavigateBack() }
                    .testTag("btn_ai_details_back"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = theme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.ai_details_screen_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = theme.surfaceBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = theme.practicalAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.ai_details_privacy_line),
                                fontSize = 12.5.sp,
                                color = theme.textSecondary,
                                lineHeight = 17.sp
                            )
                        }
                        Text(
                            text = stringResource(R.string.ai_details_step_1),
                            fontSize = 13.5.sp,
                            color = theme.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.ai_details_step_2),
                            fontSize = 13.5.sp,
                            color = theme.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.ai_details_step_3),
                            fontSize = 13.5.sp,
                            color = theme.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("ClassTrack AI Prompt", promptText))
                                onNotice(context.getString(R.string.ai_details_prompt_copied))
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_copy_ai_prompt")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.ai_details_copy_prompt))
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = theme.surfaceBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_choose_details_csv")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.ai_details_choose_file))
                        }

                        OutlinedTextField(
                            value = csvDraft,
                            onValueChange = { csvDraft = it },
                            label = { Text(stringResource(R.string.ai_details_paste_label)) },
                            placeholder = { Text(stringResource(R.string.ai_details_paste_placeholder)) },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_ai_details_csv")
                        )

                        Button(
                            onClick = { onImportCsv(csvDraft) },
                            enabled = csvDraft.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_import_ai_details")
                        ) {
                            Text(
                                text = stringResource(R.string.ai_details_import_button),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (lastImportReport != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = theme.surfaceBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("card_ai_details_report")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clickable { reportExpanded = !reportExpanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.ai_details_report_title),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = lastImportReport.summaryLine,
                                        fontSize = 12.5.sp,
                                        color = theme.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (reportExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (reportExpanded) "Collapse report" else "Expand report",
                                    tint = theme.textSecondary
                                )
                            }
                            if (reportExpanded) {
                                if (lastImportReport.skippedHolidaysOrSundays > 0) {
                                    Text(
                                        text = stringResource(
                                            R.string.ai_details_report_skipped_off,
                                            lastImportReport.skippedHolidaysOrSundays
                                        ),
                                        fontSize = 12.sp,
                                        color = theme.textSecondary
                                    )
                                }
                                if (lastImportReport.skippedInvalidRows > 0) {
                                    Text(
                                        text = stringResource(
                                            R.string.ai_details_report_skipped_invalid,
                                            lastImportReport.skippedInvalidRows
                                        ),
                                        fontSize = 12.sp,
                                        color = theme.textSecondary
                                    )
                                }
                                if (lastImportReport.unmatchedRows.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.ai_details_report_unmatched),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = theme.textPrimary
                                    )
                                    lastImportReport.unmatchedRows.take(25).forEach { line ->
                                        Text(
                                            text = "• $line",
                                            fontSize = 12.sp,
                                            color = theme.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = theme.surfaceBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ai_details_saved_count, savedDetails.size),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary
                        )

                        if (distinctSubjects.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.ai_details_clear_subject_label),
                                fontSize = 12.sp,
                                color = theme.textSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                distinctSubjects.forEach { (norm, label) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { pendingClearSubject = norm to label },
                                        label = { Text(label, fontSize = 12.sp) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("classtrack-details.csv") },
                            enabled = savedDetails.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_export_ai_details")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.ai_details_export_button))
                        }

                        TextButton(
                            onClick = { confirmClearAll = true },
                            enabled = savedDetails.isNotEmpty(),
                            colors = ButtonDefaults.textButtonColors(contentColor = theme.errorColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_clear_all_ai_details")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.ai_details_clear_all_button))
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(stringResource(R.string.ai_details_clear_confirm_title)) },
            text = { Text(stringResource(R.string.ai_details_clear_confirm_all)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        onClearAll()
                    }
                ) { Text("Clear all", color = theme.errorColor) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }

    pendingClearSubject?.let { (norm, label) ->
        AlertDialog(
            onDismissRequest = { pendingClearSubject = null },
            title = { Text(stringResource(R.string.ai_details_clear_confirm_title)) },
            text = { Text(stringResource(R.string.ai_details_clear_confirm_subject, label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingClearSubject = null
                        onClearSubject(norm)
                    }
                ) { Text("Clear $label", color = theme.errorColor) }
            },
            dismissButton = {
                TextButton(onClick = { pendingClearSubject = null }) { Text("Cancel") }
            }
        )
    }
}

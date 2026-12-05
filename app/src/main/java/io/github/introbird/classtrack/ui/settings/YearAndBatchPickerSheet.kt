package io.github.introbird.classtrack.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.common.TimetableProgramSelector
import io.github.introbird.classtrack.ui.common.YearProgramStepContent
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearAndBatchPickerSheet(
    currentProgramId: String,
    selectedBatch: String,
    rollNumberInput: String,
    hasExistingEvents: Boolean,
    availablePrograms: List<TimetableProgram> = emptyList(),
    onRollNumberChange: (String) -> Unit,
    onSelectBatch: (String) -> Unit,
    onConfirmLoadProgram: (programId: String, batch: String) -> Unit,
    onUseOwnCsv: () -> Unit,
    onOpenSetupGuide: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val chipBg = theme.surfaceVariantBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember { mutableIntStateOf(1) }
    var draftProgramId by remember(currentProgramId, availablePrograms) {
        mutableStateOf(
            if (TimetableRegistry.isCustomCsv(currentProgramId)) {
                availablePrograms.firstOrNull { it.isAvailable }?.id ?: currentProgramId
            } else {
                currentProgramId
            }
        )
    }
    var pendingConfirmProgramId by remember { mutableStateOf<String?>(null) }

    val draftProgram = remember(draftProgramId, availablePrograms) {
        TimetableRegistry.findProgram(draftProgramId, availablePrograms)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("year_batch_picker_sheet")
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
                if (step == 2) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(chipBg)
                            .clickable { step = 1 }
                            .testTag("btn_picker_back_step1"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                }

                Text(
                    text = if (step == 1) "Change class or batch" else "Select batch",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("btn_close_year_batch_picker")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (step == 1) {
                YearProgramStepContent(
                    selectedProgramId = currentProgramId,
                    programs = availablePrograms,
                    onSelectProgram = { chosen ->
                        draftProgramId = chosen.id
                        if (chosen.hasBatches) {
                            step = 2
                        } else if (hasExistingEvents || currentProgramId != chosen.id) {
                            pendingConfirmProgramId = chosen.id
                        } else {
                            onConfirmLoadProgram(chosen.id, chosen.defaultBatchCode)
                            onDismiss()
                        }
                    },
                    onUseOwnCsv = {
                        onDismiss()
                        onUseOwnCsv()
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.TextButton(
                    onClick = {
                        onDismiss()
                        onOpenSetupGuide()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_picker_open_setup_guide")
                ) {
                    Text(
                        text = "Connect manifest link or test a tab",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.lectureAccent
                    )
                }
            } else {
                TimetableProgramSelector(
                    program = draftProgram,
                    selectedBatch = selectedBatch,
                    rollNumberInput = rollNumberInput,
                    onRollNumberChange = onRollNumberChange,
                    onSelectBatch = onSelectBatch,
                    onLoadClick = {
                        if (hasExistingEvents || currentProgramId != draftProgram.id) {
                            pendingConfirmProgramId = draftProgram.id
                        } else {
                            onConfirmLoadProgram(draftProgram.id, selectedBatch)
                            onDismiss()
                        }
                    },
                    loadButtonLabel = "Load my timetable",
                    loadButtonTestTag = "btn_picker_load_timetable"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    pendingConfirmProgramId?.let { targetProgramId ->
        val targetProgram = TimetableRegistry.findProgram(targetProgramId, availablePrograms)
        val batchSuffix = if (targetProgram.hasBatches) " ($selectedBatch)" else ""
        HyperDialog(
            title = "Switch to ${targetProgram.title}$batchSuffix?",
            onDismissRequest = { pendingConfirmProgramId = null },
            confirmLabel = "Load timetable",
            onConfirm = {
                pendingConfirmProgramId = null
                onConfirmLoadProgram(targetProgramId, selectedBatch)
                onDismiss()
            },
            confirmTestTag = "btn_confirm_program_switch",
            dismissTestTag = "btn_cancel_program_switch"
        ) {
            Text(
                text = "Only unedited sessions from the previous schedule feed are replaced. Your edited classes, personal reminders, assignments, and CSV-imported events stay untouched.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }
}

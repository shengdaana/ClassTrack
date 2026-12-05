package io.github.introbird.classtrack.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun TimetableProgramSelector(
    program: TimetableProgram,
    selectedBatch: String,
    rollNumberInput: String,
    onRollNumberChange: (String) -> Unit,
    onSelectBatch: (String) -> Unit,
    onLoadClick: () -> Unit,
    modifier: Modifier = Modifier,
    loadButtonLabel: String = "Load my timetable",
    loadButtonTestTag: String = "btn_load_builtin_timetable"
) {
    val theme = LocalAppTheme.current
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val fieldBg = theme.surfaceVariantBg
    val primaryBtnBg = theme.primaryBtnBg
    val primaryBtnFg = theme.primaryBtnFg

    val availableLetters = program.batches.map { it.letter }.distinct()
    val selectedLetter = selectedBatch.firstOrNull { it.isLetter() }?.uppercaseChar()
        ?.takeIf { it in availableLetters } ?: availableLetters.firstOrNull()
    val hasSubBatches = program.batches.any { b -> program.batches.count { it.letter == b.letter } > 1 }
    val subBatchesForLetter = if (selectedLetter != null) {
        program.batches.filter { it.letter == selectedLetter }
    } else {
        emptyList()
    }
    val activeBatchCode = when {
        program.batches.any { it.code.equals(selectedBatch, ignoreCase = true) } -> selectedBatch
        subBatchesForLetter.isNotEmpty() -> subBatchesForLetter.first().code
        program.batches.isNotEmpty() -> program.batches.first().code
        else -> selectedBatch
    }
    val parsedRoll = rollNumberInput.trim().toIntOrNull()
    val matchedBatch = if (program.hasRollRanges) parsedRoll?.let { program.resolveBatchForRoll(it) } else null
    val showRollError = program.hasRollRanges && rollNumberInput.isNotBlank() && matchedBatch == null

    Column(modifier = modifier.fillMaxWidth()) {
        // Program badge header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(fieldBg.copy(alpha = if (theme.isDark) 0.7f else 0.55f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = null,
                    tint = theme.practicalAccent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = program.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary
                )
                Text(
                    text = program.subtitle,
                    fontSize = 11.5.sp,
                    color = textSecondary
                )
            }
        }

        if (program.hasBatches) {
            Spacer(modifier = Modifier.height(14.dp))

            if (program.hasRollRanges) {
                OutlinedTextField(
                    value = rollNumberInput,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() }.take(3)
                        onRollNumberChange(filtered)
                    },
                    label = { Text("Roll number (${program.minRoll}–${program.maxRoll})") },
                    placeholder = { Text("e.g. 101") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = fieldBg,
                        unfocusedContainerColor = fieldBg,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_roll_number")
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(
                text = when {
                    showRollError -> "Enter a roll number between ${program.minRoll} and ${program.maxRoll}"
                    matchedBatch != null -> "Roll $parsedRoll → Batch ${matchedBatch.code} (Rolls ${matchedBatch.rollFrom}–${matchedBatch.rollTo})"
                    program.hasRollRanges -> "Or pick your batch below · Selected: Batch $activeBatchCode"
                    else -> "Pick your batch below · Selected: Batch $activeBatchCode"
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = when {
                    showRollError -> theme.examAccent
                    matchedBatch != null -> theme.practicalAccent
                    else -> textSecondary
                },
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("roll_number_feedback")
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (hasSubBatches && selectedLetter != null) {
                HyperPillChips(
                    items = availableLetters,
                    selectedItem = selectedLetter,
                    labelFor = { it.toString() },
                    onSelect = { letter ->
                        val nextCodes = program.batches.filter { it.letter == letter }
                        val sameSub = activeBatchCode.dropWhile { it.isLetter() }
                        val match = nextCodes.firstOrNull {
                            it.code.dropWhile { ch -> ch.isLetter() }.equals(sameSub, ignoreCase = true)
                        } ?: nextCodes.firstOrNull()
                        onSelectBatch(match?.code ?: "${letter}1")
                    },
                    tagFor = { "chip_batch_letter_$it" }
                )

                if (subBatchesForLetter.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))

                    HyperPillChips(
                        items = subBatchesForLetter.map { it.code },
                        selectedItem = activeBatchCode,
                        labelFor = { it },
                        onSelect = { code -> onSelectBatch(code) },
                        scrollable = subBatchesForLetter.size > 3,
                        tagFor = { code -> "chip_sub_batch_${code.dropWhile { ch -> ch.isLetter() }.ifEmpty { code }}" }
                    )
                }
            } else {
                val codes = program.batches.map { it.code }
                HyperPillChips(
                    items = codes,
                    selectedItem = activeBatchCode,
                    labelFor = { it },
                    onSelect = { code -> onSelectBatch(code) },
                    scrollable = codes.size > 4,
                    tagFor = { "chip_batch_letter_$it" }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onLoadClick,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = primaryBtnBg,
                contentColor = primaryBtnFg
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag(loadButtonTestTag)
        ) {
            Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = loadButtonLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

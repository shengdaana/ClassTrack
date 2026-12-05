package io.github.introbird.classtrack.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableRegistry
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun YearProgramStepContent(
    selectedProgramId: String,
    onSelectProgram: (TimetableProgram) -> Unit,
    onUseOwnCsv: () -> Unit,
    modifier: Modifier = Modifier,
    programs: List<TimetableProgram> = emptyList()
) {
    val theme = LocalAppTheme.current
    val cardBg = if (theme.isDark) theme.surfaceVariantBg.copy(alpha = 0.65f) else theme.screenBg
    val selectedCardBg = MaterialTheme.colorScheme.primary.copy(alpha = if (theme.isDark) 0.18f else 0.08f)
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val comingSoonBg = if (theme.isDark) theme.screenBg else theme.surfaceVariantBg

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("step_choose_year"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Choose your class",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = textPrimary,
            modifier = Modifier.testTag("title_choose_year")
        )

        if (programs.isEmpty()) {
            Text(
                text = "No classes loaded from a manifest link yet. Import CSV files from your device or go back to paste a class link.",
                fontSize = 13.sp,
                color = textSecondary,
                lineHeight = 18.sp
            )
        }

        programs.forEach { program ->
            val isSelected = program.isAvailable && program.id == selectedProgramId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 60.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) selectedCardBg else cardBg)
                    .then(
                        if (program.isAvailable) {
                            Modifier.clickable { onSelectProgram(program) }
                        } else {
                            Modifier.alpha(0.58f)
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("program_card_${program.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (program.isAvailable) {
                                theme.practicalAccent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)
                            } else {
                                textSecondary.copy(alpha = 0.14f)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (program.isAvailable) Icons.Default.School else Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (program.isAvailable) theme.practicalAccent else textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = program.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary
                    )
                    Text(
                        text = program.subtitle,
                        fontSize = 12.sp,
                        color = textSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (program.isAvailable) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Select",
                            tint = textSecondary
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(comingSoonBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("program_coming_soon_${program.id}")
                    ) {
                        Text(
                            text = "Coming soon",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = textSecondary
                        )
                    }
                }
            }
        }

        // Custom CSV Option Card
        val isCsvActive = TimetableRegistry.isCustomCsv(selectedProgramId)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (isCsvActive) selectedCardBg else cardBg)
                .clickable { onUseOwnCsv() }
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .testTag("card_use_own_csv"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = theme.lectureAccent,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Use my own timetable file",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textPrimary
                )
                Text(
                    text = "Import classes, patterns, or schedule files",
                    fontSize = 12.sp,
                    color = textSecondary
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Import CSV",
                tint = textSecondary
            )
        }
    }
}

package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun SyllabusDialog(
    event: TimetableEvent,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val style = remember(event, theme) { EventColorHelper.getColorStyle(event, theme) }
    val (decodedTitle, decodedSyllabus) = remember(event.topic) { FaTopicCodec.decode(event.topic) }
    val syllabusLines = remember(decodedSyllabus) { parseAssessmentSyllabusTopics(decodedSyllabus) }
    val subjectLabel = remember(event, style.isPosting) { event.displaySubject(style.isPosting) }
    val titleLabel = decodedTitle.ifBlank { event.examBadgeLabel() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("syllabus_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = theme.screenBg,
            contentColor = theme.textPrimary,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(style.containerColor)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = subjectLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = style.titleColor
                        )
                    }
                    Text(
                        text = event.examBadgeLabel(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = titleLabel,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    lineHeight = 25.sp,
                    modifier = Modifier.testTag("syllabus_dialog_title")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(theme.surfaceBg)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                        .testTag("syllabus_dialog_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MenuBook,
                            contentDescription = null,
                            tint = style.titleColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Syllabus",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textSecondary
                        )
                    }

                    if (syllabusLines.isEmpty()) {
                        Text(
                            text = decodedSyllabus,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = theme.textPrimary
                        )
                    } else {
                        syllabusLines.forEach { line ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "•",
                                    fontSize = 14.sp,
                                    color = style.titleColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = line,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = theme.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.primaryBtnBg,
                        contentColor = theme.primaryBtnFg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("syllabus_dialog_close_btn")
                ) {
                    Text(
                        text = "Close",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

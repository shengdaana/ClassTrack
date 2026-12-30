package io.github.introbird.classtrack.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.introbird.classtrack.domain.feed.FeedCheckHistoryEntry
import io.github.introbird.classtrack.domain.feed.FeedCheckReport
import io.github.introbird.classtrack.domain.feed.FeedDiagnosticEntry
import io.github.introbird.classtrack.domain.feed.FeedFailureReasonFormatter
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import io.github.introbird.classtrack.ui.theme.LocalUse24HourFormat
import java.util.Locale

@Composable
fun LastCheckReportDialog(
    report: FeedCheckReport?,
    onDismiss: () -> Unit,
    onCopied: () -> Unit,
    history: List<FeedCheckHistoryEntry> = emptyList()
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val use24Hour = LocalUse24HourFormat.current
    val checkedAtText = if (report != null && report.checkedAtMillis > 0L) {
        TimeFormatHelper.formatInstantDateTime(
            epochMillis = report.checkedAtMillis,
            includeYear = true,
            use24Hour = use24Hour
        )
    } else {
        "No checks recorded yet"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
                .testTag("last_check_report_dialog"),
            shape = RoundedCornerShape(28.dp),
            color = theme.surfaceBg,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "Last check report",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (report != null) {
                        "$checkedAtText · ${report.triggerLabel}"
                    } else if (history.isNotEmpty()) {
                        "${history.size} recent checks recorded"
                    } else {
                        "Run Check for updates to see manifest and feed details."
                    },
                    fontSize = 12.5.sp,
                    color = theme.textSecondary
                )

                if (report != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(theme.surfaceVariantBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = FeedFailureReasonFormatter.toPlainReason(report.summaryLine.ifBlank { "Checked" }),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textPrimary
                        )
                        report.timingsMs?.let { timings ->
                            Text(
                                text = timings.formatSummaryLine(),
                                fontSize = 11.5.sp,
                                color = theme.textSecondary,
                                modifier = Modifier.testTag("last_check_stage_timings")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .testTag("last_check_report_scroll"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (report == null && history.isEmpty()) {
                        Text(
                            text = "No report available yet.",
                            fontSize = 13.5.sp,
                            color = theme.textSecondary
                        )
                    } else {
                        if (report != null) {
                            if (report.manifestWarnings.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(theme.examAccent.copy(alpha = if (theme.isDark) 0.16f else 0.09f))
                                        .padding(12.dp)
                                        .testTag("report_manifest_warnings"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = theme.examAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Manifest warnings (${report.manifestWarnings.size})",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = theme.examAccent
                                        )
                                    }
                                    report.manifestWarnings.forEach { warning ->
                                        Text(
                                            text = "• $warning",
                                            fontSize = 12.sp,
                                            color = theme.textPrimary,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }

                            report.entries.forEach { entry ->
                                ReportFeedRow(entry = entry)
                            }
                        }

                        if (history.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("section_recent_check_history"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Recent checks (${history.size}/30)",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.textPrimary
                                )
                                history.forEachIndexed { index, item ->
                                    CheckHistoryRow(
                                        entry = item,
                                        index = index,
                                        use24Hour = use24Hour
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (report != null || history.isNotEmpty()) {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val shareText = buildShareableReportText(
                                    report = report,
                                    history = history,
                                    use24Hour = use24Hour
                                )
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText("ClassTrack Feed Report", shareText)
                                )
                                onCopied()
                            },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = theme.surfaceVariantBg,
                                contentColor = theme.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_copy_last_check_report")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Copy report",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_close_last_check_report")
                    ) {
                        Text(
                            text = "Close",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.lectureAccent
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckHistoryRow(
    entry: FeedCheckHistoryEntry,
    index: Int,
    use24Hour: Boolean
) {
    val theme = LocalAppTheme.current
    val timeText = TimeFormatHelper.formatInstantDateTime(
        epochMillis = entry.checkedAtMillis,
        includeYear = false,
        use24Hour = use24Hour
    )
    val durationText = formatHistoryDuration(entry.durationMs)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(theme.surfaceVariantBg.copy(alpha = if (theme.isDark) 0.45f else 0.6f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("check_history_row_$index"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$timeText · ${entry.triggerLabel}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
            if (durationText != null) {
                Text(
                    text = durationText,
                    fontSize = 11.sp,
                    color = theme.textSecondary
                )
            }
        }
        Text(
            text = FeedFailureReasonFormatter.toPlainReason(entry.outcomeSummary),
            fontSize = 11.5.sp,
            color = theme.textSecondary,
            lineHeight = 15.sp
        )
    }
}

private fun formatHistoryDuration(durationMs: Long): String? {
    if (durationMs <= 0L) return null
    return if (durationMs < 1000L) {
        "${durationMs} ms"
    } else {
        String.format(Locale.US, "%.1f s", durationMs / 1000.0)
    }
}

private fun buildShareableReportText(
    report: FeedCheckReport?,
    history: List<FeedCheckHistoryEntry>,
    use24Hour: Boolean
): String {
    return buildString {
        if (report != null) {
            appendLine(report.toShareableText())
        }
        if (history.isNotEmpty()) {
            if (report != null) appendLine()
            appendLine("Recent checks (${history.size}/30):")
            history.forEach { item ->
                val dt = TimeFormatHelper.formatInstantDateTime(
                    epochMillis = item.checkedAtMillis,
                    includeYear = true,
                    use24Hour = use24Hour
                )
                val dur = formatHistoryDuration(item.durationMs)?.let { " ($it)" } ?: ""
                appendLine("- $dt · ${item.triggerLabel}$dur: ${item.outcomeSummary}")
            }
        }
    }.trimEnd()
}

@Composable
private fun ReportFeedRow(entry: FeedDiagnosticEntry) {
    val theme = LocalAppTheme.current
    val isFailure = entry.outcome.startsWith("Failed", ignoreCase = true) ||
        entry.outcome.contains("Offline", ignoreCase = true)
    val badgeBg = when {
        isFailure -> theme.examAccent.copy(alpha = if (theme.isDark) 0.2f else 0.12f)
        entry.outcome.startsWith("Updated", ignoreCase = true) ||
            entry.outcome.startsWith("Changes", ignoreCase = true) ->
            theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)
        else -> theme.surfaceBg
    }
    val badgeColor = when {
        isFailure -> theme.examAccent
        entry.outcome.startsWith("Updated", ignoreCase = true) ||
            entry.outcome.startsWith("Changes", ignoreCase = true) -> theme.practicalAccent
        else -> theme.textSecondary
    }

    val displayOutcome = if (isFailure) {
        FeedFailureReasonFormatter.toPlainReason(entry.outcome, entry.httpStatus)
    } else {
        entry.outcome
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(theme.surfaceVariantBg.copy(alpha = if (theme.isDark) 0.55f else 0.7f))
            .padding(12.dp)
            .testTag("report_entry_${entry.feedKind}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = entry.feedLabel,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(badgeBg)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = displayOutcome,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = badgeColor
                )
            }
        }

        val httpText = entry.httpStatus?.let { "HTTP $it" } ?: "Cached"
        val redirectText = if (entry.redirectCount > 0) " · ${entry.redirectCount} redirects" else ""
        val sizeText = FeedCheckReport.formatBytes(entry.bytesDownloaded)
        val versionText = if (entry.manifestVersion != null) {
            " · v${entry.installedVersion ?: 0} → v${entry.manifestVersion}"
        } else {
            ""
        }
        Text(
            text = "$httpText$redirectText · $sizeText$versionText",
            fontSize = 12.sp,
            color = theme.textSecondary
        )

        val rowsText = if (entry.rowsParsed > 0 || entry.ignoredRows.isNotEmpty()) {
            "${entry.rowsParsed} rows parsed · ${entry.ignoredRows.size} ignored"
        } else {
            "0 rows parsed"
        }
        val hostSuffix = entry.hostOnly.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
        Text(
            text = "$rowsText$hostSuffix",
            fontSize = 11.5.sp,
            color = theme.textSecondary
        )

        if (entry.ignoredRows.isNotEmpty()) {
            entry.ignoredRows.take(3).forEach { ignored ->
                val prefix = if (ignored.rowNumber > 0) "Row ${ignored.rowNumber}: " else ""
                Text(
                    text = "• $prefix${ignored.reason}",
                    fontSize = 11.sp,
                    color = theme.examAccent,
                    lineHeight = 15.sp
                )
            }
            if (entry.ignoredRows.size > 3) {
                Text(
                    text = "+${entry.ignoredRows.size - 3} more ignored rows",
                    fontSize = 11.sp,
                    color = theme.textSecondary
                )
            }
        }
    }
}

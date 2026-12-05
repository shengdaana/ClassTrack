package io.github.introbird.classtrack.ui.settings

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.feed.CsvDetectedType
import io.github.introbird.classtrack.domain.feed.FeedFormatTemplate
import io.github.introbird.classtrack.domain.feed.FeedLinkTestReport
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.feed.FeedSetupTemplates
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedSetupGuideSheet(
    initialUrl: String,
    isTesting: Boolean,
    testReport: FeedLinkTestReport?,
    onTestLink: (String) -> Unit,
    onUseManifestUrl: (String) -> Unit,
    onCopiedNotice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var urlDraft by remember(initialUrl) { mutableStateOf(initialUrl) }
    var expandedTemplateId by remember { mutableStateOf<String?>("manifest") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = theme.screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("sheet_feed_setup_guide")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Set up your class",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("btn_close_setup_guide")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close setup guide",
                        tint = theme.textSecondary
                    )
                }
            }

            // 1. Live Link Tester Card
            LinkTesterSection(
                urlDraft = urlDraft,
                onUrlChange = { urlDraft = it },
                isTesting = isTesting,
                testReport = testReport,
                onTestClick = { onTestLink(urlDraft) },
                onUseManifestUrl = onUseManifestUrl
            )

            // 2. Step-by-step hosting instructions
            GoogleSheetsGuideSection()

            // 3. Copyable CSV template formats
            Text(
                text = "CSV formats & examples",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )

            FeedSetupTemplates.allTemplates.forEach { template ->
                TemplateFormatCard(
                    template = template,
                    expanded = expandedTemplateId == template.id,
                    onToggleExpand = {
                        expandedTemplateId = if (expandedTemplateId == template.id) null else template.id
                    },
                    onCopyClick = {
                        clipboard.setText(AnnotatedString(template.csvSnippet))
                        onCopiedNotice("Copied ${template.title} template")
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LinkTesterSection(
    urlDraft: String,
    onUrlChange: (String) -> Unit,
    isTesting: Boolean,
    testReport: FeedLinkTestReport?,
    onTestClick: () -> Unit,
    onUseManifestUrl: (String) -> Unit
) {
    val theme = LocalAppTheme.current
    val showSheetsAutoConvertNote = FeedLinkTester.isGoogleSheetsHtmlViewUrl(urlDraft)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(theme.surfaceBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Link,
                contentDescription = null,
                tint = theme.lectureAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Live link & tab tester",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
        }

        Text(
            text = "Paste a manifest or individual CSV tab link to verify HTTPS access, format, and row count before sharing it with your class.",
            fontSize = 12.5.sp,
            color = theme.textSecondary,
            lineHeight = 17.sp
        )

        OutlinedTextField(
            value = urlDraft,
            onValueChange = onUrlChange,
            placeholder = { Text("https://docs.google.com/spreadsheets/d/.../export?format=csv") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = theme.surfaceVariantBg,
                unfocusedContainerColor = theme.surfaceVariantBg,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_test_feed_link")
        )

        if (showSheetsAutoConvertNote) {
            Text(
                text = "Google Sheets link detected — ClassTrack will test it using /export?format=csv.",
                fontSize = 11.5.sp,
                color = theme.practicalAccent
            )
        }

        Button(
            onClick = onTestClick,
            enabled = urlDraft.isNotBlank() && !isTesting,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = theme.primaryBtnBg,
                contentColor = theme.primaryBtnFg
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("btn_test_feed_link")
        ) {
            if (isTesting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = theme.primaryBtnFg
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Testing link...", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Test link", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        testReport?.let { report ->
            LinkTestReportCard(
                report = report,
                onUseManifestUrl = onUseManifestUrl
            )
        }
    }
}

@Composable
private fun LinkTestReportCard(
    report: FeedLinkTestReport,
    onUseManifestUrl: (String) -> Unit
) {
    val theme = LocalAppTheme.current
    val accent = if (report.isSuccess) theme.practicalAccent else theme.examAccent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = if (theme.isDark) 0.16f else 0.09f))
            .padding(12.dp)
            .testTag("card_link_test_report"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (report.isSuccess) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (report.isSuccess) {
                    "Valid ${report.detectedType.displayLabel} CSV"
                } else {
                    "Link check failed"
                },
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
        }

        val metaParts = buildList {
            if (report.hostOnly.isNotBlank()) add("Host: ${report.hostOnly}")
            report.httpStatus?.let { add("HTTP $it") }
            if (report.redirectCount > 0) add("${report.redirectCount} redirect(s)")
            if (report.bytesDownloaded > 0) add(formatByteSize(report.bytesDownloaded))
        }
        if (metaParts.isNotEmpty()) {
            Text(
                text = metaParts.joinToString(" · "),
                fontSize = 11.5.sp,
                color = theme.textSecondary
            )
        }

        if (report.summaryText.isNotBlank()) {
            Text(
                text = report.summaryText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary
            )
        }

        report.errorMessage?.let { err ->
            Text(
                text = err,
                fontSize = 12.sp,
                color = theme.examAccent,
                lineHeight = 16.sp
            )
        }

        if (report.warnings.isNotEmpty()) {
            report.warnings.forEach { warning ->
                Text(
                    text = "Warning: $warning",
                    fontSize = 11.5.sp,
                    color = theme.textSecondary
                )
            }
        }

        if (report.isSuccess && report.detectedType == CsvDetectedType.MANIFEST) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = { onUseManifestUrl(report.normalizedUrl) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_use_tested_manifest")
                ) {
                    Text(
                        text = "Use as manifest link",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.practicalAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun GoogleSheetsGuideSection() {
    val theme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(theme.surfaceBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "How to publish from Google Sheets",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = theme.textPrimary
        )
        GuideBullet("1", "Create a spreadsheet with one tab for the manifest and separate tabs for pattern, changes, holidays, or announcements.")
        GuideBullet("2", "Click Share -> General access -> Anyone with the link (Viewer).")
        GuideBullet("3", "Copy each tab URL with ?gid=TAB_ID, or let ClassTrack convert a sheet link to /export?format=csv.")
        GuideBullet("4", "Increase the version integer in the manifest whenever you edit a tab so students' apps download only changed tabs.")
    }
}

@Composable
private fun GuideBullet(number: String, text: String) {
    val theme = LocalAppTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = theme.lectureAccent
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 12.5.sp,
            color = theme.textSecondary,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TemplateFormatCard(
    template: FeedFormatTemplate,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(theme.surfaceBg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable { onToggleExpand() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = template.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary
                )
                Text(
                    text = template.summary,
                    fontSize = 12.sp,
                    color = theme.textSecondary,
                    lineHeight = 16.sp
                )
            }
            IconButton(
                onClick = onCopyClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("btn_copy_template_${template.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy ${template.title} template",
                    tint = theme.lectureAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = theme.textSecondary
            )
        }

        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.screenBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = template.csvSnippet,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = theme.textPrimary,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

private fun formatByteSize(bytes: Int): String = when {
    bytes >= 1024 * 1024 -> String.format("%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

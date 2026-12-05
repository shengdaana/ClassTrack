package io.github.introbird.classtrack.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedDownloader
import io.github.introbird.classtrack.domain.feed.FeedLinkTester
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.common.TimetableProgramSelector
import io.github.introbird.classtrack.ui.common.YearProgramStepContent
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun OnboardingScreen(
    selectedProgramId: String,
    program: TimetableProgram,
    selectedBatch: String,
    rollNumberInput: String,
    initialManifestUrl: String = "",
    isVerifyingManifest: Boolean = false,
    manifestVerifyError: String? = null,
    onVerifyManifestUrl: (
        rawUrl: String,
        onAdvanceToPrograms: () -> Unit,
        onAdvanceToBatch: () -> Unit
    ) -> Unit = { _, _, _ -> },
    onSelectProgram: (String) -> Unit,
    onRollNumberChange: (String) -> Unit,
    onSelectBatch: (String) -> Unit,
    onLoadTimetable: () -> Unit,
    onUseCustomCsv: () -> Unit,
    onOpenSetupGuide: () -> Unit = {},
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    availablePrograms: List<TimetableProgram> = emptyList(),
    allowBackDismiss: Boolean = false
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val backBg = theme.surfaceVariantBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary

    var step by remember { mutableIntStateOf(1) }
    var urlDraft by remember {
        mutableStateOf(if (FeedConfig.isManifestConfigured(initialManifestUrl)) initialManifestUrl else "")
    }
    LaunchedEffect(initialManifestUrl) {
        if (urlDraft.isBlank() && FeedConfig.isManifestConfigured(initialManifestUrl)) {
            urlDraft = initialManifestUrl
        }
    }

    val normalizedPreview = remember(urlDraft) {
        FeedLinkTester.normalizeSheetUrlIfPossible(urlDraft.trim())
    }
    val previewHost = remember(normalizedPreview) {
        FeedDownloader.extractHostOnly(normalizedPreview)
    }

    BackHandler(enabled = step > 1 || allowBackDismiss) {
        when (step) {
            3 -> step = if (availablePrograms.size > 1) 2 else 1
            2 -> step = 1
            else -> onSkip()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = theme.practicalAccent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = when (step) {
                    1 -> "Add your timetable"
                    2 -> "Choose your class"
                    else -> "Pick your batch"
                },
                fontSize = 28.sp,
                fontWeight = FontWeight.Medium,
                color = textPrimary,
                modifier = Modifier.testTag("onboarding_title")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when (step) {
                    1 -> "Connect a class manifest link for live schedule updates, or import CSV files stored on your device."
                    2 -> "Select your class from this manifest to continue."
                    else -> "Enter your roll number or choose your batch to filter labs, rotations, and assignments."
                },
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(22.dp))

            HyperSectionCard(contentPadding = PaddingValues(18.dp)) {
                when (step) {
                    1 -> {
                        OnboardingMethodStep(
                            urlDraft = urlDraft,
                            onUrlChange = { urlDraft = it },
                            previewHost = previewHost,
                            isGoogleSheetsView = FeedLinkTester.isGoogleSheetsHtmlViewUrl(urlDraft),
                            isVerifying = isVerifyingManifest,
                            verifyError = manifestVerifyError,
                            existingPrograms = availablePrograms,
                            onVerifyClick = {
                                onVerifyManifestUrl(
                                    urlDraft,
                                    { step = 2 },
                                    { step = 3 }
                                )
                            },
                            onContinueExistingCatalog = {
                                if (availablePrograms.size == 1) {
                                    val only = availablePrograms.first()
                                    onSelectProgram(only.id)
                                    if (only.hasBatches) step = 3 else onLoadTimetable()
                                } else {
                                    step = 2
                                }
                            },
                            onUseCustomCsv = onUseCustomCsv,
                            onOpenSetupGuide = onOpenSetupGuide
                        )
                    }

                    2 -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            StepHeaderRow(
                                title = "Classes in manifest",
                                backDescription = "Back to setup options",
                                backTestTag = "btn_onboarding_back_step1",
                                onBack = { step = 1 }
                            )
                            YearProgramStepContent(
                                selectedProgramId = selectedProgramId,
                                programs = availablePrograms,
                                onSelectProgram = { chosen ->
                                    onSelectProgram(chosen.id)
                                    if (chosen.hasBatches) {
                                        step = 3
                                    } else {
                                        onLoadTimetable()
                                    }
                                },
                                onUseOwnCsv = onUseCustomCsv
                            )
                        }
                    }

                    else -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            StepHeaderRow(
                                title = "Choose your batch",
                                backDescription = "Back",
                                backTestTag = "btn_onboarding_back_step2",
                                onBack = { step = if (availablePrograms.size > 1) 2 else 1 }
                            )
                            TimetableProgramSelector(
                                program = program,
                                selectedBatch = selectedBatch,
                                rollNumberInput = rollNumberInput,
                                onRollNumberChange = onRollNumberChange,
                                onSelectBatch = onSelectBatch,
                                onLoadClick = onLoadTimetable,
                                loadButtonLabel = "Load my timetable",
                                loadButtonTestTag = "btn_onboarding_load"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            TextButton(
                onClick = onSkip,
                colors = ButtonDefaults.textButtonColors(contentColor = textSecondary),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_onboarding_skip")
            ) {
                Text(
                    text = "Skip for now",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun OnboardingMethodStep(
    urlDraft: String,
    onUrlChange: (String) -> Unit,
    previewHost: String,
    isGoogleSheetsView: Boolean,
    isVerifying: Boolean,
    verifyError: String?,
    existingPrograms: List<TimetableProgram>,
    onVerifyClick: () -> Unit,
    onContinueExistingCatalog: () -> Unit,
    onUseCustomCsv: () -> Unit,
    onOpenSetupGuide: () -> Unit
) {
    val theme = LocalAppTheme.current
    val optionBg = if (theme.isDark) theme.surfaceVariantBg.copy(alpha = 0.65f) else theme.screenBg

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(theme.lectureAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null,
                    tint = theme.lectureAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Paste class link",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary
                )
                Text(
                    text = "HTTPS manifest CSV or Google Sheets link",
                    fontSize = 12.sp,
                    color = theme.textSecondary
                )
            }
        }

        OutlinedTextField(
            value = urlDraft,
            onValueChange = onUrlChange,
            placeholder = { Text("https://docs.google.com/spreadsheets/d/.../export?format=csv") },
            singleLine = true,
            enabled = !isVerifying,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = theme.surfaceVariantBg,
                unfocusedContainerColor = theme.surfaceVariantBg,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("input_onboarding_manifest_url")
        )

        if (previewHost.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.practicalAccent.copy(alpha = if (theme.isDark) 0.16f else 0.10f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("badge_onboarding_host_confirm"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = theme.practicalAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Connects over HTTPS to $previewHost",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.textPrimary
                    )
                    if (isGoogleSheetsView) {
                        Text(
                            text = "Sheet URL will be fetched automatically as CSV",
                            fontSize = 11.sp,
                            color = theme.textSecondary
                        )
                    }
                }
            }
        }

        if (!verifyError.isNullOrBlank()) {
            Text(
                text = verifyError,
                fontSize = 12.sp,
                color = theme.examAccent,
                lineHeight = 16.sp,
                modifier = Modifier.testTag("text_onboarding_manifest_error")
            )
        }

        Button(
            onClick = onVerifyClick,
            enabled = urlDraft.isNotBlank() && !isVerifying,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = theme.primaryBtnBg,
                contentColor = theme.primaryBtnFg
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("btn_verify_manifest_url")
        ) {
            if (isVerifying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = theme.primaryBtnFg
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Checking manifest...", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text("Verify & continue", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (existingPrograms.isNotEmpty() && !isVerifying) {
            TextButton(
                onClick = onContinueExistingCatalog,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("btn_continue_cached_programs")
            ) {
                Text(
                    text = "Use saved class list (${existingPrograms.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.practicalAccent
                )
            }
        }

        HorizontalDivider(color = theme.surfaceVariantBg)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(optionBg)
                .clickable(enabled = !isVerifying) { onUseCustomCsv() }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("card_use_own_csv"),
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
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = theme.practicalAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Load CSV files from device",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.textPrimary
                )
                Text(
                    text = "Pick one or multiple schedule, pattern, or holiday CSVs",
                    fontSize = 12.sp,
                    color = theme.textSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Load CSV files",
                tint = theme.textSecondary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !isVerifying) { onOpenSetupGuide() }
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("btn_onboarding_setup_guide"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.HelpOutline,
                contentDescription = null,
                tint = theme.lectureAccent,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Set up your class & test a link",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = theme.lectureAccent
            )
        }
    }
}

@Composable
private fun StepHeaderRow(
    title: String,
    backDescription: String,
    backTestTag: String,
    onBack: () -> Unit
) {
    val theme = LocalAppTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(theme.surfaceVariantBg)
                .clickable(onClick = onBack)
                .testTag(backTestTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = backDescription,
                tint = theme.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = theme.textPrimary
        )
    }
}

package io.github.introbird.classtrack.ui.onboarding

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.domain.feed.FirstSetupStep
import io.github.introbird.classtrack.domain.feed.FirstSetupUiState
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay

@Composable
fun FirstSetupProgressScreen(
    state: FirstSetupUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onReportCopied: () -> Unit,
    modifier: Modifier = Modifier,
    slowThresholdMillis: Long = 20_000L
) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val animationsEnabled = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }

    val isInProgress = state.currentStep != FirstSetupStep.DONE && state.currentStep != FirstSetupStep.FAILED
    var showSlowMessage by remember { mutableStateOf(false) }

    LaunchedEffect(state.isVisible, isInProgress) {
        showSlowMessage = false
        if (state.isVisible && isInProgress) {
            delay(slowThresholdMillis)
            showSlowMessage = true
        }
    }

    BackHandler(enabled = state.isVisible && state.currentStep != FirstSetupStep.DONE) {
        onCancel()
    }

    val stepOrder = when (state.currentStep) {
        FirstSetupStep.CHECKING_LINK -> 0
        FirstSetupStep.DOWNLOADING_FEEDS -> 1
        FirstSetupStep.BUILDING_SCHEDULE -> 2
        FirstSetupStep.DONE -> 4
        FirstSetupStep.FAILED -> -1
    }

    val step2Label = if (state.isOfflineImportMode) {
        if (state.totalFeedsCount > 0) {
            "Reading files (${state.downloadedCount} of ${state.totalFeedsCount})"
        } else {
            "Reading files"
        }
    } else {
        if (state.totalFeedsCount > 0) {
            "Downloading feeds (${state.downloadedCount} of ${state.totalFeedsCount})"
        } else {
            "Downloading feeds"
        }
    }

    val steps = listOf(
        Triple(0, if (state.isOfflineImportMode) "Checking files" else "Checking your link", FirstSetupStep.CHECKING_LINK),
        Triple(1, step2Label, FirstSetupStep.DOWNLOADING_FEEDS),
        Triple(2, "Building your schedule", FirstSetupStep.BUILDING_SCHEDULE),
        Triple(3, "Done", FirstSetupStep.DONE)
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("first_setup_progress_screen"),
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
                    .background(
                        if (state.currentStep == FirstSetupStep.FAILED) {
                            theme.errorContainerColor
                        } else {
                            theme.practicalAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (state.currentStep) {
                        FirstSetupStep.FAILED -> Icons.Default.ErrorOutline
                        FirstSetupStep.DONE -> Icons.Default.Check
                        else -> Icons.Default.CloudDownload
                    },
                    contentDescription = null,
                    tint = if (state.currentStep == FirstSetupStep.FAILED) theme.errorColor else theme.practicalAccent,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = when (state.currentStep) {
                    FirstSetupStep.FAILED -> "Couldn't finish setup"
                    FirstSetupStep.DONE -> "Your schedule is ready"
                    else -> if (state.isOfflineImportMode) "Importing your files" else "Setting up your schedule"
                },
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
                color = theme.textPrimary,
                modifier = Modifier.testTag("first_setup_title")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = when (state.currentStep) {
                    FirstSetupStep.FAILED -> "Something interrupted setup. Review the message below or copy the diagnostic report."
                    FirstSetupStep.DONE -> "Opening your schedule..."
                    else -> "Preparing classes, changes, assessments, and holidays."
                },
                fontSize = 14.sp,
                color = theme.textSecondary,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(22.dp))

            HyperSectionCard(contentPadding = PaddingValues(18.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    steps.forEach { (idx, label, stepEnum) ->
                        val isCompleted = state.currentStep == FirstSetupStep.DONE || (stepOrder > idx)
                        val isActive = isInProgress && stepOrder == idx
                        val isFailed = state.currentStep == FirstSetupStep.FAILED && idx == 0 && state.totalFeedsCount == 0 ||
                            (state.currentStep == FirstSetupStep.FAILED && idx == 1 && state.totalFeedsCount > 0)

                        val detailText = when {
                            isActive && stepEnum == FirstSetupStep.DOWNLOADING_FEEDS && state.currentFeedName.isNotBlank() ->
                                state.currentFeedName
                            else -> null
                        }

                        SetupStepRow(
                            stepNumber = idx + 1,
                            label = label,
                            detail = detailText,
                            isCompleted = isCompleted,
                            isActive = isActive,
                            isFailed = isFailed,
                            testTag = "first_setup_step_${stepEnum.name.lowercase()}"
                        )
                    }
                }
            }

            if (showSlowMessage && isInProgress) {
                Spacer(modifier = Modifier.height(14.dp))
                val slowCard: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(theme.surfaceVariantBg)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("first_setup_slow_notice"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassBottom,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Still working... Large timetables or slow networks can take a little longer.",
                            fontSize = 13.sp,
                            color = theme.textSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }
                if (animationsEnabled) {
                    AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                        slowCard()
                    }
                } else {
                    slowCard()
                }
            }

            if (state.currentStep == FirstSetupStep.FAILED) {
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(theme.errorContainerColor)
                        .padding(14.dp)
                        .testTag("first_setup_error_card"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = state.errorMessage ?: "Unable to complete setup.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.onErrorContainerColor,
                        lineHeight = 18.sp,
                        modifier = Modifier.testTag("first_setup_error_text")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    var reportCopied by remember { mutableStateOf(false) }
                    LaunchedEffect(reportCopied) {
                        if (reportCopied) {
                            delay(2_000L)
                            reportCopied = false
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val textToCopy = state.errorReport?.takeIf { it.isNotBlank() }
                                ?: state.errorMessage.orEmpty()
                            clipboard.setText(AnnotatedString(textToCopy))
                            reportCopied = true
                            onReportCopied()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_first_setup_copy_report")
                    ) {
                        Icon(
                            imageVector = if (reportCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy diagnostic report",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (reportCopied) "Copied" else "Copy report",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primaryBtnBg,
                            contentColor = theme.primaryBtnFg
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("btn_first_setup_retry")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry setup",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (state.currentStep != FirstSetupStep.DONE) {
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(
                    onClick = onCancel,
                    colors = ButtonDefaults.textButtonColors(contentColor = theme.textSecondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("btn_first_setup_cancel")
                ) {
                    Text(
                        text = if (state.currentStep == FirstSetupStep.FAILED) "Back to setup" else "Cancel",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(
    stepNumber: Int,
    label: String,
    detail: String?,
    isCompleted: Boolean,
    isActive: Boolean,
    isFailed: Boolean,
    testTag: String
) {
    val theme = LocalAppTheme.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isFailed -> theme.errorContainerColor
                        isCompleted -> theme.practicalAccent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)
                        isActive -> theme.lectureAccent.copy(alpha = if (theme.isDark) 0.24f else 0.14f)
                        else -> theme.surfaceVariantBg
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isFailed -> Icon(
                    imageVector = Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = theme.errorColor,
                    modifier = Modifier.size(16.dp)
                )
                isCompleted -> Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = theme.practicalAccent,
                    modifier = Modifier.size(16.dp)
                )
                isActive -> CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = theme.lectureAccent,
                    modifier = Modifier.size(15.dp)
                )
                else -> Text(
                    text = stepNumber.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.textSecondary
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = if (isActive || isCompleted) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    isFailed -> theme.errorColor
                    isActive || isCompleted -> theme.textPrimary
                    else -> theme.textSecondary
                }
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    fontSize = 12.sp,
                    color = theme.textSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

package io.github.introbird.classtrack.ui.assignments

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachment
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.assignments.AttachmentFileCategory
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadManager
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadState
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassification
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassifier
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.ui.common.AttachmentDownloadActionRow
import io.github.introbird.classtrack.ui.common.AttachmentDownloadedLabel
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.ExternalLinkOpener
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.schedule.components.HyperPickerField
import io.github.introbird.classtrack.ui.schedule.components.HyperTextField
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

private data class DueBadgeVisual(
    val text: String,
    val bgColor: Color,
    val fgColor: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssignmentCard(
    assignment: AssignmentItem,
    onDismiss: () -> Unit,
    onSave: (text: String, teacher: String?, deadline: String?, isDone: Boolean, attachments: String) -> Unit,
    onToggleDone: () -> Unit,
    onDelete: () -> Unit,
    onGoToClassDay: (dateIso: String) -> Unit,
    onShowNotice: (String) -> Unit,
    postedBy: String? = null
) {
    val context = LocalContext.current
    val theme = LocalAppTheme.current
    val subjectDotColor = remember(assignment.subject, theme) {
        EventColorHelper.getBaseColorForSubject(assignment.subject, theme)
    }
    val colorStyle = remember(assignment.subject, theme) {
        EventColorHelper.getColorStyleForSubject(assignment.subject, theme)
    }
    val isFeedAssignment = remember(assignment.id) {
        AssignmentFeedParser.isFeedAssignment(assignment)
    }
    val resolvedPostedBy = postedBy?.takeIf { it.isNotBlank() } ?: "Faculty"
    val today = remember { LocalDate.now() }
    val dialogSnackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val showDialogNotice: (String) -> Unit = { msg ->
        coroutineScope.launch {
            dialogSnackbarHostState.currentSnackbarData?.dismiss()
            dialogSnackbarHostState.showSnackbar(msg)
        }
    }

    var isEditMode by remember(assignment.id) { mutableStateOf(false) }
    var text by remember(assignment.id, assignment.text) { mutableStateOf(assignment.text) }
    var teacher by remember(assignment.id, assignment.teacher) { mutableStateOf(assignment.teacher ?: "") }
    var deadline by remember(assignment.id, assignment.deadline) { mutableStateOf(assignment.deadline ?: "") }
    var attachmentsRaw by remember(assignment.id, assignment.attachments) {
        mutableStateOf(assignment.attachments)
    }
    var removedUris by remember(assignment.id) { mutableStateOf<List<String>>(emptyList()) }
    var textError by remember(assignment.id) { mutableStateOf(false) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showDiscardConfirmation by remember { mutableStateOf(false) }

    val attachments = remember(attachmentsRaw) {
        AssignmentAttachmentHelper.decode(attachmentsRaw)
    }

    val hasUnsavedChanges = isEditMode && (
        text != assignment.text ||
            teacher != (assignment.teacher ?: "") ||
            deadline != (assignment.deadline ?: "") ||
            attachmentsRaw != assignment.attachments
        )

    fun handleDismissAttempt() {
        if (isEditMode && hasUnsavedChanges) {
            showDiscardConfirmation = true
        } else if (isEditMode) {
            isEditMode = false
        } else {
            onDismiss()
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            val displayName = resolveCardAttachmentDisplayName(context, uri)
            val next = AssignmentAttachmentHelper.add(
                attachmentsRaw,
                AssignmentAttachment(uri = uri.toString(), displayName = displayName)
            )
            attachmentsRaw = AssignmentAttachmentHelper.encode(next)
            removedUris = removedUris.filterNot { it == uri.toString() }
        }
    }

    Dialog(
        onDismissRequest = { handleDismissAttempt() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(enabled = isEditMode) {
            handleDismissAttempt()
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .widthIn(max = 460.dp)
                    .heightIn(max = 680.dp)
                    .testTag("assignment_floating_card"),
                shape = RoundedCornerShape(28.dp),
                color = theme.screenBg,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                // Header: subject color dot + name + top-right 36dp round pencil OR Save pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(subjectDotColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = assignment.subject,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    if (!isFeedAssignment) {
                        if (isEditMode) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(theme.primaryBtnBg)
                                    .clickable {
                                        val trimmed = text.trim()
                                        if (trimmed.isEmpty()) {
                                            textError = true
                                            return@clickable
                                        }
                                        releaseRemovedPermissions(context, removedUris)
                                        onSave(
                                            trimmed,
                                            teacher.trim().ifEmpty { null },
                                            deadline.trim().ifEmpty { null },
                                            assignment.isDone,
                                            attachmentsRaw
                                        )
                                        removedUris = emptyList()
                                        isEditMode = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("button_save_assignment"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Save",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.primaryBtnFg
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(theme.surfaceBg)
                                    .clickable { isEditMode = true }
                                    .testTag("button_edit_assignment"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit assignment",
                                    tint = theme.textPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Chips row: "From <posted by>" (feed) + "Assignment"
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isFeedAssignment) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(colorStyle.containerColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("assignment_detail_posted_by")
                        ) {
                            Text(
                                text = "From $resolvedPostedBy",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorStyle.titleColor
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(theme.surfaceVariantBg)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Assignment",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!isEditMode) {
                    // VIEW MODE
                    Text(
                        text = assignment.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (assignment.isDone) theme.textSecondary else theme.textPrimary,
                        textDecoration = if (assignment.isDone) TextDecoration.LineThrough else TextDecoration.None,
                        lineHeight = 24.sp,
                        modifier = Modifier.testTag("assignment_card_text")
                    )

                    if (!assignment.teacher.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = assignment.teacher,
                            fontSize = 13.sp,
                            color = theme.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Soft tinted Given / Due block
                    val dueBadge = remember(assignment.deadline, assignment.isDone, today, theme) {
                        resolveDueBadge(assignment.deadline, assignment.isDone, today, theme)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(theme.surfaceBg)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Given",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = theme.textSecondary
                            )
                            Text(
                                text = formatAssignmentDateHeader(assignment.date),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = theme.textPrimary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Due",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = theme.textSecondary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = assignment.deadline?.takeIf { it.isNotBlank() }
                                        ?.let { formatAssignmentDateHeader(it) }
                                        ?: "No deadline",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (assignment.deadline.isNullOrBlank()) theme.textSecondary else theme.textPrimary
                                )
                                if (dueBadge != null) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(dueBadge.bgColor)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                            .testTag("assignment_due_chip")
                                    ) {
                                        Text(
                                            text = dueBadge.text,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = dueBadge.fgColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (attachments.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Attachments (${attachments.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.textSecondary,
                            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                        )
                        attachments.forEachIndexed { idx, attachment ->
                            AttachmentCardRow(
                                attachment = attachment,
                                index = idx,
                                editable = false,
                                theme = theme,
                                accentColor = colorStyle.titleColor,
                                onOpen = {
                                    openCardAttachmentUri(
                                        context = context,
                                        rawUri = attachment.uri,
                                        onNotice = showDialogNotice
                                    )
                                },
                                onNotice = showDialogNotice,
                                onRemove = {}
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Full-width Mark as done / Done check pill
                    Button(
                        onClick = onToggleDone,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (assignment.isDone) theme.surfaceVariantBg else theme.primaryBtnBg,
                            contentColor = if (assignment.isDone) theme.textPrimary else theme.primaryBtnFg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("button_toggle_done_pill")
                    ) {
                        Icon(
                            imageVector = if (assignment.isDone) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (assignment.isDone) "Done" else "Mark as done",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Go to class day button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(theme.surfaceBg)
                            .clickable { onGoToClassDay(assignment.date) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("button_go_to_class_day"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = theme.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Go to class day",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.textPrimary
                        )
                    }

                    if (isFeedAssignment) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Posted by $resolvedPostedBy. You can tick it done.",
                            fontSize = 12.sp,
                            color = theme.textSecondary,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("feed_assignment_readonly_note")
                        )
                    }
                } else {
                    // EDIT MODE (student assignments only)
                    HyperTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            textError = it.isBlank()
                        },
                        label = "Assignment *",
                        placeholder = "What needs to be done?",
                        containerColor = theme.surfaceBg,
                        textColor = theme.textPrimary,
                        secondaryTextColor = theme.textSecondary,
                        singleLine = false,
                        isError = textError,
                        errorMessage = if (textError) "Assignment text is required" else null,
                        modifier = Modifier.testTag("input_assignment_text")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    HyperTextField(
                        value = teacher,
                        onValueChange = { teacher = it },
                        label = "Teacher (optional)",
                        placeholder = "e.g. Prof. R. Sengupta",
                        containerColor = theme.surfaceBg,
                        textColor = theme.textPrimary,
                        secondaryTextColor = theme.textSecondary,
                        modifier = Modifier.testTag("input_assignment_teacher")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HyperPickerField(
                            label = "Deadline (optional)",
                            value = if (deadline.isBlank()) "No deadline" else formatAssignmentDateHeader(deadline),
                            icon = Icons.Default.Event,
                            containerColor = theme.surfaceBg,
                            textColor = if (deadline.isBlank()) theme.textSecondary else theme.textPrimary,
                            secondaryTextColor = theme.textSecondary,
                            onClick = {
                                val initial = parseCardDateOrToday(deadline)
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        deadline = LocalDate.of(year, month + 1, dayOfMonth)
                                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                                    },
                                    initial.year,
                                    initial.monthValue - 1,
                                    initial.dayOfMonth
                                ).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_assignment_deadline")
                        )

                        if (deadline.isNotBlank()) {
                            TextButton(
                                onClick = { deadline = "" },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("button_clear_deadline")
                            ) {
                                Text(
                                    text = "Clear",
                                    fontSize = 13.sp,
                                    color = theme.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Attachments (${attachments.size}/${AssignmentAttachmentHelper.MAX_ATTACHMENTS})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.textSecondary,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                    )

                    attachments.forEachIndexed { idx, attachment ->
                        AttachmentCardRow(
                            attachment = attachment,
                            index = idx,
                            editable = true,
                            theme = theme,
                            accentColor = colorStyle.titleColor,
                            onOpen = {
                                openCardAttachmentUri(
                                    context = context,
                                    rawUri = attachment.uri,
                                    onNotice = showDialogNotice
                                )
                            },
                            onNotice = showDialogNotice,
                            onRemove = {
                                val remaining = AssignmentAttachmentHelper.remove(attachmentsRaw, attachment.uri)
                                attachmentsRaw = AssignmentAttachmentHelper.encode(remaining)
                                removedUris = removedUris + attachment.uri
                            }
                        )
                    }

                    val canAddMore = AssignmentAttachmentHelper.canAddMore(attachments)
                    val dashColor = theme.outlineColor
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .drawBehind {
                                drawRoundRect(
                                    color = dashColor,
                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                    style = Stroke(
                                        width = 1.2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                    )
                                )
                            }
                            .alpha(if (canAddMore) 1f else 0.5f)
                            .clickable(enabled = canAddMore) {
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("button_add_attachment"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = null,
                                tint = theme.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (canAddMore) "Add attachment" else "Maximum 5 attachments",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = theme.textPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    TextButton(
                        onClick = { showDeleteConfirmation = true },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("button_delete_assignment")
                    ) {
                        Text(
                            text = "Delete assignment",
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            }

            SnackbarHost(
                hostState = dialogSnackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .testTag("assignment_dialog_snackbar_host")
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(20.dp),
                    containerColor = theme.snackbarContainerColor,
                    contentColor = theme.snackbarContentColor,
                    actionColor = theme.snackbarActionColor
                )
            }
        }
    }

    if (showDeleteConfirmation) {
        HyperDialog(
            title = "Delete assignment?",
            onDismissRequest = { showDeleteConfirmation = false },
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirmation = false
                onDelete()
            },
            isDestructive = true,
            confirmTestTag = "dialog_confirm_delete_assignment"
        ) {
            Text(
                text = "Are you sure you want to delete this assignment? This cannot be undone.",
                fontSize = 14.sp,
                color = theme.textSecondary,
                lineHeight = 20.sp
            )
        }
    }

    if (showDiscardConfirmation) {
        HyperDialog(
            title = "Discard changes?",
            onDismissRequest = { showDiscardConfirmation = false },
            confirmLabel = "Discard",
            onConfirm = {
                showDiscardConfirmation = false
                isEditMode = false
                onDismiss()
            },
            isDestructive = true,
            confirmTestTag = "dialog_confirm_discard_assignment"
        ) {
            Text(
                text = "You have unsaved edits to this assignment.",
                fontSize = 14.sp,
                color = theme.textSecondary,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
private fun AttachmentCardRow(
    attachment: AssignmentAttachment,
    index: Int,
    editable: Boolean,
    theme: AppThemeSpec,
    accentColor: Color,
    onOpen: () -> Unit,
    onNotice: (String) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val isWebLink = attachment.uri.startsWith("https://", ignoreCase = true) ||
        attachment.uri.startsWith("http://", ignoreCase = true)
    val linkHost = remember(attachment.uri, isWebLink) {
        if (isWebLink) AnnouncementFeedParser.extractUrlHost(attachment.uri) else null
    }
    val classification = remember(attachment.uri, isWebLink) {
        if (isWebLink) AttachmentLinkClassifier.classify(attachment.uri) else null
    }
    val downloadable = classification as? AttachmentLinkClassification.Downloadable
    val downloadStates by AttachmentDownloadManager.states.collectAsStateWithLifecycle()
    val downloadState = remember(downloadable, downloadStates) {
        downloadable?.let {
            AttachmentDownloadManager.stateFor(context, it, downloadStates)
        }
    }
    val category = remember(attachment.displayName) {
        AssignmentAttachmentHelper.categorizeFile(attachment.displayName)
    }
    val fileIcon = if (isWebLink) {
        Icons.Default.Link
    } else {
        when (category) {
            AttachmentFileCategory.PDF -> Icons.Default.PictureAsPdf
            AttachmentFileCategory.IMAGE -> Icons.Default.Image
            AttachmentFileCategory.SPREADSHEET -> Icons.Default.TableChart
            AttachmentFileCategory.PRESENTATION -> Icons.Default.Slideshow
            AttachmentFileCategory.DOCUMENT -> Icons.Default.Description
            AttachmentFileCategory.OTHER -> Icons.Default.InsertDriveFile
        }
    }
    val tagSuffix = "assignment_$index"
    val openSavedOrLink: () -> Unit = {
        val saved = downloadState as? AttachmentDownloadState.Downloaded
        if (saved != null) {
            ExternalLinkOpener.openLocalFile(context, saved.file, onNotice)
        } else {
            onOpen()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(theme.surfaceBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable { openSavedOrLink() }
                .padding(start = 12.dp, end = if (editable) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp)
                .testTag("attachment_row_$index"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = fileIcon,
                contentDescription = null,
                tint = if (isWebLink) theme.linkAccentColor else accentColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.displayName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isWebLink) theme.linkAccentColor else theme.textPrimary,
                    textDecoration = if (isWebLink) TextDecoration.Underline else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isWebLink && !linkHost.isNullOrBlank()) {
                    Text(
                        text = linkHost,
                        fontSize = 11.5.sp,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (downloadState is AttachmentDownloadState.Downloaded) {
                    AttachmentDownloadedLabel(
                        sizeBytes = downloadState.sizeBytes,
                        theme = theme,
                        tagSuffix = tagSuffix
                    )
                }
            }
            if (isWebLink) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = theme.linkAccentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            if (editable) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("button_remove_attachment_$index")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove ${attachment.displayName}",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!editable && downloadable != null && downloadState != null) {
            AttachmentDownloadActionRow(
                state = downloadState,
                theme = theme,
                tagSuffix = tagSuffix,
                onDownload = {
                    AttachmentDownloadManager.startDownload(
                        context = context,
                        classification = downloadable,
                        linkText = attachment.displayName,
                        onError = onNotice
                    )
                },
                onCancel = {
                    AttachmentDownloadManager.cancelDownload(context, downloadable.downloadUrl)
                },
                onOpenFile = {
                    val saved = downloadState as? AttachmentDownloadState.Downloaded
                    if (saved != null) {
                        ExternalLinkOpener.openLocalFile(context, saved.file, onNotice)
                    }
                },
                onOpenLink = onOpen,
                onRemoveDownload = {
                    AttachmentDownloadManager.removeDownload(context, downloadable.downloadUrl)
                    onNotice("Download removed.")
                },
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, bottom = 6.dp)
            )
        }
    }
}

private fun resolveDueBadge(
    deadlineIso: String?,
    isDone: Boolean,
    today: LocalDate,
    theme: AppThemeSpec
): DueBadgeVisual? {
    val clean = deadlineIso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val dueDate = runCatching { LocalDate.parse(clean) }.getOrNull() ?: return null
    if (isDone) return null
    val days = ChronoUnit.DAYS.between(today, dueDate)
    return when {
        days < 0L -> DueBadgeVisual(
            text = if (days == -1L) "1d overdue" else "${-days}d overdue",
            bgColor = theme.overdueBg,
            fgColor = theme.overdueFg
        )
        days == 0L -> DueBadgeVisual(
            text = "Today",
            bgColor = theme.overdueBg,
            fgColor = theme.overdueFg
        )
        days <= 2L -> DueBadgeVisual(
            text = if (days == 1L) "Tomorrow · 1d" else "In ${days}d",
            bgColor = theme.dueSoonBg,
            fgColor = theme.dueSoonFg
        )
        else -> DueBadgeVisual(
            text = "In ${days}d",
            bgColor = theme.surfaceVariantBg,
            fgColor = theme.textSecondary
        )
    }
}

private fun releaseRemovedPermissions(context: Context, uris: List<String>) {
    uris.forEach { raw ->
        if (!raw.startsWith("http", ignoreCase = true)) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(raw),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }
}

private fun parseCardDateOrToday(isoDate: String): LocalDate {
    return try {
        if (isoDate.isBlank()) LocalDate.now() else LocalDate.parse(isoDate.trim())
    } catch (_: Exception) {
        LocalDate.now()
    }
}

private fun resolveCardAttachmentDisplayName(context: Context, uri: Uri): String {
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (colIndex >= 0) {
                        val value = cursor.getString(colIndex)?.trim()
                        if (!value.isNullOrEmpty()) return value
                    }
                }
            }
    } catch (_: Exception) {
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Attachment"
}

private fun openCardAttachmentUri(
    context: Context,
    rawUri: String,
    onNotice: (String) -> Unit
) {
    val clean = rawUri.trim()
    if (clean.startsWith("https://", ignoreCase = true) ||
        clean.startsWith("http://", ignoreCase = true)
    ) {
        ExternalLinkOpener.openWebLink(
            context = context,
            rawUrl = clean,
            onNotice = onNotice
        )
        return
    }
    try {
        val uri = Uri.parse(clean)
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(viewIntent)
    } catch (_: ActivityNotFoundException) {
        onNotice("File unavailable")
    } catch (_: SecurityException) {
        onNotice("File unavailable")
    } catch (_: Exception) {
        onNotice("File unavailable")
    }
}

package io.github.introbird.classtrack.ui.assignments

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.domain.assignments.AssignmentAttachmentHelper
import io.github.introbird.classtrack.domain.common.ShowPreviousHelper
import io.github.introbird.classtrack.domain.feed.AssignmentFeedParser
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.HyperDialog
import io.github.introbird.classtrack.ui.common.HyperPillChip
import io.github.introbird.classtrack.ui.common.HyperPullToRefreshBox
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.common.HyperThemeDefaults
import io.github.introbird.classtrack.ui.common.ShowPreviousToggleRow
import io.github.introbird.classtrack.ui.schedule.AssignmentDateGroup
import io.github.introbird.classtrack.ui.schedule.AssignmentFilter
import io.github.introbird.classtrack.ui.schedule.components.SettingsHeaderButton
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun SubjectAssignmentsView(
    subjectName: String,
    selectedFilter: AssignmentFilter,
    dateGroups: List<AssignmentDateGroup>,
    onBack: () -> Unit,
    onSelectFilter: (AssignmentFilter) -> Unit,
    onToggleDone: (AssignmentItem) -> Unit,
    onAssignmentClick: (AssignmentItem) -> Unit,
    modifier: Modifier = Modifier,
    doneCount: Int = 0,
    onClearDone: () -> Unit = {},
    assignmentPostedByMap: Map<String, String> = emptyMap(),
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    isCurrentTab: Boolean = true
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val controlBg = theme.surfaceBg
    val surfaceVariant = theme.surfaceVariantBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val subjectDotColor = remember(subjectName, theme) { EventColorHelper.getBaseColorForSubject(subjectName, theme) }
    val today = remember { LocalDate.now() }
    var showClearDoneDialog by remember { mutableStateOf(false) }
    var showPreviousAssignments by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // Header: Back arrow + subject dot + subject name
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("assignments_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to subjects",
                    tint = textPrimary
                )
            }

            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(subjectDotColor)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Text(
                text = subjectName,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                color = textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("subject_screen_title")
            )

            Spacer(modifier = Modifier.width(8.dp))

            SettingsHeaderButton(onClick = onOpenSettings, isCurrentTab = isCurrentTab)
        }

        // Filter Chips matching Planner's HyperPillChip geometry + quiet Clear done action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HyperPillChip(
                    label = "Pending",
                    selected = selectedFilter == AssignmentFilter.PENDING,
                    unselectedContainerColor = controlBg,
                    onClick = { onSelectFilter(AssignmentFilter.PENDING) },
                    testTag = "filter_chip_pending"
                )
                HyperPillChip(
                    label = "Done",
                    selected = selectedFilter == AssignmentFilter.DONE,
                    unselectedContainerColor = controlBg,
                    onClick = { onSelectFilter(AssignmentFilter.DONE) },
                    testTag = "filter_chip_done"
                )
                HyperPillChip(
                    label = "All",
                    selected = selectedFilter == AssignmentFilter.ALL,
                    unselectedContainerColor = controlBg,
                    onClick = { onSelectFilter(AssignmentFilter.ALL) },
                    testTag = "filter_chip_all"
                )
            }

            if (doneCount > 0) {
                TextButton(
                    onClick = { showClearDoneDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("btn_clear_done_assignments")
                ) {
                    Text(
                        text = "Clear done",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = textSecondary
                    )
                }
            }
        }

        HyperPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("subject_assignments_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (dateGroups.isEmpty()) {
                    item(key = "filtered_empty") {
                        val emptyTitle = when (selectedFilter) {
                            AssignmentFilter.PENDING -> "No pending assignments."
                            AssignmentFilter.DONE -> "No completed assignments yet."
                            AssignmentFilter.ALL -> "No assignments for $subjectName."
                        }
                        val emptySubtitle = when (selectedFilter) {
                            AssignmentFilter.PENDING -> "Completed items live under Done or All."
                            AssignmentFilter.DONE -> "Tick an assignment done to see it here."
                            AssignmentFilter.ALL -> "Pull down to check for class updates."
                        }
                        HyperSectionCard(
                            modifier = Modifier.testTag("subject_assignments_empty"),
                            contentPadding = PaddingValues(vertical = 36.dp, horizontal = 24.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(screenBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Assignment,
                                        contentDescription = null,
                                        tint = textSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = emptyTitle,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = emptySubtitle,
                                    fontSize = 13.sp,
                                    color = textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val flatItems = dateGroups.flatMap { it.items }
                    val partitioned = ShowPreviousHelper.partitionAssignments(flatItems, today)
                    val currentIds = partitioned.current.mapTo(HashSet()) { it.id }
                    val currentGroups = dateGroups.mapNotNull { g ->
                        val keep = g.items.filter { it.id in currentIds }
                        if (keep.isEmpty()) null else g.copy(items = keep)
                    }
                    val previousGroups = dateGroups.mapNotNull { g ->
                        val keep = g.items.filter { it.id !in currentIds }
                        if (keep.isEmpty()) null else g.copy(items = keep)
                    }

                    currentGroups.forEach { group ->
                        item(key = "header_${group.date}") {
                            Text(
                                text = formatAssignmentDateHeader(group.date),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textSecondary,
                                modifier = Modifier
                                    .padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
                                    .testTag("date_header_${group.date}")
                            )
                        }
                        items(group.items, key = { it.id }) { item ->
                            val postedBy = if (AssignmentFeedParser.isFeedAssignment(item)) {
                                assignmentPostedByMap[item.id] ?: "Faculty"
                            } else {
                                null
                            }
                            SubjectAssignmentCard(
                                item = item,
                                postedBy = postedBy,
                                today = today,
                                theme = theme,
                                controlBg = controlBg,
                                surfaceVariant = surfaceVariant,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                onToggleDone = { onToggleDone(item) },
                                onClick = { onAssignmentClick(item) }
                            )
                        }
                    }

                    if (partitioned.previous.isNotEmpty()) {
                        item(key = "assignments_show_previous_toggle") {
                            ShowPreviousToggleRow(
                                count = partitioned.previous.size,
                                expanded = showPreviousAssignments,
                                onToggle = { showPreviousAssignments = !showPreviousAssignments },
                                testTag = "toggle_previous_assignments"
                            )
                        }
                        if (showPreviousAssignments) {
                            previousGroups.forEach { group ->
                                item(key = "prev_header_${group.date}") {
                                    Text(
                                        text = formatAssignmentDateHeader(group.date),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = textSecondary,
                                        modifier = Modifier
                                            .padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
                                            .testTag("prev_date_header_${group.date}")
                                    )
                                }
                                items(group.items, key = { "prev_${it.id}" }) { item ->
                                    val postedBy = if (AssignmentFeedParser.isFeedAssignment(item)) {
                                        assignmentPostedByMap[item.id] ?: "Faculty"
                                    } else {
                                        null
                                    }
                                    SubjectAssignmentCard(
                                        item = item,
                                        postedBy = postedBy,
                                        today = today,
                                        theme = theme,
                                        controlBg = controlBg,
                                        surfaceVariant = surfaceVariant,
                                        textPrimary = textPrimary,
                                        textSecondary = textSecondary,
                                        onToggleDone = { onToggleDone(item) },
                                        onClick = { onAssignmentClick(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDoneDialog) {
        val unit = if (doneCount == 1) "assignment" else "assignments"
        HyperDialog(
            title = "Clear $doneCount completed $unit?",
            onDismissRequest = { showClearDoneDialog = false },
            confirmLabel = "Clear",
            onConfirm = {
                showClearDoneDialog = false
                onClearDone()
            },
            isDestructive = true,
            confirmTestTag = "confirm_clear_done_btn"
        ) {
            Text(
                text = "This removes all $doneCount completed $unit for $subjectName and releases their saved attachments.",
                fontSize = 14.sp,
                color = textSecondary,
                lineHeight = 20.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectAssignmentCard(
    item: AssignmentItem,
    postedBy: String?,
    today: LocalDate,
    theme: AppThemeSpec,
    controlBg: Color,
    surfaceVariant: Color,
    textPrimary: Color,
    textSecondary: Color,
    onToggleDone: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(controlBg)
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .testTag("subject_assignment_card_${item.id}"),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = item.isDone,
            onCheckedChange = { onToggleDone() },
            colors = HyperThemeDefaults.checkboxColors(),
            modifier = Modifier.testTag("subject_assignment_checkbox_${item.id}")
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 10.dp, start = 2.dp)
        ) {
            Text(
                text = item.text,
                fontSize = 15.5.sp,
                fontWeight = if (item.isDone) FontWeight.Normal else FontWeight.Medium,
                lineHeight = 21.sp,
                color = if (item.isDone) textSecondary else textPrimary,
                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
            )

            val hasPostedBy = !postedBy.isNullOrBlank()
            val hasTeacher = !item.teacher.isNullOrBlank()
            val hasDeadline = !item.deadline.isNullOrBlank()
            val attachmentCount = remember(item.attachments) {
                AssignmentAttachmentHelper.decode(item.attachments).size
            }
            if (hasPostedBy || hasTeacher || hasDeadline || attachmentCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasPostedBy) {
                        val subjectStyle = remember(item.subject, theme) {
                            EventColorHelper.getColorStyleForSubject(item.subject, theme)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(subjectStyle.containerColor)
                                .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                .testTag("chip_posted_by_${item.id}")
                        ) {
                            Text(
                                text = "From $postedBy",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = subjectStyle.titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (hasTeacher) {
                        MetadataChip(
                            icon = Icons.Default.Person,
                            text = item.teacher!!,
                            containerColor = surfaceVariant,
                            contentColor = textSecondary,
                            fontWeight = FontWeight.Medium,
                            testTag = "chip_teacher_${item.id}"
                        )
                    }
                    if (hasDeadline) {
                        val urgency = resolveDeadlineUrgency(item.deadline!!, item.isDone, today)
                        val (chipBg, chipFg) = when (urgency) {
                            DeadlineUrgency.OVERDUE -> theme.overdueBg to theme.overdueFg
                            DeadlineUrgency.DUE_SOON -> theme.dueSoonBg to theme.dueSoonFg
                            DeadlineUrgency.NORMAL -> surfaceVariant to textSecondary
                        }
                        MetadataChip(
                            icon = Icons.Default.Event,
                            text = "Due ${formatShortDeadline(item.deadline)}",
                            containerColor = chipBg,
                            contentColor = chipFg,
                            fontWeight = if (urgency == DeadlineUrgency.NORMAL) FontWeight.Medium else FontWeight.SemiBold,
                            testTag = "chip_deadline_${item.id}"
                        )
                    }
                    if (attachmentCount > 0) {
                        MetadataChip(
                            icon = Icons.Default.AttachFile,
                            text = attachmentCount.toString(),
                            containerColor = surfaceVariant,
                            contentColor = theme.linkAccentColor,
                            fontWeight = FontWeight.Medium,
                            testTag = "chip_attachments_${item.id}",
                            onClick = onClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataChip(
    icon: ImageVector,
    text: String,
    containerColor: Color,
    contentColor: Color,
    fontWeight: FontWeight,
    testTag: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 3.5.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = fontWeight,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

enum class DeadlineUrgency {
    OVERDUE,
    DUE_SOON,
    NORMAL
}

fun resolveDeadlineUrgency(
    deadlineIso: String,
    isDone: Boolean,
    today: LocalDate = LocalDate.now()
): DeadlineUrgency {
    if (isDone) return DeadlineUrgency.NORMAL
    val parsed = try {
        LocalDate.parse(deadlineIso.trim())
    } catch (_: Exception) {
        return DeadlineUrgency.NORMAL
    }
    return when {
        parsed.isBefore(today) -> DeadlineUrgency.OVERDUE
        !parsed.isAfter(today.plusDays(2)) -> DeadlineUrgency.DUE_SOON
        else -> DeadlineUrgency.NORMAL
    }
}

fun formatAssignmentDateHeader(isoDate: String): String {
    return try {
        LocalDate.parse(isoDate.trim())
            .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
    } catch (_: Exception) {
        isoDate
    }
}

private fun formatShortDeadline(isoDate: String): String {
    return try {
        LocalDate.parse(isoDate.trim())
            .format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    } catch (_: Exception) {
        isoDate
    }
}

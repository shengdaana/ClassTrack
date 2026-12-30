package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.introbird.classtrack.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadManager
import io.github.introbird.classtrack.domain.attachments.AttachmentDownloadState
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassification
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassifier
import io.github.introbird.classtrack.domain.feed.AnnouncementFeedParser
import io.github.introbird.classtrack.domain.feed.AnnouncementLink
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.ui.common.AttachmentDownloadActionRow
import io.github.introbird.classtrack.ui.common.AttachmentDownloadedLabel
import io.github.introbird.classtrack.ui.common.ExternalLinkOpener
import io.github.introbird.classtrack.ui.common.HyperSectionCard
import io.github.introbird.classtrack.ui.common.ShowPreviousToggleRow
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun LazyListScope.announcementsListItems(
    announcements: List<FeedAnnouncement>,
    readIds: Set<String>,
    today: LocalDate,
    theme: AppThemeSpec,
    onMarkRead: (String) -> Unit,
    onShowNotice: (String) -> Unit,
    initialExpandedAnnouncementId: String? = null,
    previousAnnouncements: List<FeedAnnouncement> = emptyList(),
    showPrevious: Boolean = false,
    onToggleShowPrevious: (() -> Unit)? = null
) {
    if (announcements.isEmpty() && previousAnnouncements.isEmpty()) {
        item(key = "empty_announcements_state") {
            HyperSectionCard(
                modifier = Modifier.testTag("empty_announcements_card"),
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
                            .background(theme.screenBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No announcements right now",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = theme.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Notices and circulars from your class feed will appear here.",
                        fontSize = 13.sp,
                        color = theme.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        items(announcements, key = { "announcement_${it.id}" }) { item ->
            AnnouncementCard(
                announcement = item,
                isRead = item.id in readIds,
                today = today,
                onMarkRead = { onMarkRead(item.id) },
                onShowNotice = onShowNotice,
                initiallyExpanded = item.id == initialExpandedAnnouncementId
            )
        }
        if (previousAnnouncements.isNotEmpty() && onToggleShowPrevious != null) {
            item(key = "announcements_show_previous_toggle") {
                ShowPreviousToggleRow(
                    count = previousAnnouncements.size,
                    expanded = showPrevious,
                    onToggle = onToggleShowPrevious,
                    testTag = "toggle_previous_announcements"
                )
            }
            if (showPrevious) {
                items(previousAnnouncements, key = { "prev_announcement_${it.id}" }) { item ->
                    AnnouncementCard(
                        announcement = item,
                        isRead = item.id in readIds,
                        today = today,
                        onMarkRead = { onMarkRead(item.id) },
                        onShowNotice = onShowNotice,
                        initiallyExpanded = item.id == initialExpandedAnnouncementId
                    )
                }
            }
        }
    }
}

@Composable
fun AnnouncementCard(
    announcement: FeedAnnouncement,
    isRead: Boolean,
    today: LocalDate,
    onMarkRead: () -> Unit,
    onShowNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false
) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    var isExpanded by remember(announcement.id) { mutableStateOf(initiallyExpanded) }
    LaunchedEffect(initiallyExpanded) {
        if (initiallyExpanded) {
            isExpanded = true
        }
    }

    val formattedDate = remember(announcement.date, today) {
        formatAnnouncementDate(announcement.date, today)
    }

    HyperSectionCard(
        modifier = modifier
            .animateContentSize()
            .testTag("announcement_card_${announcement.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    isExpanded = !isExpanded
                    if (!isRead) {
                        onMarkRead()
                    }
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isRead) {
                        val unreadDesc = stringResource(R.string.announcements_unread_dot_desc)
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(theme.examAccent)
                                .semantics { contentDescription = unreadDesc }
                                .testTag("announcement_unread_dot_${announcement.id}")
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(theme.examAccent.copy(alpha = if (theme.isDark) 0.22f else 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("announcement_new_badge_${announcement.id}")
                        ) {
                            Text(
                                text = stringResource(R.string.announcements_new_badge),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = theme.examAccent,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = announcement.title,
                        fontSize = 15.5.sp,
                        fontWeight = if (isRead) FontWeight.Medium else FontWeight.SemiBold,
                        color = theme.textPrimary,
                        maxLines = if (isExpanded) 3 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (announcement.isPinned) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(theme.seminarAccent.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                .testTag("announcement_pinned_badge_${announcement.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = "Pinned",
                                    tint = theme.seminarAccent,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Pinned",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme.seminarAccent
                                )
                            }
                        }
                    }

                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse announcement" else "Expand announcement",
                        tint = theme.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                text = "$formattedDate · Posted by ${announcement.postedBy}",
                fontSize = 12.sp,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = announcement.body,
                fontSize = 13.5.sp,
                color = theme.textPrimary.copy(alpha = if (isRead) 0.85f else 0.96f),
                lineHeight = 19.sp,
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )

            if (announcement.attachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    announcement.attachments.forEachIndexed { index, link ->
                        AnnouncementAttachmentRow(
                            link = link,
                            theme = theme,
                            onClick = {
                                ExternalLinkOpener.openWebLink(
                                    context = context,
                                    rawUrl = link.url,
                                    onNotice = onShowNotice
                                )
                            },
                            onShowNotice = onShowNotice,
                            testTag = "announcement_link_${announcement.id}_$index",
                            tagSuffix = "announcement_${announcement.id}_$index"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementAttachmentRow(
    link: AnnouncementLink,
    theme: AppThemeSpec,
    onClick: () -> Unit,
    onShowNotice: (String) -> Unit,
    testTag: String,
    tagSuffix: String
) {
    val context = LocalContext.current
    val host = remember(link.url) {
        AnnouncementFeedParser.extractUrlHost(link.url)
    }
    val classification = remember(link.url) {
        AttachmentLinkClassifier.classify(link.url)
    }
    val downloadable = classification as? AttachmentLinkClassification.Downloadable
    val downloadStates by AttachmentDownloadManager.states.collectAsStateWithLifecycle()
    val downloadState = remember(downloadable, downloadStates) {
        downloadable?.let {
            AttachmentDownloadManager.stateFor(context, it, downloadStates)
        }
    }
    val openSavedOrLink: () -> Unit = {
        val saved = downloadState as? AttachmentDownloadState.Downloaded
        if (saved != null) {
            ExternalLinkOpener.openLocalFile(context, saved.file, onShowNotice)
        } else {
            onClick()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(theme.surfaceVariantBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable { openSavedOrLink() }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Link,
                contentDescription = null,
                tint = theme.linkAccentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = link.displayName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.linkAccentColor,
                    textDecoration = TextDecoration.Underline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!host.isNullOrBlank()) {
                    Text(
                        text = host,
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
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = theme.linkAccentColor,
                modifier = Modifier.size(16.dp)
            )
        }

        if (downloadable != null && downloadState != null) {
            AttachmentDownloadActionRow(
                state = downloadState,
                theme = theme,
                tagSuffix = tagSuffix,
                onDownload = {
                    AttachmentDownloadManager.startDownload(
                        context = context,
                        classification = downloadable,
                        linkText = link.displayName,
                        onError = onShowNotice
                    )
                },
                onCancel = {
                    AttachmentDownloadManager.cancelDownload(context, downloadable.downloadUrl)
                },
                onOpenFile = {
                    val saved = downloadState as? AttachmentDownloadState.Downloaded
                    if (saved != null) {
                        ExternalLinkOpener.openLocalFile(context, saved.file, onShowNotice)
                    }
                },
                onOpenLink = onClick,
                onRemoveDownload = {
                    AttachmentDownloadManager.removeDownload(context, downloadable.downloadUrl)
                    onShowNotice("Download removed.")
                },
                modifier = Modifier.padding(start = 10.dp, end = 6.dp, bottom = 6.dp)
            )
        }
    }
}

private fun formatAnnouncementDate(dateStr: String, today: LocalDate): String {
    return try {
        val parsed = LocalDate.parse(dateStr.trim())
        when (parsed) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> parsed.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
        }
    } catch (_: Exception) {
        dateStr
    }
}

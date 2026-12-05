package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.TimeSlotRow
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.common.displaySubject
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlotOverflowSheet(
    date: LocalDate,
    slot: TimeSlotRow,
    events: List<TimetableEvent>,
    onSelectEvent: (TimetableEvent) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalAppTheme.current
    val screenBg = theme.screenBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dayLabel = date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = screenBg,
        dragHandle = null,
        modifier = Modifier.testTag("slot_overflow_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$dayLabel · ${slot.startTime} - ${slot.endTime}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimary
                    )
                    Text(
                        text = "${events.size} classes in this slot",
                        fontSize = 13.sp,
                        color = textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("slot_overflow_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = textSecondary)
                }
            }

            events.forEach { event ->
                val style = EventColorHelper.getColorStyle(event, theme)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .then(if (event.isCancelled) Modifier.alpha(0.5f) else Modifier)
                        .clip(RoundedCornerShape(18.dp))
                        .background(style.containerColor)
                        .clickable { onSelectEvent(event) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("slot_overflow_item_${event.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = event.displaySubject(style.isPosting),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = style.titleColor,
                                textDecoration = if (event.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (style.isPosting) {
                                PostingBadgePill(
                                    textColor = style.titleColor,
                                    modifier = Modifier.testTag("slot_overflow_posting_badge_${event.id}")
                                )
                            }
                        }
                        val venueSuffix = if (!event.venue.isNullOrBlank()) " · ${event.venue}" else ""
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${event.startTime} - ${event.endTime}$venueSuffix",
                            fontSize = 12.sp,
                            color = style.secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

package io.github.introbird.classtrack.ui.schedule.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val STRIP_RADIUS_DAYS = 1825 // ±5 years around today
private const val STRIP_TOTAL_DAYS = STRIP_RADIUS_DAYS * 2 + 1

@Composable
fun WeekStrip(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onSwipeWeek: (Int) -> Unit,
    daysWithEvents: Set<LocalDate>,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = true
) {
    val theme = LocalAppTheme.current
    val today = remember { LocalDate.now() }
    val baseMonday = remember(today) { today.with(DayOfWeek.MONDAY) }

    val selectedIndex = remember(selectedDate, baseMonday) {
        val diff = ChronoUnit.DAYS.between(baseMonday, selectedDate).toInt()
        (STRIP_RADIUS_DAYS + diff).coerceIn(0, STRIP_TOTAL_DAYS - 1)
    }
    val initialWeekStartIndex = remember(selectedIndex) {
        // Align initially to Monday of the selected week (matching Monday-Sunday 7-day grid)
        val dayOffsetInWeek = selectedDate.dayOfWeek.value - 1
        (selectedIndex - dayOffsetInWeek).coerceIn(0, STRIP_TOTAL_DAYS - 7)
    }

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialWeekStartIndex)
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Keep selected date smoothly visible/snapped when selectedDate changes (e.g., Today chip, date picker)
    LaunchedEffect(selectedIndex, animationsEnabled) {
        val targetStart = (selectedIndex - 3).coerceIn(0, STRIP_TOTAL_DAYS - 7)
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val isSelectedFullyVisible = visibleItems.any { item ->
            item.index == selectedIndex &&
                item.offset >= 0 &&
                (item.offset + item.size) <= listState.layoutInfo.viewportEndOffset
        }
        if (!isSelectedFullyVisible) {
            if (animationsEnabled) {
                listState.animateScrollToItem(targetStart)
            } else {
                listState.scrollToItem(targetStart)
            }
        }
    }

    // Consume all horizontal scroll & fling residuals so dragging inside the date strip never switches screens
    val consumeHorizontalResidual = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = Offset(x = available.x, y = 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(x = available.x, y = 0f)
        }
    }

    val unselectedPillBg = if (theme.isDark) theme.surfaceBg else Color.Transparent
    val monthYearLabel = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .nestedScroll(consumeHorizontalResidual)
            .testTag("schedule_week_strip")
    ) {
        AnimatedVisibility(
            visible = selectedDate != today,
            enter = if (animationsEnabled) fadeIn(tween(180)) + expandVertically(tween(180)) else fadeIn(snap()) + expandVertically(snap()),
            exit = if (animationsEnabled) fadeOut(tween(140)) + shrinkVertically(tween(140)) else fadeOut(snap()) + shrinkVertically(snap())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = monthYearLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.textSecondary
                )

                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(theme.surfaceBg)
                        .clickable { onSelectDate(today) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("button_day_today"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Today,
                        contentDescription = "Jump to today",
                        tint = theme.linkAccentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Today",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.linkAccentColor
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val horizontalPad = 16.dp
            val spacing = 6.dp
            val availableWidth = (maxWidth - horizontalPad * 2 - spacing * 6).coerceAtLeast(308.dp)
            val pillWidth = (availableWidth / 7f).coerceAtLeast(44.dp)

            LazyRow(
                state = listState,
                flingBehavior = snapFlingBehavior,
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("week_strip_lazy_row")
            ) {
                items(
                    count = STRIP_TOTAL_DAYS,
                    key = { index -> index }
                ) { index ->
                    val day = remember(index, baseMonday) {
                        baseMonday.plusDays((index - STRIP_RADIUS_DAYS).toLong())
                    }
                    val isSelected = day == selectedDate
                    val isToday = day == today
                    val hasEvents = daysWithEvents.contains(day)

                    val dayLetter = when (day.dayOfWeek) {
                        DayOfWeek.MONDAY -> "Mon"
                        DayOfWeek.TUESDAY -> "Tue"
                        DayOfWeek.WEDNESDAY -> "Wed"
                        DayOfWeek.THURSDAY -> "Thu"
                        DayOfWeek.FRIDAY -> "Fri"
                        DayOfWeek.SATURDAY -> "Sat"
                        DayOfWeek.SUNDAY -> "Sun"
                    }

                    val colorSpec = if (animationsEnabled) tween<Color>(durationMillis = 180) else snap()
                    val pillBackground by animateColorAsState(
                        targetValue = if (isSelected) theme.selectedDayPillBg else unselectedPillBg,
                        animationSpec = colorSpec,
                        label = "day_pill_bg"
                    )
                    val letterColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> theme.selectedDayPillFg
                            isToday -> theme.linkAccentColor
                            else -> theme.textSecondary
                        },
                        animationSpec = colorSpec,
                        label = "day_pill_letter"
                    )
                    val dayNumColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> theme.selectedDayPillFg
                            isToday -> theme.linkAccentColor
                            else -> theme.textPrimary
                        },
                        animationSpec = colorSpec,
                        label = "day_pill_num"
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isSelected) theme.selectedDayPillFg else theme.dayDotColor,
                        animationSpec = colorSpec,
                        label = "day_pill_dot"
                    )

                    Column(
                        modifier = Modifier
                            .width(pillWidth)
                            .height(60.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(pillBackground)
                            .clickable { onSelectDate(day) }
                            .padding(vertical = 8.dp)
                            .testTag("week_strip_day_$day"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = dayLetter,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            color = letterColor
                        )
                        Text(
                            text = day.dayOfMonth.toString(),
                            fontSize = 15.sp,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                            color = dayNumColor
                        )

                        if (hasEvents) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        } else {
                            Spacer(modifier = Modifier.size(4.dp))
                        }
                    }
                }
            }
        }
    }
}

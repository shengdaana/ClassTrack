package io.github.introbird.classtrack.ui.schedule.components

import android.app.DatePickerDialog
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal data class DayHeaderFitDecision(
    val collapseToOverflow: Boolean,
    val stackButtonsBelow: Boolean,
    val useCompactDate: Boolean,
    val titleFontSizeSp: Float
)

internal fun computeDayHeaderFitDecision(
    innerWidthPx: Float,
    expandedButtonsWidthPx: Float,
    collapsedButtonsWidthPx: Float,
    columnSpacerPx: Float,
    safetyPx: Float,
    titleWidthsByFontSp: List<Pair<Float, Float>>,
    fullDateWidthPx: Float
): DayHeaderFitDecision {
    val defaultTitleSizeSp = titleWidthsByFontSp.firstOrNull()?.first ?: 27f
    val defaultTitleWidthPx = titleWidthsByFontSp.firstOrNull()?.second ?: 0f

    val availableExpandedPx = (innerWidthPx - expandedButtonsWidthPx - columnSpacerPx).coerceAtLeast(0f)
    val fitsExpanded = defaultTitleWidthPx + safetyPx <= availableExpandedPx &&
        fullDateWidthPx + safetyPx <= availableExpandedPx

    if (fitsExpanded) {
        return DayHeaderFitDecision(
            collapseToOverflow = false,
            stackButtonsBelow = false,
            useCompactDate = false,
            titleFontSizeSp = defaultTitleSizeSp
        )
    }

    val availableCollapsedPx = (innerWidthPx - collapsedButtonsWidthPx - columnSpacerPx).coerceAtLeast(0f)
    val fittingSingleRowTitle = titleWidthsByFontSp.firstOrNull { (_, w) ->
        w + safetyPx <= availableCollapsedPx
    }

    val stackButtonsBelow = fittingSingleRowTitle == null
    val resolvedTitleSizeSp = if (fittingSingleRowTitle != null) {
        fittingSingleRowTitle.first
    } else {
        titleWidthsByFontSp.firstOrNull { (_, w) ->
            w + safetyPx <= innerWidthPx
        }?.first ?: (titleWidthsByFontSp.lastOrNull()?.first ?: 18f)
    }

    val textAreaWidthPx = if (stackButtonsBelow) innerWidthPx else availableCollapsedPx
    val fullDateFitsCollapsed = fullDateWidthPx + safetyPx <= textAreaWidthPx

    return DayHeaderFitDecision(
        collapseToOverflow = true,
        stackButtonsBelow = stackButtonsBelow,
        useCompactDate = !fullDateFitsCollapsed,
        titleFontSizeSp = resolvedTitleSizeSp
    )
}

@Composable
fun ScheduleHeader(
    subtitle: String,
    selectedDate: LocalDate,
    currentViewMode: CalendarViewMode,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedEventTypeFilter: EventType?,
    onSelectEventTypeFilter: (EventType?) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSwitchViewMode: (CalendarViewMode) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Schedule",
    showFilterButton: Boolean = true,
    showCalendarButton: Boolean = true,
    isCurrentTab: Boolean = true,
    showTipsButton: Boolean = false,
    hasUnreadTips: Boolean = false,
    onOpenTips: () -> Unit = {}
) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val baseTextStyle = LocalTextStyle.current

    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val dividerColor = theme.surfaceVariantBg
    val activeAccent = theme.linkAccentColor

    var isSearchExpanded by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showCalendarMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val datePickerDialog = remember(selectedDate) {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                onSelectDate(LocalDate.of(year, month + 1, dayOfMonth))
            },
            selectedDate.year,
            selectedDate.monthValue - 1,
            selectedDate.dayOfMonth
        )
    }

    val titleTag = when (currentViewMode) {
        CalendarViewMode.DAY -> "day_schedule_title"
        CalendarViewMode.WEEK -> "week_schedule_title"
        CalendarViewMode.MONTH -> "month_schedule_title"
        CalendarViewMode.EVENTS -> "planner_title"
        CalendarViewMode.ASSIGNMENTS -> "assignments_header_title"
    }
    val subtitleTag = when (currentViewMode) {
        CalendarViewMode.DAY -> "day_selected_date_subtitle"
        CalendarViewMode.WEEK -> "week_range_subtitle"
        CalendarViewMode.MONTH -> "month_year_subtitle"
        CalendarViewMode.EVENTS -> "planner_subtitle"
        CalendarViewMode.ASSIGNMENTS -> "assignments_header_subtitle"
    }

    val compactDayDate = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM"))
    }
    val tipsContentDesc = stringResource(R.string.tips_icon_cd)
    val unreadBadgeDesc = stringResource(R.string.tips_unread_badge_cd)

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isDayHeader = currentViewMode == CalendarViewMode.DAY
            val innerWidth = (maxWidth - 32.dp).coerceAtLeast(0.dp)

            val fitDecision = if (!isDayHeader) {
                DayHeaderFitDecision(
                    collapseToOverflow = false,
                    stackButtonsBelow = false,
                    useCompactDate = false,
                    titleFontSizeSp = 27f
                )
            } else {
                val expandedButtonCount = 2 +
                    (if (showFilterButton) 1 else 0) +
                    (if (showCalendarButton) 1 else 0) +
                    (if (showTipsButton) 1 else 0)
                val collapsedButtonCount = 2 + (if (showCalendarButton) 1 else 0)
                val expandedButtonsWidth = (expandedButtonCount * 48 + (expandedButtonCount - 1).coerceAtLeast(0) * 6).dp
                val collapsedButtonsWidth = (collapsedButtonCount * 48 + (collapsedButtonCount - 1).coerceAtLeast(0) * 6).dp

                val innerWidthPx = with(density) { innerWidth.toPx() }
                val expandedButtonsWidthPx = with(density) { expandedButtonsWidth.toPx() }
                val collapsedButtonsWidthPx = with(density) { collapsedButtonsWidth.toPx() }
                val columnSpacerPx = with(density) { 8.dp.toPx() }
                val safetyPx = with(density) { 4.dp.toPx() }

                val candidateSizes = listOf(27f, 24f, 22f, 20f, 18f, 16f, 14f)
                val titleWidths = remember(title, density, baseTextStyle, candidateSizes) {
                    candidateSizes.map { sizeSp ->
                        val measuredPx = textMeasurer.measure(
                            text = title,
                            style = baseTextStyle.merge(
                                TextStyle(
                                    fontSize = sizeSp.sp,
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.sp
                                )
                            ),
                            softWrap = false,
                            maxLines = 1
                        ).size.width.toFloat()
                        val minGlyphFloorPx = title.length * sizeSp * 0.48f * density.fontScale * density.density
                        sizeSp to maxOf(measuredPx, minGlyphFloorPx)
                    }
                }
                val fullDateWidthPx = remember(subtitle, density, baseTextStyle) {
                    val measuredPx = textMeasurer.measure(
                        text = subtitle,
                        style = baseTextStyle.merge(
                            TextStyle(fontSize = 13.sp, letterSpacing = 0.sp)
                        ),
                        softWrap = false,
                        maxLines = 1
                    ).size.width.toFloat()
                    val minGlyphFloorPx = subtitle.length * 13f * 0.48f * density.fontScale * density.density
                    maxOf(measuredPx, minGlyphFloorPx)
                }

                computeDayHeaderFitDecision(
                    innerWidthPx = innerWidthPx,
                    expandedButtonsWidthPx = expandedButtonsWidthPx,
                    collapsedButtonsWidthPx = collapsedButtonsWidthPx,
                    columnSpacerPx = columnSpacerPx,
                    safetyPx = safetyPx,
                    titleWidthsByFontSp = titleWidths,
                    fullDateWidthPx = fullDateWidthPx
                )
            }

            val displayedSubtitle = if (fitDecision.collapseToOverflow && fitDecision.useCompactDate) {
                compactDayDate
            } else {
                subtitle
            }

            val calendarButton: @Composable () -> Unit = {
                if (showCalendarButton) {
                    Box {
                        RoundActionButton(
                            icon = Icons.Default.CalendarMonth,
                            contentDescription = "Calendar Views",
                            containerColor = controlBg,
                            iconTint = textPrimary,
                            onClick = { showCalendarMenu = true },
                            testTag = "button_calendar_menu"
                        )
                        DropdownMenu(
                            expanded = showCalendarMenu,
                            onDismissRequest = { showCalendarMenu = false },
                            containerColor = controlBg
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Day View",
                                        fontWeight = if (currentViewMode == CalendarViewMode.DAY) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showCalendarMenu = false
                                    onSwitchViewMode(CalendarViewMode.DAY)
                                },
                                modifier = Modifier.testTag("menu_item_day_view")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Week View",
                                        fontWeight = if (currentViewMode == CalendarViewMode.WEEK) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showCalendarMenu = false
                                    onSwitchViewMode(CalendarViewMode.WEEK)
                                },
                                modifier = Modifier.testTag("menu_item_week_view")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Month View",
                                        fontWeight = if (currentViewMode == CalendarViewMode.MONTH) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showCalendarMenu = false
                                    onSwitchViewMode(CalendarViewMode.MONTH)
                                },
                                modifier = Modifier.testTag("menu_item_month_view")
                            )
                            HorizontalDivider(color = dividerColor)
                            DropdownMenuItem(
                                text = { Text("Jump to date") },
                                onClick = {
                                    showCalendarMenu = false
                                    datePickerDialog.show()
                                },
                                modifier = Modifier.testTag("menu_item_jump_to_date")
                            )
                        }
                    }
                }
            }

            val filterDropdownMenu: @Composable () -> Unit = {
                DropdownMenu(
                    expanded = showFilterMenu,
                    onDismissRequest = { showFilterMenu = false },
                    containerColor = controlBg,
                    modifier = Modifier.testTag("menu_filter_categories")
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "All Categories",
                                fontWeight = if (selectedEventTypeFilter == null) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            showFilterMenu = false
                            onSelectEventTypeFilter(null)
                        }
                    )
                    EventType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = type.name,
                                    fontWeight = if (selectedEventTypeFilter == type) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                showFilterMenu = false
                                onSelectEventTypeFilter(type)
                            }
                        )
                    }
                }
            }

            val settingsButton: @Composable () -> Unit = {
                RoundActionButton(
                    icon = Icons.Default.Settings,
                    contentDescription = "Settings",
                    containerColor = controlBg,
                    iconTint = textPrimary,
                    onClick = onOpenSettings,
                    testTag = if (isCurrentTab) "button_settings" else "button_settings_inactive"
                )
            }

            val moreOverflowButton: @Composable () -> Unit = {
                Box {
                    RoundActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.header_more_options),
                        containerColor = controlBg,
                        iconTint = if (isSearchExpanded || searchQuery.isNotEmpty() || selectedEventTypeFilter != null) {
                            activeAccent
                        } else {
                            textPrimary
                        },
                        onClick = { showMoreMenu = true },
                        testTag = if (isCurrentTab) "button_more_menu" else "button_more_menu_inactive"
                    )
                    if (showTipsButton && hasUnreadTips) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(theme.examAccent)
                                .semantics { contentDescription = unreadBadgeDesc }
                                .testTag(if (isCurrentTab) "button_more_unread_dot" else "button_more_unread_dot_inactive")
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        containerColor = controlBg,
                        modifier = Modifier.testTag("menu_header_more_actions")
                    ) {
                        val searchActive = isSearchExpanded || searchQuery.isNotEmpty()
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = if (searchActive) activeAccent else textPrimary
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.header_action_search),
                                    color = if (searchActive) activeAccent else textPrimary
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                isSearchExpanded = !isSearchExpanded
                            },
                            modifier = Modifier
                                .testTag("button_search_toggle")
                                .semantics { contentDescription = "Search Schedule" }
                        )

                        if (showFilterButton) {
                            val filterActive = selectedEventTypeFilter != null
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.FilterList,
                                        contentDescription = null,
                                        tint = if (filterActive) activeAccent else textPrimary
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (selectedEventTypeFilter != null) {
                                            stringResource(R.string.header_action_filter_selected, selectedEventTypeFilter.name)
                                        } else {
                                            stringResource(R.string.header_action_filter)
                                        },
                                        color = if (filterActive) activeAccent else textPrimary
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showFilterMenu = true
                                },
                                modifier = Modifier
                                    .testTag("button_filter_menu")
                                    .semantics { contentDescription = "Filter Events" }
                            )
                        }

                        if (showTipsButton) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = theme.holidayAccent
                                    )
                                },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.header_action_tips),
                                            color = textPrimary
                                        )
                                        if (hasUnreadTips) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(theme.examAccent)
                                                    .semantics { contentDescription = unreadBadgeDesc }
                                                    .testTag("tips_menu_unread_dot")
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenTips()
                                },
                                modifier = Modifier
                                    .testTag(if (isCurrentTab) "button_tips" else "button_tips_inactive")
                                    .semantics { contentDescription = tipsContentDesc }
                            )
                        }
                    }

                    if (showFilterButton) {
                        filterDropdownMenu()
                    }
                }
            }

            val titleAndDateColumn: @Composable (Modifier, TextUnit) -> Unit = { colModifier, titleSize ->
                Column(modifier = colModifier) {
                    Text(
                        text = title,
                        style = baseTextStyle.merge(
                            TextStyle(
                                fontSize = titleSize,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.sp,
                                color = textPrimary
                            )
                        ),
                        maxLines = 1,
                        softWrap = true,
                        overflow = if (fitDecision.collapseToOverflow) TextOverflow.Clip else TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(titleTag)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = displayedSubtitle,
                        style = baseTextStyle.merge(
                            TextStyle(
                                fontSize = 13.sp,
                                letterSpacing = 0.sp,
                                color = textSecondary
                            )
                        ),
                        maxLines = if (fitDecision.collapseToOverflow && fitDecision.useCompactDate) 2 else 1,
                        softWrap = true,
                        overflow = if (fitDecision.collapseToOverflow) TextOverflow.Clip else TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(subtitleTag)
                    )
                }
            }

            if (fitDecision.collapseToOverflow && fitDecision.stackButtonsBelow) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
                ) {
                    titleAndDateColumn(Modifier.fillMaxWidth(), fitDecision.titleFontSizeSp.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        calendarButton()
                        settingsButton()
                        moreOverflowButton()
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    titleAndDateColumn(Modifier.weight(1f), fitDecision.titleFontSizeSp.sp)

                    Spacer(modifier = Modifier.width(8.dp))

                    if (fitDecision.collapseToOverflow) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            calendarButton()
                            settingsButton()
                            moreOverflowButton()
                        }
                    } else {
                        // Order: Search, Filter, Calendar, (Tips on Day), Settings (6dp gaps)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RoundActionButton(
                                icon = Icons.Default.Search,
                                contentDescription = "Search Schedule",
                                containerColor = controlBg,
                                iconTint = if (isSearchExpanded || searchQuery.isNotEmpty()) activeAccent else textPrimary,
                                onClick = { isSearchExpanded = !isSearchExpanded },
                                testTag = "button_search_toggle"
                            )

                            if (showFilterButton) {
                                Box {
                                    RoundActionButton(
                                        icon = Icons.Default.FilterList,
                                        contentDescription = "Filter Events",
                                        containerColor = controlBg,
                                        iconTint = if (selectedEventTypeFilter != null) activeAccent else textPrimary,
                                        onClick = { showFilterMenu = true },
                                        testTag = "button_filter_menu"
                                    )
                                    filterDropdownMenu()
                                }
                            }

                            calendarButton()

                            if (showTipsButton) {
                                Box(modifier = Modifier.testTag(if (isCurrentTab) "button_tips" else "button_tips_inactive")) {
                                    RoundActionButton(
                                        icon = Icons.Default.Lightbulb,
                                        contentDescription = tipsContentDesc,
                                        containerColor = controlBg,
                                        iconTint = theme.holidayAccent,
                                        onClick = onOpenTips,
                                        testTag = if (isCurrentTab) "button_tips_inner" else "button_tips_inner_inactive"
                                    )
                                    if (hasUnreadTips) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 8.dp, end = 8.dp)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(theme.examAccent)
                                        )
                                    }
                                }
                            }

                            settingsButton()
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isSearchExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search subject, venue, topic...", fontSize = 13.sp) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = textSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = controlBg,
                        unfocusedContainerColor = controlBg,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_timetable_input")
                )
            }
        }
    }
}

@Composable
fun SettingsHeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrentTab: Boolean = true
) {
    val theme = LocalAppTheme.current
    RoundActionButton(
        icon = Icons.Default.Settings,
        contentDescription = "Settings",
        containerColor = theme.surfaceBg,
        iconTint = theme.textPrimary,
        onClick = onClick,
        testTag = if (isCurrentTab) "button_settings" else "button_settings_inactive",
        modifier = modifier
    )
}

@Composable
private fun RoundActionButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(CircleShape)
            .clickable { onClick() }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Preview(name = "Day Header 320dp", widthDp = 320, showBackground = true)
@Composable
private fun ScheduleHeaderNarrow320Preview() {
    ScheduleHeaderPreviewContent()
}

@Preview(name = "Day Header 360dp", widthDp = 360, showBackground = true)
@Composable
private fun ScheduleHeader360Preview() {
    ScheduleHeaderPreviewContent()
}

@Preview(
    name = "Day Header 360dp Large Font",
    widthDp = 360,
    fontScale = 1.5f,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO
)
@Composable
private fun ScheduleHeader360LargeFontPreview() {
    ScheduleHeaderPreviewContent()
}

@Preview(name = "Day Header 540dp Wide", widthDp = 540, showBackground = true)
@Composable
private fun ScheduleHeaderWide540Preview() {
    ScheduleHeaderPreviewContent()
}

@Composable
private fun ScheduleHeaderPreviewContent() {
    val sampleDate = LocalDate.of(2026, 12, 29)
    ClassTrackTheme {
        ScheduleHeader(
            subtitle = sampleDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            selectedDate = sampleDate,
            currentViewMode = CalendarViewMode.DAY,
            searchQuery = "",
            onSearchQueryChange = {},
            selectedEventTypeFilter = null,
            onSelectEventTypeFilter = {},
            onSelectDate = {},
            onSwitchViewMode = {},
            onOpenSettings = {},
            showTipsButton = true,
            hasUnreadTips = true,
            onOpenTips = {}
        )
    }
}

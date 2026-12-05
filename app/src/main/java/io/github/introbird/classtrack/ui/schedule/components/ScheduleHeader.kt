package io.github.introbird.classtrack.ui.schedule.components

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.theme.LocalAppTheme
import java.time.LocalDate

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
    isCurrentTab: Boolean = true
) {
    val theme = LocalAppTheme.current
    val context = LocalContext.current

    val controlBg = theme.surfaceBg
    val textPrimary = theme.textPrimary
    val textSecondary = theme.textSecondary
    val dividerColor = theme.surfaceVariantBg
    val activeAccent = theme.linkAccentColor

    var isSearchExpanded by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showCalendarMenu by remember { mutableStateOf(false) }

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

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Medium,
                    color = textPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(titleTag)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(subtitleTag)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Order: Search, Filter, Calendar, Settings (6dp gaps, fits 360dp cleanly)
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
                        DropdownMenu(
                            expanded = showFilterMenu,
                            onDismissRequest = { showFilterMenu = false },
                            containerColor = controlBg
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
                }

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

                RoundActionButton(
                    icon = Icons.Default.Settings,
                    contentDescription = "Settings",
                    containerColor = controlBg,
                    iconTint = textPrimary,
                    onClick = onOpenSettings,
                    testTag = if (isCurrentTab) "button_settings" else "button_settings_inactive"
                )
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

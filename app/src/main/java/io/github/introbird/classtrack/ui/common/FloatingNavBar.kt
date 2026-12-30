package io.github.introbird.classtrack.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

enum class MainNavTab {
    SCHEDULE,
    ASSIGNMENTS,
    PLANNER
}

@Composable
fun AssignmentsNavIcon(
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val pillCircleBg = if (selected) theme.navSelectedBg else theme.navPillBg
    Box(
        modifier = modifier
            .size(20.dp)
            .testTag("assignments_nav_icon"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (selected) {
                Icons.AutoMirrored.Filled.Assignment
            } else {
                Icons.AutoMirrored.Outlined.Assignment
            },
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(10.dp)
                .clip(CircleShape)
                .background(pillCircleBg)
                .testTag("assignments_nav_icon_badge"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(8.dp)
            )
        }
    }
}

@Composable
fun FloatingNavBar(
    selectedTab: MainNavTab,
    onTabSelected: (MainNavTab) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAddButton: Boolean = true,
    isAddMenuExpanded: Boolean = false,
    plannerBadgeCount: Int = 0,
    animationsEnabled: Boolean = true
) {
    val theme = LocalAppTheme.current
    val navBarContainerBg = theme.navPillBg
    val activePillBg = theme.navSelectedBg
    val activeTextColor = theme.navSelectedFg
    val inactiveTextColor = theme.navUnselectedFg
    val fabBg = theme.fabBg
    val fabFg = theme.fabFg

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
            .testTag("floating_nav_bar"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Main Tab Pill Capsule
            SurfacePill(
                containerColor = navBarContainerBg,
                modifier = Modifier.testTag("main_bottom_nav")
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    NavTabItem(
                        title = "Schedule",
                        selected = selectedTab == MainNavTab.SCHEDULE,
                        selectedIcon = Icons.Filled.CalendarMonth,
                        unselectedIcon = Icons.Outlined.CalendarMonth,
                        activeBg = activePillBg,
                        activeText = activeTextColor,
                        inactiveText = inactiveTextColor,
                        onClick = { onTabSelected(MainNavTab.SCHEDULE) },
                        testTag = "nav_item_schedule",
                        animationsEnabled = animationsEnabled
                    )

                    NavTabItem(
                        title = "Assignments",
                        selected = selectedTab == MainNavTab.ASSIGNMENTS,
                        activeBg = activePillBg,
                        activeText = activeTextColor,
                        inactiveText = inactiveTextColor,
                        onClick = { onTabSelected(MainNavTab.ASSIGNMENTS) },
                        testTag = "nav_item_assignments",
                        animationsEnabled = animationsEnabled,
                        iconContent = { isSelected, tint ->
                            AssignmentsNavIcon(selected = isSelected, tint = tint)
                        }
                    )

                    NavTabItem(
                        title = "Planner",
                        selected = selectedTab == MainNavTab.PLANNER,
                        selectedIcon = Icons.Filled.EventNote,
                        unselectedIcon = Icons.Outlined.EventNote,
                        activeBg = activePillBg,
                        activeText = activeTextColor,
                        inactiveText = inactiveTextColor,
                        onClick = { onTabSelected(MainNavTab.PLANNER) },
                        badgeCount = plannerBadgeCount,
                        badgeBg = theme.examAccent,
                        badgeFg = theme.onCategoryAccent,
                        testTag = "nav_item_planner",
                        animationsEnabled = animationsEnabled
                    )
                }
            }

            if (showAddButton) {
                Spacer(modifier = Modifier.width(10.dp))

                val rotationSpec = if (animationsEnabled) tween<Float>(durationMillis = 160) else snap()
                val iconRotation by animateFloatAsState(
                    targetValue = if (isAddMenuExpanded) 45f else 0f,
                    animationSpec = rotationSpec,
                    label = "fab_icon_rotation"
                )
                val fabDesc = stringResource(
                    if (isAddMenuExpanded) R.string.fab_menu_close_desc else R.string.fab_menu_open_desc
                )

                // Separate 48dp Round "+" Button
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(elevation = 6.dp, shape = CircleShape)
                        .clip(CircleShape)
                        .background(fabBg)
                        .clickable { onAddClick() }
                        .testTag("fab_add_session"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = fabDesc,
                        tint = fabFg,
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(iconRotation)
                    )
                }
            }
        }
    }
}

@Composable
private fun SurfacePill(
    containerColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .shadow(elevation = 6.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(containerColor)
    ) {
        content()
    }
}

@Composable
private fun NavTabItem(
    title: String,
    selected: Boolean,
    activeBg: Color,
    activeText: Color,
    inactiveText: Color,
    onClick: () -> Unit,
    testTag: String,
    selectedIcon: ImageVector? = null,
    unselectedIcon: ImageVector? = null,
    iconContent: (@Composable (Boolean, Color) -> Unit)? = null,
    badgeCount: Int = 0,
    badgeBg: Color = activeBg,
    badgeFg: Color = activeText,
    animationsEnabled: Boolean = true
) {
    val colorSpec = if (animationsEnabled) tween<Color>(durationMillis = 180) else snap()
    val bgAnimated by animateColorAsState(
        targetValue = if (selected) activeBg else Color.Transparent,
        animationSpec = colorSpec,
        label = "nav_tab_bg"
    )
    val textAnimated by animateColorAsState(
        targetValue = if (selected) activeText else inactiveText,
        animationSpec = colorSpec,
        label = "nav_tab_text"
    )
    val itemDescription = if (badgeCount > 0) "$title ($badgeCount unread)" else title

    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
            .height(40.dp)
            .clip(CircleShape)
            .background(bgAnimated)
            .clickable { onClick() }
            .padding(horizontal = if (selected) 14.dp else 12.dp)
            .semantics { contentDescription = itemDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (iconContent != null) {
                iconContent(selected, textAnimated)
            } else if (selectedIcon != null && unselectedIcon != null) {
                Icon(
                    imageVector = if (selected) selectedIcon else unselectedIcon,
                    contentDescription = itemDescription,
                    tint = textAnimated,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = if (animationsEnabled) fadeIn(tween(150)) + expandHorizontally(tween(150)) else fadeIn(snap()) + expandHorizontally(snap()),
                exit = if (animationsEnabled) fadeOut(tween(120)) + shrinkHorizontally(tween(120)) else fadeOut(snap()) + shrinkHorizontally(snap())
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textAnimated,
                    maxLines = 1
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeBg)
                        .testTag("${testTag}_badge")
                )
            }
        }
    }
}

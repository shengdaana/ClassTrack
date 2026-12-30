package io.github.introbird.classtrack.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@Composable
fun UniversalAddFabMenu(
    expanded: Boolean,
    animationsEnabled: Boolean,
    onDismiss: () -> Unit,
    onAddAssignment: () -> Unit,
    onAddReminder: () -> Unit,
    onAddClass: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = expanded) {
        onDismiss()
    }

    val theme = LocalAppTheme.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val enterFade = if (animationsEnabled) fadeIn(tween(150)) else fadeIn(snap())
    val exitFade = if (animationsEnabled) fadeOut(tween(120)) else fadeOut(snap())
    val enterMenu = if (animationsEnabled) {
        fadeIn(tween(160)) + slideInVertically(tween(160)) { it / 3 } + scaleIn(tween(160), initialScale = 0.92f)
    } else {
        fadeIn(snap())
    }
    val exitMenu = if (animationsEnabled) {
        fadeOut(tween(110)) + slideOutVertically(tween(110)) { it / 4 } + scaleOut(tween(110), targetScale = 0.94f)
    } else {
        fadeOut(snap())
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = expanded,
            enter = enterFade,
            exit = exitFade
        ) {
            val closeDesc = stringResource(R.string.fab_menu_close_desc)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = if (theme.isDark) 0.54f else 0.34f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
                    .semantics { contentDescription = closeDesc }
                    .testTag("fab_menu_scrim")
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = enterMenu,
            exit = exitMenu,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 84.dp + navBarBottomPadding)
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("fab_menu_container")
            ) {
                FabMenuOptionRow(
                    label = stringResource(R.string.fab_menu_add_assignment),
                    icon = Icons.AutoMirrored.Outlined.Assignment,
                    testTag = "fab_menu_add_assignment",
                    onClick = {
                        onDismiss()
                        onAddAssignment()
                    }
                )
                FabMenuOptionRow(
                    label = stringResource(R.string.fab_menu_add_reminder),
                    icon = Icons.Outlined.NotificationsActive,
                    testTag = "fab_menu_add_reminder",
                    onClick = {
                        onDismiss()
                        onAddReminder()
                    }
                )
                FabMenuOptionRow(
                    label = stringResource(R.string.fab_menu_add_class),
                    icon = Icons.Outlined.CalendarToday,
                    testTag = "fab_menu_add_class",
                    onClick = {
                        onDismiss()
                        onAddClass()
                    }
                )
            }
        }
    }
}

@Composable
private fun FabMenuOptionRow(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val theme = LocalAppTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = theme.navPillBg,
        contentColor = theme.textPrimary,
        shadowElevation = 6.dp,
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .semantics { contentDescription = label }
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.textPrimary
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(theme.navSelectedBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = theme.navSelectedFg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

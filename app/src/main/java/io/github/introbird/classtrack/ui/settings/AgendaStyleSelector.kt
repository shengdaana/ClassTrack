package io.github.introbird.classtrack.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.ui.theme.AgendaStyle
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun AgendaStyleSettingRow(
    selectedStyle: AgendaStyle,
    onSelectStyle: (AgendaStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalAppTheme.current
    val resolvedTint = theme.practicalAccent
    val circleBg = resolvedTint.copy(alpha = if (theme.isDark) 0.22f else 0.12f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("agenda_style_selector"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(circleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ViewAgenda,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Agenda style",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.textPrimary
                )
                Text(
                    text = "How classes look in Day view",
                    fontSize = 12.sp,
                    color = theme.textSecondary,
                    lineHeight = 16.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AgendaStyle.entries.forEach { style ->
                AgendaStylePreviewOptionCard(
                    style = style,
                    isSelected = selectedStyle == style,
                    theme = theme,
                    onClick = { onSelectStyle(style) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AgendaStylePreviewOptionCard(
    style: AgendaStyle,
    isSelected: Boolean,
    theme: AppThemeSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) {
        theme.primaryBtnBg
    } else {
        theme.outlineColor.copy(alpha = 0.5f)
    }
    val borderWidth = if (isSelected) 2.dp else 1.dp
    val cardBg = if (isSelected) {
        theme.surfaceVariantBg.copy(alpha = if (theme.isDark) 0.55f else 0.45f)
    } else {
        theme.surfaceBg
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(width = borderWidth, color = borderColor, shape = RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                selected = isSelected
                role = Role.RadioButton
            }
            .padding(10.dp)
            .testTag("agenda_style_option_${style.prefValue}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MiniAgendaPreview(
            style = style,
            theme = theme,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = style.label,
                    fontSize = 13.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = style.subtitle,
                    fontSize = 11.sp,
                    color = theme.textSecondary,
                    lineHeight = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(theme.primaryBtnBg)
                        .testTag("agenda_style_check_${style.prefValue}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = theme.primaryBtnFg,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniAgendaPreview(
    style: AgendaStyle,
    theme: AppThemeSpec,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(66.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(theme.screenBg)
            .border(1.dp, theme.outlineColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        when (style) {
            AgendaStyle.ICON_TIMELINE -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiniTimelineRow(
                        accent = theme.lectureAccent,
                        connectorColor = theme.outlineVariantColor,
                        titleBarColor = theme.textPrimary,
                        subtitleBarColor = theme.textSecondary,
                        isDark = theme.isDark,
                        showConnector = true
                    )
                    MiniTimelineRow(
                        accent = theme.practicalAccent,
                        connectorColor = theme.outlineVariantColor,
                        titleBarColor = theme.textPrimary,
                        subtitleBarColor = theme.textSecondary,
                        isDark = theme.isDark,
                        showConnector = false
                    )
                }
            }
            AgendaStyle.ACCENT_BAR -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MiniAccentBarRow(
                        barColor = theme.lectureAccent,
                        cardBg = theme.surfaceContainerColor,
                        titleBarColor = theme.textPrimary,
                        subtitleBarColor = theme.textSecondary,
                        pillBg = theme.surfaceVariantBg
                    )
                    MiniAccentBarRow(
                        barColor = theme.practicalAccent,
                        cardBg = theme.surfaceContainerColor,
                        titleBarColor = theme.textPrimary,
                        subtitleBarColor = theme.textSecondary,
                        pillBg = theme.surfaceVariantBg
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniTimelineRow(
    accent: androidx.compose.ui.graphics.Color,
    connectorColor: androidx.compose.ui.graphics.Color,
    titleBarColor: androidx.compose.ui.graphics.Color,
    subtitleBarColor: androidx.compose.ui.graphics.Color,
    isDark: Boolean,
    showConnector: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .weight(1f)
                        .background(connectorColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (showConnector) 5.dp else 0.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accent.copy(alpha = if (isDark) 0.28f else 0.16f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(titleBarColor.copy(alpha = 0.72f))
                    )
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(subtitleBarColor.copy(alpha = 0.55f))
                    )
                }
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(titleBarColor.copy(alpha = 0.14f))
                )
            }
        }
    }
}

@Composable
private fun MiniAccentBarRow(
    barColor: androidx.compose.ui.graphics.Color,
    cardBg: androidx.compose.ui.graphics.Color,
    titleBarColor: androidx.compose.ui.graphics.Color,
    subtitleBarColor: androidx.compose.ui.graphics.Color,
    pillBg: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(cardBg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(barColor)
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(titleBarColor.copy(alpha = 0.75f))
                )
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(subtitleBarColor.copy(alpha = 0.55f))
                )
            }
            Box(
                modifier = Modifier
                    .width(14.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(pillBg)
            )
        }
    }
}

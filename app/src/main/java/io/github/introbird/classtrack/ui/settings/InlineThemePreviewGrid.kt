package io.github.introbird.classtrack.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.ui.theme.AppThemeId
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

/**
 * 2x2 grid of tappable inline theme preview cards inside Settings > Appearance.
 * Every swatch color comes directly from AppThemes.specFor(id) (no hardcoded hex values).
 */
@Composable
fun InlineThemePreviewGrid(
    activeThemeId: AppThemeId,
    onSelectTheme: (AppThemeId) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalAppTheme.current
    val rows = listOf(
        listOf(AppThemeId.CLASSIC_LIGHT, AppThemeId.CLASSIC_DARK),
        listOf(AppThemeId.CITRUS_POP, AppThemeId.OCEAN_DUSK)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("inline_theme_preview_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { themeId ->
                    val spec = AppThemes.specFor(themeId)
                    val isSelected = themeId == activeThemeId
                    val borderColor = if (isSelected) activeTheme.lectureAccent else activeTheme.outlineVariantColor
                    val borderWidth = if (isSelected) 2.dp else 1.dp

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 84.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(spec.screenBg)
                            .border(borderWidth, borderColor, RoundedCornerShape(16.dp))
                            .semantics {
                                contentDescription = "${themeId.displayName} theme" + if (isSelected) ", selected" else ""
                                selected = isSelected
                            }
                            .clickable(role = Role.RadioButton) { onSelectTheme(themeId) }
                            .padding(10.dp)
                            .testTag("inline_theme_card_${themeId.prefValue}"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Miniature card preview strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(spec.surfaceBg)
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(spec.lectureAccent)
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(spec.practicalAccent)
                            )
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(spec.examAccent)
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = spec.lectureAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(spec.textSecondary.copy(alpha = 0.25f))
                                )
                            }
                        }
                        Text(
                            text = themeId.displayName,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = spec.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

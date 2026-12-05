package io.github.introbird.classtrack.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.common.EventColorHelper
import io.github.introbird.classtrack.ui.theme.AppThemeId
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.AppearanceMode
import io.github.introbird.classtrack.ui.theme.LocalAppTheme

@Composable
fun ThemesScreen(
    appearanceMode: AppearanceMode,
    selectedLightTheme: AppThemeId,
    selectedDarkTheme: AppThemeId,
    onSelectAppearanceMode: (AppearanceMode) -> Unit,
    onSelectLightTheme: (AppThemeId) -> Unit,
    onSelectDarkTheme: (AppThemeId) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTheme = LocalAppTheme.current
    BackHandler(onBack = onNavigateBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(activeTheme.screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("themes_screen")
    ) {
        // Themes Screen Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(activeTheme.surfaceBg)
                    .clickable { onNavigateBack() }
                    .testTag("themes_back_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = activeTheme.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = "Themes",
                fontSize = 27.sp,
                fontWeight = FontWeight.Medium,
                color = activeTheme.textPrimary,
                modifier = Modifier.testTag("themes_title")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Segmented System / Light / Dark control
            item(key = "appearance_mode_selector") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Appearance",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = activeTheme.textSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(activeTheme.surfaceBg)
                            .padding(4.dp)
                            .testTag("appearance_mode_segmented"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            val selected = mode == appearanceMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) activeTheme.primaryBtnBg else Color.Transparent
                                    )
                                    .clickable { onSelectAppearanceMode(mode) }
                                    .padding(vertical = 10.dp)
                                    .testTag("appearance_mode_${mode.prefValue}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 14.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) activeTheme.primaryBtnFg else activeTheme.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Light themes section
            item(key = "light_themes_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Light theme",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = activeTheme.textSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppThemeId.lightThemes.forEach { themeId ->
                            ThemePreviewTile(
                                previewTheme = AppThemes.specFor(themeId),
                                currentActiveTheme = activeTheme,
                                isSelectedForGroup = selectedLightTheme == themeId,
                                isInUseNow = activeTheme.id == themeId,
                                onClick = { onSelectLightTheme(themeId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Dark themes section
            item(key = "dark_themes_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Dark theme",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = activeTheme.textSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppThemeId.darkThemes.forEach { themeId ->
                            ThemePreviewTile(
                                previewTheme = AppThemes.specFor(themeId),
                                currentActiveTheme = activeTheme,
                                isSelectedForGroup = selectedDarkTheme == themeId,
                                isInUseNow = activeTheme.id == themeId,
                                onClick = { onSelectDarkTheme(themeId) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewTile(
    previewTheme: AppThemeSpec,
    currentActiveTheme: AppThemeSpec,
    isSelectedForGroup: Boolean,
    isInUseNow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderStroke = if (isSelectedForGroup) {
        BorderStroke(2.dp, currentActiveTheme.todayRingColor)
    } else {
        BorderStroke(1.dp, currentActiveTheme.outlineColor.copy(alpha = 0.45f))
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("theme_card_${previewTheme.id.prefValue}"),
        shape = RoundedCornerShape(22.dp),
        color = currentActiveTheme.surfaceBg,
        border = borderStroke,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature Day Screen Canvas
            MiniDayScreenPreview(
                theme = previewTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(182.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = previewTheme.id.displayName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = currentActiveTheme.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isInUseNow) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(currentActiveTheme.todayRingColor.copy(alpha = 0.14f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("badge_in_use_${previewTheme.id.prefValue}")
                        ) {
                            Text(
                                text = "In use now",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = currentActiveTheme.linkAccentColor,
                                maxLines = 1
                            )
                        }
                    } else {
                        Text(
                            text = if (previewTheme.isDark) "Dark" else "Light",
                            fontSize = 11.sp,
                            color = currentActiveTheme.textSecondary
                        )
                    }
                }

                if (isSelectedForGroup) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(currentActiveTheme.primaryBtnBg)
                            .testTag("check_badge_${previewTheme.id.prefValue}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = currentActiveTheme.primaryBtnFg,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDayScreenPreview(
    theme: AppThemeSpec,
    modifier: Modifier = Modifier
) {
    val heroSample = TimetableEvent(
        id = "preview-pharmacology",
        date = "2026-11-18",
        startTime = "08:00",
        endTime = "09:00",
        subject = "Pharmacology",
        eventType = EventType.LECTURE,
        color = "#1976D2"
    )
    val microSample = TimetableEvent(
        id = "preview-microbiology",
        date = "2026-11-18",
        startTime = "09:00",
        endTime = "10:00",
        subject = "Microbiology",
        eventType = EventType.LECTURE,
        color = "#EAB308"
    )
    val obgLectureSample = TimetableEvent(
        id = "preview-obg-lecture",
        date = "2026-11-18",
        startTime = "12:00",
        endTime = "13:00",
        subject = "Obstetrics & Gynaecology",
        eventType = EventType.LECTURE,
        color = "#E64A19"
    )
    val obgPostingSample = TimetableEvent(
        id = "preview-obg-posting",
        date = "2026-11-18",
        startTime = "09:15",
        endTime = "11:45",
        subject = "OBG-1 Posting",
        eventType = EventType.PRACTICAL,
        color = "#E64A19",
        seriesId = "posting|obg1"
    )
    val heroSampleStyle = EventColorHelper.getColorStyle(heroSample, theme)
    val microStyle = EventColorHelper.getColorStyle(microSample, theme)
    val obgLectureStyle = EventColorHelper.getColorStyle(obgLectureSample, theme)
    val obgPostingStyle = EventColorHelper.getColorStyle(obgPostingSample, theme)

    val heroStyleContainer = if (theme.usesSubjectNowCardTint) {
        heroSampleStyle.containerColor
    } else {
        theme.nowCardBg
    }
    val heroTitle = if (theme.usesSubjectNowCardTint) heroSampleStyle.titleColor else theme.nowCardTitleColor
    val heroBadgeBg = if (theme.usesSubjectNowCardTint) heroSampleStyle.baseColor else theme.nowCardBadgeBg
    val heroBadgeFg = if (theme.usesSubjectNowCardTint) theme.onCategoryAccent else theme.nowCardBadgeTextColor
    val heroProgress = if (theme.usesSubjectNowCardTint) heroSampleStyle.titleColor else theme.nowCardProgressColor
    val heroTrack = if (theme.usesSubjectNowCardTint) {
        heroSampleStyle.progressTrackColor
    } else {
        theme.nowCardTrackColor
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(theme.screenBg)
            .border(1.dp, theme.outlineColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Mini header bar: Schedule title + small circle buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(theme.textPrimary)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(theme.surfaceBg)
                        )
                    }
                }
            }

            // Mini 7 day pills with selected pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                repeat(7) { dayIdx ->
                    val selected = dayIdx == 2
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                when {
                                    selected -> theme.selectedDayPillBg
                                    theme.isDark -> theme.surfaceBg
                                    else -> Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) theme.selectedDayPillFg else theme.dayDotColor.copy(alpha = 0.7f)
                                )
                        )
                    }
                }
            }

            // Mini Hero Now Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(heroStyleContainer)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(heroBadgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "Now",
                        fontSize = 6.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroBadgeFg
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.7f)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(heroTitle)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(heroTrack)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(heroProgress)
                    )
                }
            }

            // Distinct Subject Tile (Microbiology)
            MiniEventTile(
                pairContainer = microStyle.containerColor,
                pairText = microStyle.titleColor,
                isPosting = false
            )

            // Matching OBG Lecture Tile
            MiniEventTile(
                pairContainer = obgLectureStyle.containerColor,
                pairText = obgLectureStyle.titleColor,
                isPosting = false
            )

            // Matching OBG Posting Tile (deepened + miniature posting pill)
            MiniEventTile(
                pairContainer = obgPostingStyle.containerColor,
                pairText = obgPostingStyle.titleColor,
                isPosting = true
            )
        }

        // Mini Floating Nav Bar + "+" FAB pinned at bottom
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(theme.navPillBg)
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(theme.navSelectedBg)
                )
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(theme.navUnselectedFg.copy(alpha = 0.55f))
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(theme.fabBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(theme.fabFg)
                )
            }
        }
    }
}

@Composable
private fun MiniEventTile(
    pairContainer: Color,
    pairText: Color,
    isPosting: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(pairContainer)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(pairText)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(pairText.copy(alpha = 0.65f))
            )
        }
        if (isPosting) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(pairText.copy(alpha = 0.15f))
                    .padding(horizontal = 4.dp, vertical = 1.5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(pairText)
                )
            }
        }
    }
}

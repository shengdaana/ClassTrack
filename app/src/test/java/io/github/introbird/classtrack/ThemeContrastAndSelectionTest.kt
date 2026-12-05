package io.github.introbird.classtrack

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.TimeSlotRow
import io.github.introbird.classtrack.domain.timetable.WeekGridCalculator
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.MonthCalendarView
import io.github.introbird.classtrack.ui.schedule.components.ClassDetailSheet
import io.github.introbird.classtrack.ui.schedule.components.EventCard
import io.github.introbird.classtrack.ui.schedule.components.SlotOverflowSheet
import io.github.introbird.classtrack.ui.schedule.components.WeekListView
import io.github.introbird.classtrack.ui.schedule.components.WeekSlotGrid
import io.github.introbird.classtrack.ui.settings.ThemesScreen
import io.github.introbird.classtrack.ui.theme.AppThemeId
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.AppearanceMode
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeContrastAndSelectionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val allThemes = listOf(
        AppThemes.ClassicLight,
        AppThemes.ClassicDark,
        AppThemes.CitrusPop,
        AppThemes.OceanDusk
    )

    private val fourteenKnownHexes = listOf(
        "#EAB308", // Microbiology
        "#1976D2", // Pharmacology
        "#EF6C00", // Pathology
        "#7B1FA2", // Forensic Medicine
        "#00897B", // General Medicine
        "#2E7D32", // Community Medicine
        "#00ACC1", // General Surgery
        "#E64A19", // OBG
        "#C2185B", // AETCOM
        "#AD1457", // Paediatrics
        "#5C6BC0", // ENT
        "#26A69A", // Ophthalmology
        "#D32F2F", // EXAM
        "#D81B60"  // PERSONAL
    )

    private fun rgbDistance(c1: Color, c2: Color): Double {
        val dr = (c1.red - c2.red) * 255.0
        val dg = (c1.green - c2.green) * 255.0
        val db = (c1.blue - c2.blue) * 255.0
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun circularHueDist(h1: Float, h2: Float): Float {
        val d = abs(h1 - h2) % 360f
        return if (d > 180f) 360f - d else d
    }

    @Test
    fun allSubjectAndEventTypeColorsMaintainAtLeast45ContrastAcrossAllFourThemes() {
        val sampleSubjects = listOf(
            "Anatomy",
            "Physiology",
            "Biochemistry",
            "Pathology",
            "Pharmacology",
            "Microbiology",
            "Forensic Medicine",
            "Community Medicine",
            "OBG-1 Posting"
        )
        val customHexes = listOf("#FFEB3B", "#1976D2", "#000000", "#FFFFFF", "#FF6D00", "#8E24AA")

        allThemes.forEach { theme ->
            theme.subjectPalette.forEachIndexed { idx, pair ->
                val resolved = AppThemes.contrastRatio(pair.titleColor, pair.containerColor)
                assertTrue(
                    "${theme.id.displayName} subjectPalette[$idx] contrast was $resolved (< 4.5)",
                    resolved >= 4.5
                )
            }

            sampleSubjects.forEach { subject ->
                EventType.entries.forEach { type ->
                    listOf(false, true).forEach { isNow ->
                        val event = TimetableEvent(
                            id = "test-$subject-$type-$isNow",
                            date = "2026-11-18",
                            startTime = "09:00",
                            endTime = "10:00",
                            subject = subject,
                            eventType = type
                        )
                        val style = theme.styleForEvent(event, isNow = isNow)
                        val ratio = AppThemes.contrastRatio(style.titleColor, style.containerColor)
                        assertTrue(
                            "${theme.id.displayName} style for $subject/$type/isNow=$isNow contrast=$ratio",
                            ratio >= 4.5
                        )
                    }
                }
            }

            val sampleEvent = TimetableEvent(
                id = "now-sample",
                date = "2026-11-18",
                startTime = "09:00",
                endTime = "10:00",
                subject = "Pathology",
                eventType = EventType.LECTURE
            )
            val nowStyle = theme.nowCardStyleForEvent(sampleEvent)
            val nowTitleRatio = AppThemes.contrastRatio(nowStyle.titleColor, nowStyle.containerColor)
            val nowBadgeRatio = AppThemes.contrastRatio(nowStyle.badgeTextColor, nowStyle.badgeBg)
            assertTrue("${theme.id.displayName} NowCard title contrast=$nowTitleRatio", nowTitleRatio >= 4.5)
            assertTrue("${theme.id.displayName} NowCard badge contrast=$nowBadgeRatio", nowBadgeRatio >= 4.5)

            customHexes.forEach { hex ->
                val customEvent = TimetableEvent(
                    id = "custom-$hex",
                    date = "2026-11-18",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Custom Class",
                    color = hex
                )
                val style = theme.styleForEvent(customEvent, isNow = false)
                val ratio = AppThemes.contrastRatio(style.titleColor, style.containerColor)
                assertTrue(
                    "${theme.id.displayName} custom hex $hex contrast=$ratio (< 4.5)",
                    ratio >= 4.5
                )
            }
        }
    }

    @Test
    fun citrusPopAndOceanDuskAll14ExplicitPairsAreDistinctAndHighContrastIncludingPostings() {
        listOf(AppThemes.CitrusPop, AppThemes.OceanDusk).forEach { theme ->
            val styles = fourteenKnownHexes.mapIndexed { index, hex ->
                val event = TimetableEvent(
                    id = "known-$index",
                    date = "2026-11-18",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Subject $index",
                    color = hex
                )
                theme.styleForEvent(event)
            }

            // Pairwise container RGB distance strictly above 25 across all 14 entries
            for (i in styles.indices) {
                for (j in i + 1 until styles.size) {
                    val dist = rgbDistance(styles[i].containerColor, styles[j].containerColor)
                    assertTrue(
                        "${theme.id.displayName} entries $i (${fourteenKnownHexes[i]}) and $j (${fourteenKnownHexes[j]}) RGB distance=$dist (must be > 25)",
                        dist > 25.0
                    )
                }
            }

            // Every pair and its posting variant maintains >= 4.5:1 contrast
            fourteenKnownHexes.forEachIndexed { index, hex ->
                val lecture = TimetableEvent(
                    id = "lec-$index",
                    date = "2026-11-18",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Dept $index",
                    color = hex
                )
                val posting = TimetableEvent(
                    id = "post-$index",
                    date = "2026-11-18",
                    startTime = "09:15",
                    endTime = "11:45",
                    subject = "Dept $index Posting",
                    color = hex,
                    seriesId = "posting|dept$index"
                )
                val lecStyle = theme.styleForEvent(lecture)
                val postStyle = theme.styleForEvent(posting)
                assertTrue(
                    "${theme.id.displayName} lecture $hex contrast < 4.5",
                    AppThemes.contrastRatio(lecStyle.titleColor, lecStyle.containerColor) >= 4.5
                )
                assertTrue(
                    "${theme.id.displayName} posting $hex contrast < 4.5",
                    AppThemes.contrastRatio(postStyle.titleColor, postStyle.containerColor) >= 4.5
                )
                assertNotEquals(
                    "${theme.id.displayName} posting $hex container should differ from lecture",
                    lecStyle.containerColor,
                    postStyle.containerColor
                )
            }
        }
    }

    @Test
    fun twentyHueCircleFallbackColorsProduceDistinctContainersAndContrastInCitrusAndOcean() {
        val twentyColors = (0 until 20).map { idx ->
            val hue = idx * 18f
            val color = AppThemes.hslToColor(hue, 0.85f, 0.50f)
            String.format(
                "#%02X%02X%02X",
                (color.red * 255f).toInt().coerceIn(0, 255),
                (color.green * 255f).toInt().coerceIn(0, 255),
                (color.blue * 255f).toInt().coerceIn(0, 255)
            )
        }

        listOf(AppThemes.CitrusPop, AppThemes.OceanDusk).forEach { theme ->
            val containers = mutableListOf<Int>()
            twentyColors.forEachIndexed { idx, hex ->
                val ev = TimetableEvent(
                    id = "hue-$idx",
                    date = "2026-11-18",
                    startTime = "09:00",
                    endTime = "10:00",
                    subject = "Anatomy $idx",
                    color = hex
                )
                val style = theme.styleForEvent(ev)
                containers.add(style.containerColor.toArgb())
                val ratio = AppThemes.contrastRatio(style.titleColor, style.containerColor)
                assertTrue(
                    "${theme.id.displayName} hue fallback $hex contrast=$ratio < 4.5",
                    ratio >= 4.5
                )
            }
            assertEquals(
                "${theme.id.displayName} should produce 20 distinct fallback containers",
                20,
                containers.toSet().size
            )
        }
    }

    @Test
    fun oceanDuskContainsNoPureBlackColors() {
        val pureBlack = Color(0xFF000000)
        val ocean = AppThemes.OceanDusk

        val surfacesAndTokens = listOf(
            ocean.screenBg,
            ocean.surfaceBg,
            ocean.surfaceVariantBg,
            ocean.outlineColor,
            ocean.textPrimary,
            ocean.textSecondary,
            ocean.primaryBtnBg,
            ocean.primaryBtnFg,
            ocean.nowCardBg,
            ocean.nowCardTitleColor,
            ocean.navPillBg,
            ocean.navSelectedBg,
            ocean.navSelectedFg,
            ocean.fabBg,
            ocean.fabFg,
            ocean.navScrimBase,
            ocean.snackbarContainerColor,
            ocean.snackbarContentColor
        )
        surfacesAndTokens.forEach { color ->
            assertNotEquals("Ocean Dusk must not use pure black", pureBlack, color)
        }
        ocean.subjectPalette.forEach { pair ->
            assertNotEquals(pureBlack, pair.containerColor)
            assertNotEquals(pureBlack, pair.titleColor)
        }
        ocean.explicitColorPairs.values.forEach { pair ->
            assertNotEquals(pureBlack, pair.containerColor)
            assertNotEquals(pureBlack, pair.titleColor)
        }
    }

    @Test
    fun resolveActiveThemeSelectsExpectedVariantByAppearanceModeAndSavedPair() {
        assertEquals(
            AppThemeId.CITRUS_POP,
            AppThemes.resolveActiveTheme(
                appearanceMode = AppearanceMode.SYSTEM,
                lightThemeId = AppThemeId.CITRUS_POP,
                darkThemeId = AppThemeId.OCEAN_DUSK,
                isSystemDark = false
            ).id
        )
        assertEquals(
            AppThemeId.OCEAN_DUSK,
            AppThemes.resolveActiveTheme(
                appearanceMode = AppearanceMode.SYSTEM,
                lightThemeId = AppThemeId.CITRUS_POP,
                darkThemeId = AppThemeId.OCEAN_DUSK,
                isSystemDark = true
            ).id
        )
        assertEquals(
            AppThemeId.CLASSIC_LIGHT,
            AppThemes.resolveActiveTheme(
                appearanceMode = AppearanceMode.LIGHT,
                lightThemeId = AppThemeId.CLASSIC_LIGHT,
                darkThemeId = AppThemeId.OCEAN_DUSK,
                isSystemDark = true
            ).id
        )
        assertEquals(
            AppThemeId.CLASSIC_DARK,
            AppThemes.resolveActiveTheme(
                appearanceMode = AppearanceMode.DARK,
                lightThemeId = AppThemeId.CITRUS_POP,
                darkThemeId = AppThemeId.CLASSIC_DARK,
                isSystemDark = false
            ).id
        )
    }

    @Test
    fun themesScreenDisplaysAllFourThemesAndEmitsSelectionCallbacks() {
        var mode = AppearanceMode.SYSTEM
        var light = AppThemeId.CLASSIC_LIGHT
        var dark = AppThemeId.CLASSIC_DARK

        composeRule.setContent {
            val active = AppThemes.resolveActiveTheme(mode, light, dark, isSystemDark = false)
            ClassTrackTheme(themeSpec = active) {
                ThemesScreen(
                    appearanceMode = mode,
                    selectedLightTheme = light,
                    selectedDarkTheme = dark,
                    onSelectAppearanceMode = { mode = it },
                    onSelectLightTheme = { light = it },
                    onSelectDarkTheme = { dark = it },
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("themes_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Classic Light").assertIsDisplayed()
        composeRule.onNodeWithText("Citrus Pop").assertIsDisplayed()
        composeRule.onNodeWithText("Classic Dark").assertIsDisplayed()
        composeRule.onNodeWithText("Ocean Dusk").assertIsDisplayed()
        composeRule.onNodeWithTag("badge_in_use_classic_light", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("theme_card_citrus_pop").performClick()
        assertEquals(AppThemeId.CITRUS_POP, light)

        composeRule.onNodeWithTag("theme_card_ocean_dusk").performClick()
        assertEquals(AppThemeId.OCEAN_DUSK, dark)

        composeRule.onNodeWithTag("appearance_mode_dark").performClick()
        assertEquals(AppearanceMode.DARK, mode)
    }

    @Test
    fun savedEventColorsMapToExplicitPalettesAndNeutralFallbackAndVerifyBackgrounds() {
        val pathology = TimetableEvent(
            id = "e-path",
            date = "2026-11-18",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            color = "#EF6C00"
        )
        val pharmacology = TimetableEvent(
            id = "e-pharm",
            date = "2026-11-18",
            startTime = "10:00",
            endTime = "11:00",
            subject = "Pharmacology",
            color = "#1976D2"
        )
        val microbiology = TimetableEvent(
            id = "e-micro",
            date = "2026-11-18",
            startTime = "11:00",
            endTime = "12:00",
            subject = "Microbiology",
            color = "#EAB308"
        )
        val neutralGray = TimetableEvent(
            id = "e-gray",
            date = "2026-11-18",
            startTime = "12:00",
            endTime = "13:00",
            subject = "Seminar",
            color = "#8E8E93"
        )

        // Exact Citrus Pop pairs: Pathology, Pharmacology, Microbiology, and Neutral
        val citrusPath = AppThemes.CitrusPop.styleForEvent(pathology)
        assertEquals(Color(0xFFFFB070), citrusPath.containerColor)
        assertEquals(Color(0xFF4A2400), citrusPath.titleColor)

        val citrusPharm = AppThemes.CitrusPop.styleForEvent(pharmacology)
        assertEquals(Color(0xFF8FCBFF), citrusPharm.containerColor)
        assertEquals(Color(0xFF0A2E4D), citrusPharm.titleColor)

        val citrusMicro = AppThemes.CitrusPop.styleForEvent(microbiology)
        assertEquals(Color(0xFFFFE45C), citrusMicro.containerColor)
        assertEquals(Color(0xFF4A3A00), citrusMicro.titleColor)

        val citrusNeutral = AppThemes.CitrusPop.styleForEvent(neutralGray)
        assertEquals(Color(0xFFE6E6E0), citrusNeutral.containerColor)
        assertEquals(Color(0xFF3A3A36), citrusNeutral.titleColor)

        // Exact Ocean Dusk pairs: Pathology, Pharmacology, Microbiology, and Neutral
        val oceanPath = AppThemes.OceanDusk.styleForEvent(pathology)
        assertEquals(Color(0xFF5E3814), oceanPath.containerColor)
        assertEquals(Color(0xFFFFD3A8), oceanPath.titleColor)

        val oceanPharm = AppThemes.OceanDusk.styleForEvent(pharmacology)
        assertEquals(Color(0xFF14305A), oceanPharm.containerColor)
        assertEquals(Color(0xFFB8D8FF), oceanPharm.titleColor)

        val oceanMicro = AppThemes.OceanDusk.styleForEvent(microbiology)
        assertEquals(Color(0xFF3A3212), oceanMicro.containerColor)
        assertEquals(Color(0xFFFFE58A), oceanMicro.titleColor)

        val oceanNeutral = AppThemes.OceanDusk.styleForEvent(neutralGray)
        assertEquals(Color(0xFF232840), oceanNeutral.containerColor)
        assertEquals(Color(0xFFC9CEE6), oceanNeutral.titleColor)

        // Same events produce different colors in Classic Light vs Citrus Pop and Classic Dark vs Ocean Dusk
        listOf(pathology, pharmacology, microbiology).forEach { event ->
            val classicLightStyle = AppThemes.ClassicLight.styleForEvent(event)
            val citrusStyle = AppThemes.CitrusPop.styleForEvent(event)
            assertNotEquals(classicLightStyle.containerColor, citrusStyle.containerColor)

            val classicDarkStyle = AppThemes.ClassicDark.styleForEvent(event)
            val oceanStyle = AppThemes.OceanDusk.styleForEvent(event)
            assertNotEquals(classicDarkStyle.containerColor, oceanStyle.containerColor)
        }

        // Verify background & hero card fill requirements across all 4 themes
        assertEquals(Color(0xFFF4F5F7), AppThemes.ClassicLight.screenBg)
        assertEquals(Color(0xFFFFFFFF), AppThemes.ClassicLight.surfaceBg)
        assertEquals(Color(0xFFF7F7F2), AppThemes.CitrusPop.screenBg)
        assertEquals(Color(0xFFFFFFFF), AppThemes.CitrusPop.surfaceBg)
        assertEquals(Color(0xFF111111), AppThemes.CitrusPop.nowCardBg)
        assertEquals(Color(0xFF0F0F11), AppThemes.ClassicDark.screenBg)
        assertEquals(Color(0xFF0D1224), AppThemes.OceanDusk.screenBg)
        assertEquals(Color(0xFFFF7A6B), AppThemes.OceanDusk.nowCardBg)
    }

    @Test
    fun sameEventRendersDifferentCardBackgroundThroughRealThemeSelectionPath() {
        val sampleEvent = TimetableEvent(
            id = "render-path",
            date = "2026-11-18",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            eventType = EventType.LECTURE,
            color = "#EF6C00"
        )

        var appearanceMode by mutableStateOf(AppearanceMode.LIGHT)
        var lightThemeId by mutableStateOf(AppThemeId.CLASSIC_LIGHT)
        var darkThemeId by mutableStateOf(AppThemeId.CLASSIC_DARK)
        var isSystemDark by mutableStateOf(false)
        var hostView: View? = null

        composeRule.setContent {
            hostView = LocalView.current
            val resolved = AppThemes.resolveActiveTheme(
                appearanceMode = appearanceMode,
                lightThemeId = lightThemeId,
                darkThemeId = darkThemeId,
                isSystemDark = isSystemDark
            )
            ClassTrackTheme(themeSpec = resolved) {
                EventCard(
                    event = sampleEvent,
                    hasConflict = false,
                    onClick = {}
                )
            }
        }

        composeRule.waitForIdle()
        val classicLightPixel = sampleCardInteriorPixel("event_card_render-path", hostView)
        assertEquals(
            AppThemes.ClassicLight.styleForEvent(sampleEvent).containerColor,
            classicLightPixel
        )

        lightThemeId = AppThemeId.CITRUS_POP
        composeRule.waitForIdle()
        val citrusPixel = sampleCardInteriorPixel("event_card_render-path", hostView)
        assertEquals(
            AppThemes.CitrusPop.styleForEvent(sampleEvent).containerColor,
            citrusPixel
        )
        assertNotEquals(
            "Classic Light and Citrus Pop must render distinct card backgrounds",
            classicLightPixel,
            citrusPixel
        )

        appearanceMode = AppearanceMode.DARK
        darkThemeId = AppThemeId.CLASSIC_DARK
        isSystemDark = true
        composeRule.waitForIdle()
        val classicDarkPixel = sampleCardInteriorPixel("event_card_render-path", hostView)
        assertEquals(
            AppThemes.ClassicDark.styleForEvent(sampleEvent).containerColor,
            classicDarkPixel
        )

        darkThemeId = AppThemeId.OCEAN_DUSK
        composeRule.waitForIdle()
        val oceanPixel = sampleCardInteriorPixel("event_card_render-path", hostView)
        assertEquals(
            AppThemes.OceanDusk.styleForEvent(sampleEvent).containerColor,
            oceanPixel
        )
        assertNotEquals(
            "Classic Dark and Ocean Dusk must render distinct card backgrounds",
            classicDarkPixel,
            oceanPixel
        )
    }

    private fun sampleCardInteriorPixel(testTag: String, hostView: View?): Color {
        val view = requireNotNull(hostView) { "Host Compose view was not attached" }
        val nodeBounds = composeRule.onNodeWithTag(testTag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        val width = view.width.coerceAtLeast(1)
        val height = view.height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        composeRule.runOnUiThread {
            view.draw(Canvas(bitmap))
        }
        val sampleX = (nodeBounds.left + nodeBounds.width * 0.85f).toInt().coerceIn(0, width - 1)
        val sampleY = (nodeBounds.top + nodeBounds.height * 0.5f).toInt().coerceIn(0, height - 1)
        return Color(bitmap.getPixel(sampleX, sampleY))
    }

    @Test
    fun postingCardSharesHueFamilyWithLectureAndShowsPillExceptOnWeekGrid() {
        val obgLecture = TimetableEvent(
            id = "obg-lec",
            date = "2026-11-18",
            startTime = "12:00",
            endTime = "13:00",
            subject = "Obstetrics & Gynaecology",
            eventType = EventType.LECTURE,
            color = "#E64A19"
        )
        val obgPosting = TimetableEvent(
            id = "obg-post",
            date = "2026-11-18",
            startTime = "09:15",
            endTime = "11:45",
            subject = "OBG-1 Posting",
            eventType = EventType.PRACTICAL,
            color = "#E64A19",
            seriesId = "posting|obg1"
        )

        // All 4 themes: deeper container != lecture container, unchanged text color, same hue family
        allThemes.forEach { theme ->
            val lecStyle = theme.styleForEvent(obgLecture)
            val postStyle = theme.styleForEvent(obgPosting)
            assertNotEquals(
                "${theme.id.displayName} posting container must differ from lecture container",
                lecStyle.containerColor,
                postStyle.containerColor
            )
            assertEquals(
                "${theme.id.displayName} posting text color must match lecture text color",
                lecStyle.titleColor,
                postStyle.titleColor
            )
            val lecHue = AppThemes.rgbToHsl(lecStyle.containerColor)[0]
            val postHue = AppThemes.rgbToHsl(postStyle.containerColor)[0]
            assertTrue(
                "${theme.id.displayName} posting hue ($postHue) should remain in lecture hue family ($lecHue)",
                circularHueDist(lecHue, postHue) <= 25f
            )
        }

        val slotRow = TimeSlotRow(startTime = "09:15", endTime = "11:45")
        val weekModel = WeekGridCalculator.buildWeekGridModel(
            selectedDate = LocalDate.of(2026, 11, 18),
            allEvents = listOf(obgPosting),
            holidays = emptyList<AcademicHoliday>()
        )

        var surfaceStage by mutableIntStateOf(1)
        composeRule.setContent {
            val themeSpec = if (surfaceStage == 2) AppThemes.OceanDusk else AppThemes.CitrusPop
            ClassTrackTheme(themeSpec = themeSpec) {
                when (surfaceStage) {
                    1 -> EventCard(event = obgPosting, hasConflict = false, onClick = {})
                    2 -> ClassDetailSheet(
                        event = obgPosting,
                        assignments = emptyList(),
                        onDismiss = {},
                        onEditClick = {},
                        onAddAssignment = {},
                        onToggleAssignment = {},
                        onDeleteAssignment = {}
                    )
                    3 -> SlotOverflowSheet(
                        date = LocalDate.of(2026, 11, 18),
                        slot = slotRow,
                        events = listOf(obgPosting),
                        onSelectEvent = {},
                        onDismiss = {}
                    )
                    4 -> WeekListView(
                        model = weekModel,
                        today = LocalDate.of(2026, 11, 18),
                        onDayHeaderClick = {},
                        onClassClick = {}
                    )
                    5 -> WeekSlotGrid(
                        model = weekModel,
                        today = LocalDate.of(2026, 11, 18),
                        onDayHeaderClick = {},
                        onClassClick = {},
                        onOverflowCellClick = { _, _, _ -> }
                    )
                    else -> MonthCalendarView(
                        selectedDate = LocalDate.of(2026, 11, 18),
                        allEvents = listOf(obgPosting),
                        holidays = emptyList(),
                        showCancelledEvents = true,
                        selectedEventTypeFilter = null,
                        searchQuery = "",
                        onSearchQueryChange = {},
                        onSelectEventTypeFilter = {},
                        onSelectDate = {},
                        onPreviousMonth = {},
                        onNextMonth = {},
                        onGoToToday = {},
                        onSwitchViewMode = { _: CalendarViewMode -> },
                        onClassClick = {},
                        onOpenSettings = {},
                        pendingAssignmentCounts = emptyMap()
                    )
                }
            }
        }

        // 1. Day EventCard shows "Posting" pill
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("event_posting_badge_obg-post", useUnmergedTree = true).assertIsDisplayed()

        // 2. ClassDetailSheet shows "Posting" pill
        surfaceStage = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_posting_badge", useUnmergedTree = true).assertIsDisplayed()

        // 3. SlotOverflowSheet shows "Posting" pill
        surfaceStage = 3
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("slot_overflow_posting_badge_obg-post", useUnmergedTree = true).assertIsDisplayed()

        // 4. WeekListView shows "Posting" pill
        surfaceStage = 4
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("week_list_posting_badge_obg-post", useUnmergedTree = true).assertIsDisplayed()

        // 5. WeekSlotGrid omits "Posting" tag
        surfaceStage = 5
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("week_cell_2026-11-18_09:15").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithText("Posting", useUnmergedTree = true).fetchSemanticsNodes().size)

        // 6. MonthCalendarView day panel card shows "Posting" pill
        surfaceStage = 6
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("event_posting_badge_obg-post", useUnmergedTree = true).assertIsDisplayed()
    }
}

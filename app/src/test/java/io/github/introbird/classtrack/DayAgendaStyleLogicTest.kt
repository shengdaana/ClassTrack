package io.github.introbird.classtrack

import androidx.compose.ui.graphics.compositeOver
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.ui.common.SubjectVisualHelper
import io.github.introbird.classtrack.ui.theme.AgendaStyle
import io.github.introbird.classtrack.ui.theme.AgendaStylePreference
import io.github.introbird.classtrack.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayAgendaStyleLogicTest {

    private val allThemes = listOf(
        AppThemes.ClassicLight,
        AppThemes.ClassicDark,
        AppThemes.CitrusPop,
        AppThemes.OceanDusk
    )

    private val fourteenKnownHexes = listOf(
        "#EAB308",
        "#1976D2",
        "#EF6C00",
        "#7B1FA2",
        "#00897B",
        "#2E7D32",
        "#00ACC1",
        "#E64A19",
        "#C2185B",
        "#AD1457",
        "#5C6BC0",
        "#26A69A",
        "#D32F2F",
        "#D81B60"
    )

    @Test
    fun agendaStyleMigrationMapsLegacySwitchAndFreshInstallsCorrectly() {
        assertEquals(
            AgendaStyle.ICON_TIMELINE,
            AgendaStylePreference.resolveMigratedStyle(
                hasAgendaStyle = false,
                storedAgendaStyleRaw = null,
                hasLegacyShowIcons = false,
                legacyShowIcons = false
            )
        )
        assertEquals(
            AgendaStyle.ACCENT_BAR,
            AgendaStylePreference.resolveMigratedStyle(
                hasAgendaStyle = false,
                storedAgendaStyleRaw = null,
                hasLegacyShowIcons = true,
                legacyShowIcons = false
            )
        )
        assertEquals(
            AgendaStyle.ICON_TIMELINE,
            AgendaStylePreference.resolveMigratedStyle(
                hasAgendaStyle = false,
                storedAgendaStyleRaw = null,
                hasLegacyShowIcons = true,
                legacyShowIcons = true
            )
        )
        assertEquals(
            AgendaStyle.ACCENT_BAR,
            AgendaStylePreference.resolveMigratedStyle(
                hasAgendaStyle = true,
                storedAgendaStyleRaw = "accent_bar",
                hasLegacyShowIcons = true,
                legacyShowIcons = true
            )
        )
        assertEquals(
            AgendaStyle.ACCENT_BAR,
            AgendaStylePreference.resolveMigratedStyle(
                hasAgendaStyle = true,
                storedAgendaStyleRaw = "invalid_value",
                hasLegacyShowIcons = true,
                legacyShowIcons = false
            )
        )
        assertEquals(AgendaStyle.ICON_TIMELINE, AgendaStyle.fromPrefValue("  ICON_TIMELINE "))
        assertEquals(AgendaStyle.ACCENT_BAR, AgendaStyle.fromPrefValue("accent_bar"))
        assertNull(AgendaStyle.fromPrefValue("unknown"))
    }

    @Test
    fun unmatchedSubjectsReturnNullIconAndProvideUppercaseInitialFallback() {
        assertNotNull(SubjectVisualHelper.iconOrNullForSubject("Anatomy"))
        assertNotNull(SubjectVisualHelper.iconOrNullForSubject("Pharmacology"))
        assertNotNull(SubjectVisualHelper.iconOrNullForSubject("Obstetrics & Gynaecology"))
        assertNotNull(SubjectVisualHelper.iconOrNullForSubject("Computer Science"))
        assertNotNull(SubjectVisualHelper.iconOrNullForSubject("Annual Fest", topic = "Music Night"))

        assertNull(SubjectVisualHelper.iconOrNullForSubject("Zymology"))
        assertNull(SubjectVisualHelper.iconOrNullForSubject("General Elective"))
        assertNull(SubjectVisualHelper.iconOrNullForSubject("Endocrinology"))

        assertEquals("Z", SubjectVisualHelper.fallbackInitialForSubject("zymology"))
        assertEquals("G", SubjectVisualHelper.fallbackInitialForSubject("General Elective"))
        assertEquals("E", SubjectVisualHelper.fallbackInitialForSubject("Endocrinology"))
        assertEquals("E", SubjectVisualHelper.fallbackInitialForSubject("  (Elective)"))
        assertEquals("?", SubjectVisualHelper.fallbackInitialForSubject("   "))
    }

    @Test
    fun compactTimeRangeFormats12HourAnd24HourConsistently() {
        assertEquals("8:00 – 9:00 AM", TimeFormatHelper.formatCompactTimeRange("08:00", "09:00", use24Hour = false))
        assertEquals("11:30 AM – 1:00 PM", TimeFormatHelper.formatCompactTimeRange("11:30", "13:00", use24Hour = false))
        assertEquals("11:00 AM", TimeFormatHelper.formatCompactTimeRange("11:00", "", use24Hour = false))
        assertEquals("08:00 – 09:00", TimeFormatHelper.formatCompactTimeRange("08:00", "09:00", use24Hour = true))
        assertEquals("11:00", TimeFormatHelper.formatCompactTimeRange("11:00", "", use24Hour = true))
    }

    @Test
    fun agendaCircleIconsAndTypePillsMeetContrastAcrossAllFourThemes() {
        val sampleSubjects = listOf(
            "Anatomy",
            "Microbiology",
            "Pharmacology",
            "Obstetrics & Gynaecology",
            "OBG-1 Posting",
            "Zymology",
            "Biophysics"
        )
        allThemes.forEach { theme ->
            val cancelledCircle = theme.cancelledCircleColors()
            val cancelledRatio = AppThemes.contrastRatio(cancelledCircle.foregroundColor, cancelledCircle.backgroundColor)
            assertTrue(
                "${theme.id.displayName} cancelled circle contrast was $cancelledRatio",
                cancelledRatio >= 4.5
            )

            sampleSubjects.forEach { subject ->
                EventType.entries.forEach { type ->
                    (fourteenKnownHexes + listOf(null)).forEach { customHex ->
                        val event = TimetableEvent(
                            id = "contrast-$subject-$type-$customHex",
                            date = "2026-11-18",
                            startTime = "09:00",
                            endTime = "10:00",
                            subject = subject,
                            eventType = type,
                            color = customHex
                        )
                        val circle = theme.agendaCircleColorsFor(event)
                        val circleRatio = AppThemes.contrastRatio(circle.foregroundColor, circle.backgroundColor)
                        assertTrue(
                            "${theme.id.displayName} $subject/$type/$customHex circle contrast=$circleRatio",
                            circleRatio >= 4.5
                        )

                        val style = theme.styleForEvent(event)
                        val (timelinePillBg, timelinePillFg) = theme.agendaTypePillColors(style, AgendaStyle.ICON_TIMELINE)
                        val compositedTimelineBg = timelinePillBg.compositeOver(style.containerColor)
                        val timelinePillRatio = AppThemes.contrastRatio(timelinePillFg, compositedTimelineBg)
                        assertTrue(
                            "${theme.id.displayName} $subject/$type/$customHex timeline pill contrast=$timelinePillRatio",
                            timelinePillRatio >= 4.5
                        )

                        val (accentPillBg, accentPillFg) = theme.agendaTypePillColors(style, AgendaStyle.ACCENT_BAR)
                        val compositedAccentBg = accentPillBg.compositeOver(theme.surfaceContainerColor)
                        val accentPillRatio = AppThemes.contrastRatio(accentPillFg, compositedAccentBg)
                        assertTrue(
                            "${theme.id.displayName} $subject/$type/$customHex accent pill contrast=$accentPillRatio",
                            accentPillRatio >= 4.5
                        )
                    }
                }
            }
        }
    }
}

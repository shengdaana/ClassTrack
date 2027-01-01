package io.github.introbird.classtrack

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.ui.common.examBadgeLabel
import io.github.introbird.classtrack.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentCardContrastTest {

    private val allThemes = listOf(
        AppThemes.ClassicLight,
        AppThemes.ClassicDark,
        AppThemes.CitrusPop,
        AppThemes.OceanDusk
    )

    private val knownSubjects = listOf(
        "Microbiology",
        "Pharmacology",
        "Pathology",
        "Forensic Medicine",
        "General Medicine",
        "Community Medicine",
        "General Surgery",
        "Obstetrics & Gynaecology",
        "AETCOM",
        "Paediatrics",
        "ENT",
        "Ophthalmology"
    )

    private val customAndEdgeHexes = listOf(
        "#FFEB3B",
        "#1976D2",
        "#000000",
        "#FFFFFF",
        "#FF6D00",
        "#8E24AA",
        "#8E8E93",
        "#EAB308",
        "#2E7D32",
        "#D32F2F"
    )

    @Test
    fun allFourThemes_defineNeutralCircularBadgeWithDistinctAccessibleUrgencyText() {
        allThemes.forEach { theme ->
            val safe = theme.assessmentBadgeColors(AssessmentUrgency.SAFE)
            val soon = theme.assessmentBadgeColors(AssessmentUrgency.SOON)
            val urgent = theme.assessmentBadgeColors(AssessmentUrgency.URGENT)
            val past = theme.assessmentBadgeColors(AssessmentUrgency.PAST)

            // Neutral badge background stays constant across urgency levels (never urgency-filled).
            assertEquals(safe.backgroundColor, soon.backgroundColor)
            assertEquals(safe.backgroundColor, urgent.backgroundColor)
            assertEquals(safe.backgroundColor, past.backgroundColor)
            if (theme.isDark) {
                assertTrue(
                    "${theme.id.displayName} dark badge bg must be near-black",
                    safe.backgroundColor.luminance() < 0.02f
                )
            } else {
                assertEquals(Color(0xFFFFFFFF), safe.backgroundColor)
            }

            // Urgency color lives on the badge text and differs between SAFE / SOON / URGENT / PAST.
            assertNotEquals(
                "${theme.id.displayName} SAFE and SOON urgency text colors must differ",
                safe.foregroundColor,
                soon.foregroundColor
            )
            assertNotEquals(
                "${theme.id.displayName} SOON and URGENT urgency text colors must differ",
                soon.foregroundColor,
                urgent.foregroundColor
            )
            assertNotEquals(
                "${theme.id.displayName} SAFE and URGENT urgency text colors must differ",
                safe.foregroundColor,
                urgent.foregroundColor
            )
            assertNotEquals(
                "${theme.id.displayName} PAST and URGENT urgency text colors must differ",
                past.foregroundColor,
                urgent.foregroundColor
            )

            listOf(
                AssessmentUrgency.SAFE to safe,
                AssessmentUrgency.SOON to soon,
                AssessmentUrgency.URGENT to urgent,
                AssessmentUrgency.PAST to past
            ).forEach { (urgency, colors) ->
                val badgeTextContrast = AppThemes.contrastRatio(colors.foregroundColor, colors.backgroundColor)
                assertTrue(
                    "${theme.id.displayName} $urgency badge text contrast was $badgeTextContrast (< 4.5)",
                    badgeTextContrast >= 4.5
                )
            }
        }

        val pureBlack = Color(0xFF000000)
        AssessmentUrgency.entries.forEach { urgency ->
            val oceanBadge = AppThemes.OceanDusk.assessmentBadgeColors(urgency)
            assertNotEquals(pureBlack, oceanBadge.backgroundColor)
            assertNotEquals(pureBlack, oceanBadge.foregroundColor)
            assertNotEquals(pureBlack, oceanBadge.borderColor)
        }
    }

    @Test
    fun examBadgeLabel_prefersExamKindThenTagThenDefaultExam() {
        val base = TimetableEvent(
            id = "e1",
            date = "2026-12-30",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pathology",
            eventType = EventType.EXAM
        )
        assertEquals("FA", base.copy(examKind = "FA", tag = "MCQ").examBadgeLabel())
        assertEquals("MCQ", base.copy(examKind = null, tag = "MCQ").examBadgeLabel())
        assertEquals("MCQ", base.copy(examKind = "  ", tag = "MCQ").examBadgeLabel())
        assertEquals("Exam", base.copy(examKind = null, tag = null).examBadgeLabel())
    }

    @Test
    fun darkThemes_blendSubjectColorAt18PercentOverThemeSurfaceAndLightThemesUseSoftTint() {
        val sample = TimetableEvent(
            id = "tint-check",
            date = "2026-12-30",
            startTime = "09:00",
            endTime = "10:00",
            subject = "Pharmacology",
            eventType = EventType.EXAM,
            color = "#1976D2"
        )

        listOf(AppThemes.ClassicDark, AppThemes.OceanDusk).forEach { darkTheme ->
            val style = darkTheme.assessmentCardStyleFor(sample)
            val expectedBg = lerp(darkTheme.surfaceBg, style.baseColor, 0.18f)
            assertEquals(
                "${darkTheme.id.displayName} assessment card background must be 18% subject over surfaceBg",
                expectedBg,
                style.containerColor
            )
            assertTrue(
                "${darkTheme.id.displayName} assessment text must be lighter than card surface",
                style.titleColor.luminance() > style.containerColor.luminance()
            )
        }

        listOf(AppThemes.ClassicLight, AppThemes.CitrusPop).forEach { lightTheme ->
            val style = lightTheme.assessmentCardStyleFor(sample)
            assertTrue(
                "${lightTheme.id.displayName} assessment card must remain a soft light tint",
                style.containerColor.luminance() >= 0.60f
            )
            assertTrue(
                "${lightTheme.id.displayName} assessment text must be darker than light card",
                style.titleColor.luminance() < style.containerColor.luminance()
            )
        }
    }

    @Test
    fun allFourThemes_assessmentCardsAndBadgesMeetAllContrastRequirements() {
        val testEvents = buildList {
            knownSubjects.forEachIndexed { idx, subject ->
                add(
                    TimetableEvent(
                        id = "known-$idx",
                        date = "2026-12-30",
                        startTime = "09:00",
                        endTime = "10:00",
                        subject = subject,
                        eventType = EventType.EXAM
                    )
                )
            }
            listOf("Anatomy", "Physiology", "Biochemistry", "Chemistry", "").forEachIndexed { idx, subject ->
                add(
                    TimetableEvent(
                        id = "other-$idx",
                        date = "2026-12-30",
                        startTime = "09:00",
                        endTime = "10:00",
                        subject = subject,
                        eventType = EventType.EXAM
                    )
                )
            }
            AppThemes.CLASSIC_SUBJECT_BASES.forEachIndexed { idx, baseColor ->
                val argb = baseColor.toArgb()
                val hex = String.format("#%06X", 0xFFFFFF and argb)
                add(
                    TimetableEvent(
                        id = "classic-base-$idx",
                        date = "2026-12-30",
                        startTime = "09:00",
                        endTime = "10:00",
                        subject = "Subject $idx",
                        eventType = EventType.EXAM,
                        color = hex
                    )
                )
            }
            customAndEdgeHexes.forEachIndexed { idx, hex ->
                add(
                    TimetableEvent(
                        id = "hex-$idx",
                        date = "2026-12-30",
                        startTime = "09:00",
                        endTime = "10:00",
                        subject = "Custom $idx",
                        eventType = EventType.EXAM,
                        color = hex
                    )
                )
            }
        }

        allThemes.forEach { theme ->
            testEvents.forEach { event ->
                val cardStyle = theme.assessmentCardStyleFor(event)

                val primaryContrast = AppThemes.contrastRatio(cardStyle.titleColor, cardStyle.containerColor)
                assertTrue(
                    "${theme.id.displayName} [${event.id}/${event.subject}/${event.color}] " +
                        "primary text on card contrast=$primaryContrast (< 4.5)",
                    primaryContrast >= 4.5
                )

                val secondaryContrast = AppThemes.contrastRatio(cardStyle.secondaryTextColor, cardStyle.containerColor)
                assertTrue(
                    "${theme.id.displayName} [${event.id}/${event.subject}/${event.color}] " +
                        "secondary text on card contrast=$secondaryContrast (< 4.5)",
                    secondaryContrast >= 4.5
                )

                AssessmentUrgency.entries.forEach { urgency ->
                    val badge = theme.assessmentBadgeColors(urgency)

                    val badgeTextContrast = AppThemes.contrastRatio(badge.foregroundColor, badge.backgroundColor)
                    assertTrue(
                        "${theme.id.displayName} [$urgency] badge text on badge contrast=$badgeTextContrast (< 4.5)",
                        badgeTextContrast >= 4.5
                    )

                    val badgeBorderContrast = AppThemes.contrastRatio(badge.borderColor, cardStyle.containerColor)
                    val badgeFillContrast = AppThemes.contrastRatio(badge.backgroundColor, cardStyle.containerColor)
                    val effectiveBadgeVsCard = maxOf(badgeBorderContrast, badgeFillContrast)
                    assertTrue(
                        "${theme.id.displayName} [$urgency/${event.id}/${event.subject}/${event.color}] " +
                            "badge+border vs card contrast=$effectiveBadgeVsCard " +
                            "(border=$badgeBorderContrast, fill=$badgeFillContrast, < 3.0)",
                        effectiveBadgeVsCard >= 3.0
                    )
                }
            }
        }
    }
}

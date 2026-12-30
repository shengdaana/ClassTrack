package io.github.introbird.classtrack

import io.github.introbird.classtrack.ui.schedule.components.computeDayHeaderFitDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleHeaderFitLogicTest {

    // Typical button widths in dp at 1dp = 1px scale for deterministic pure-JVM checks
    private val expandedButtonsWidth = 264f // 5 * 48 + 4 * 6
    private val collapsedButtonsWidth = 156f // 3 * 48 + 2 * 6
    private val spacer = 8f
    private val safety = 2f

    private fun measuredTitleWidths(scale: Float): List<Pair<Float, Float>> {
        // Approximate Roboto Medium width for "Schedule" (~4.26px per sp at density 1.0)
        return listOf(27f, 24f, 22f, 20f, 18f).map { sp ->
            sp to (sp * 4.26f * scale)
        }
    }

    private fun fullDateWidth(scale: Float): Float = 134f * scale // "Tuesday, 29 December"

    @Test
    fun wideScreen_fitsAllFiveButtonsWithoutCollapseOrCompactDate() {
        // 540dp viewport -> inner width = 508dp -> available with 5 buttons = 236dp
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 508f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(1.0f),
            fullDateWidthPx = fullDateWidth(1.0f)
        )

        assertFalse(decision.collapseToOverflow)
        assertFalse(decision.stackButtonsBelow)
        assertFalse(decision.useCompactDate)
        assertEquals(27f, decision.titleFontSizeSp, 0.01f)
    }

    @Test
    fun width360NormalFont_collapsesButtonsButKeepsFullDateAndFullTitleSize() {
        // 360dp viewport -> inner width = 328dp -> collapsed available = 164dp
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 328f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(1.0f),
            fullDateWidthPx = fullDateWidth(1.0f)
        )

        assertTrue(decision.collapseToOverflow)
        assertFalse(decision.stackButtonsBelow)
        assertFalse(decision.useCompactDate)
        assertEquals(27f, decision.titleFontSizeSp, 0.01f)
    }

    @Test
    fun width320NormalFont_collapsesButtonsAndUsesCompactDateWhileKeepingTitle() {
        // 320dp viewport -> inner width = 288dp -> collapsed available = 124dp
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 288f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(1.0f),
            fullDateWidthPx = fullDateWidth(1.0f)
        )

        assertTrue(decision.collapseToOverflow)
        assertFalse(decision.stackButtonsBelow)
        assertTrue(decision.useCompactDate)
        assertEquals(27f, decision.titleFontSizeSp, 0.01f)
    }

    @Test
    fun width320ExtremeFontScale2x_stacksButtonsBelowSoFullTitleFitsWithoutTruncation() {
        // 320dp viewport at 2.0x font scale -> single row leaves 124dp, so buttons stack cleanly below full 288dp row
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 288f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(2.0f),
            fullDateWidthPx = fullDateWidth(2.0f)
        )

        assertTrue(decision.collapseToOverflow)
        assertTrue(decision.stackButtonsBelow)
        // Full date (~268dp) fits inside the stacked 288dp width; title fits at full 27sp
        assertFalse(decision.useCompactDate)
        assertEquals(27f, decision.titleFontSizeSp, 0.01f)
    }

    @Test
    fun width320UltraExtremeFontScale2_5x_stacksAndSwitchesToCompactDate() {
        // At 2.5x on 320dp, full date (~335dp) exceeds 288dp -> compact date wraps rather than truncates
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 288f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(2.5f),
            fullDateWidthPx = fullDateWidth(2.5f)
        )

        assertTrue(decision.collapseToOverflow)
        assertTrue(decision.stackButtonsBelow)
        assertTrue(decision.useCompactDate)
        assertTrue(decision.titleFontSizeSp * 4.26f * 2.5f + safety <= 288f)
    }

    @Test
    fun width360LargeFontScale1_5x_keepsSingleRowWithoutTruncatingTitle() {
        // 360dp viewport at 1.5x -> collapsed available = 164dp -> 24sp*1.5 = ~153dp <= 164dp
        val decision = computeDayHeaderFitDecision(
            innerWidthPx = 328f,
            expandedButtonsWidthPx = expandedButtonsWidth,
            collapsedButtonsWidthPx = collapsedButtonsWidth,
            columnSpacerPx = spacer,
            safetyPx = safety,
            titleWidthsByFontSp = measuredTitleWidths(1.5f),
            fullDateWidthPx = fullDateWidth(1.5f)
        )

        assertTrue(decision.collapseToOverflow)
        assertFalse(decision.stackButtonsBelow)
        assertTrue(decision.useCompactDate)
        assertTrue(decision.titleFontSizeSp in 20f..24f)
    }
}

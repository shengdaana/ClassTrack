package io.github.introbird.classtrack

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.ui.schedule.CalendarViewMode
import io.github.introbird.classtrack.ui.schedule.components.ScheduleHeader
import io.github.introbird.classtrack.ui.theme.ClassTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w600dp-h891dp")
class ScheduleDayHeaderLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDate = LocalDate.of(2026, 12, 29)
    private val fullSubtitle = testDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))
    private val compactSubtitle = testDate.format(DateTimeFormatter.ofPattern("EEE, d MMM"))

    private fun renderDayHeader(
        widthDp: Dp,
        fontScale: Float = 1.0f,
        hasUnreadTips: Boolean = true,
        onOpenTips: () -> Unit = {},
        onSelectFilter: (EventType?) -> Unit = {}
    ) {
        var searchQuery by mutableStateOf("")
        var filter by mutableStateOf<EventType?>(null)
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = fontScale)
            ) {
                ClassTrackTheme {
                    Box(modifier = Modifier.width(widthDp)) {
                        ScheduleHeader(
                            subtitle = fullSubtitle,
                            selectedDate = testDate,
                            currentViewMode = CalendarViewMode.DAY,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            selectedEventTypeFilter = filter,
                            onSelectEventTypeFilter = {
                                filter = it
                                onSelectFilter(it)
                            },
                            onSelectDate = {},
                            onSwitchViewMode = {},
                            onOpenSettings = {},
                            showTipsButton = true,
                            hasUnreadTips = hasUnreadTips,
                            onOpenTips = onOpenTips
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertNoVisualOverflow(tag: String) {
        val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val action = node.config[SemanticsActions.GetTextLayoutResult].action
        assertTrue("Expected GetTextLayoutResult action on $tag", action != null)
        action?.invoke(layouts)
        val layout = layouts.first()
        assertFalse(
            "Text node $tag overflowed/truncated visually: size=${layout.size}, " +
                "constraints=${layout.layoutInput.constraints}, fontSize=${layout.layoutInput.style.fontSize}, " +
                "fontScale=${layout.layoutInput.density.fontScale}, lineRight=${layout.getLineRight(0)}, " +
                "mpWidth=${layout.multiParagraph.width}, lineCount=${layout.lineCount}, " +
                "exceededMaxLines=${layout.multiParagraph.didExceedMaxLines}, ellipsized=${layout.isLineEllipsized(0)}, " +
                "didOverflowWidth=${layout.didOverflowWidth}, didOverflowHeight=${layout.didOverflowHeight}",
            layout.hasVisualOverflow
        )
    }

    @Test
    fun width320dp_showsFullTitleCompactDateAndOverflowMenuWithAllActions() {
        var tipsOpened = false
        var selectedFilter: EventType? = null

        renderDayHeader(
            widthDp = 320.dp,
            fontScale = 1.0f,
            hasUnreadTips = true,
            onOpenTips = { tipsOpened = true },
            onSelectFilter = { selectedFilter = it }
        )

        composeRule.onNodeWithTag("day_schedule_title")
            .assertIsDisplayed()
            .assertTextEquals("Schedule")
        assertNoVisualOverflow("day_schedule_title")

        composeRule.onNodeWithTag("day_selected_date_subtitle")
            .assertIsDisplayed()
            .assertTextEquals(compactSubtitle)
        assertNoVisualOverflow("day_selected_date_subtitle")

        composeRule.onNodeWithTag("button_calendar_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("button_more_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_more_unread_dot").assertIsDisplayed()

        // Open More menu -> Search, Filter, Tips in order
        composeRule.onNodeWithTag("button_more_menu").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("button_search_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("button_filter_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_tips").assertIsDisplayed()
        composeRule.onNodeWithTag("tips_menu_unread_dot", useUnmergedTree = true).assertIsDisplayed()

        val searchTop = composeRule.onNodeWithTag("button_search_toggle").getUnclippedBoundsInRoot().top
        val filterTop = composeRule.onNodeWithTag("button_filter_menu").getUnclippedBoundsInRoot().top
        val tipsTop = composeRule.onNodeWithTag("button_tips").getUnclippedBoundsInRoot().top
        assertTrue(searchTop < filterTop && filterTop < tipsTop)

        // Tap Search from menu -> opens exact same search input
        composeRule.onNodeWithTag("button_search_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_timetable_input").assertIsDisplayed()

        // Re-open More -> tap Filter -> closes More menu and opens Filter category list
        composeRule.onNodeWithTag("button_more_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_filter_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("All Categories").assertIsDisplayed()
        composeRule.onNodeWithText(EventType.LECTURE.name).performClick()
        composeRule.waitForIdle()
        assertEquals(EventType.LECTURE, selectedFilter)

        // Re-open More -> tap Tips -> invokes onOpenTips
        composeRule.onNodeWithTag("button_more_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_tips").performClick()
        composeRule.waitForIdle()
        assertTrue(tipsOpened)
    }

    @Test
    fun width360dp_showsFullTitleCalendarSettingsMoreAndMenuItems() {
        renderDayHeader(widthDp = 360.dp, fontScale = 1.0f, hasUnreadTips = false)

        composeRule.onNodeWithTag("day_schedule_title")
            .assertIsDisplayed()
            .assertTextEquals("Schedule")
        assertNoVisualOverflow("day_schedule_title")
        composeRule.onNodeWithTag("day_selected_date_subtitle").assertIsDisplayed()
        assertNoVisualOverflow("day_selected_date_subtitle")

        composeRule.onNodeWithTag("button_calendar_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("button_more_menu").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("button_more_unread_dot").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("button_more_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_search_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("button_filter_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_tips").assertIsDisplayed()
    }

    @Test
    fun largeFontScale_360dpAnd320dpNeverTruncateTitleAndWrapDateIfNeeded() {
        renderDayHeader(widthDp = 360.dp, fontScale = 1.6f, hasUnreadTips = true)

        composeRule.onNodeWithTag("day_schedule_title")
            .assertIsDisplayed()
            .assertTextEquals("Schedule")
        assertNoVisualOverflow("day_schedule_title")
        composeRule.onNodeWithTag("day_selected_date_subtitle")
            .assertIsDisplayed()
            .assertTextEquals(compactSubtitle)
        assertNoVisualOverflow("day_selected_date_subtitle")
        composeRule.onNodeWithTag("button_calendar_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("button_more_menu").assertIsDisplayed()

        composeRule.onNodeWithTag("button_more_menu").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("button_search_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("button_filter_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_tips").assertIsDisplayed()
    }

    @Test
    fun extremeFontScaleOn320dp_stacksSafelyWithoutTruncatingTitleOrDate() {
        renderDayHeader(widthDp = 320.dp, fontScale = 2.4f, hasUnreadTips = true)

        composeRule.onNodeWithTag("day_schedule_title")
            .assertIsDisplayed()
            .assertTextEquals("Schedule")
        assertNoVisualOverflow("day_schedule_title")
        composeRule.onNodeWithTag("day_selected_date_subtitle")
            .assertIsDisplayed()
            .assertTextEquals(compactSubtitle)
        assertNoVisualOverflow("day_selected_date_subtitle")
        composeRule.onNodeWithTag("button_calendar_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        composeRule.onNodeWithTag("button_more_menu").assertIsDisplayed()
    }

    @Test
    fun wideWidth540dp_preservesAllFiveButtonsWithoutOverflowMenu() {
        renderDayHeader(widthDp = 540.dp, fontScale = 1.0f, hasUnreadTips = true)

        composeRule.onNodeWithTag("day_schedule_title")
            .assertIsDisplayed()
            .assertTextEquals("Schedule")
        composeRule.onNodeWithTag("day_selected_date_subtitle")
            .assertIsDisplayed()
            .assertTextEquals(fullSubtitle)

        composeRule.onNodeWithTag("button_search_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("button_filter_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_calendar_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("button_tips").assertIsDisplayed()
        composeRule.onNodeWithTag("button_settings").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("button_more_menu").fetchSemanticsNodes().isEmpty())
    }
}

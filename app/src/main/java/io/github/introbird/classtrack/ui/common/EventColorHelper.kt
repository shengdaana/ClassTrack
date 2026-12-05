package io.github.introbird.classtrack.ui.common

import androidx.compose.ui.graphics.Color
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.ResolvedEventStyle
import io.github.introbird.classtrack.ui.theme.ResolvedNowCardStyle

data class EventColorStyle(
    val baseColor: Color,
    val containerColor: Color,
    val titleColor: Color,
    val secondaryTextColor: Color,
    val progressIndicatorColor: Color,
    val progressTrackColor: Color,
    val isPosting: Boolean = false
)

object EventColorHelper {

    val SUBJECT_PALETTE: List<Color>
        get() = AppThemes.CLASSIC_SUBJECT_BASES

    fun isPostingEvent(event: TimetableEvent): Boolean = AppThemes.isPostingEvent(event)

    fun getBaseColorForSubject(
        subject: String,
        theme: AppThemeSpec = AppThemes.ClassicLight
    ): Color = theme.subjectBaseColor(subject)

    fun getBaseColor(
        event: TimetableEvent,
        theme: AppThemeSpec = AppThemes.ClassicLight
    ): Color = theme.styleForEvent(event).baseColor

    fun getColorStyleForSubject(
        subject: String,
        theme: AppThemeSpec
    ): EventColorStyle = theme.styleForSubject(subject).toEventColorStyle()

    fun getColorStyleForSubject(
        subject: String,
        isDark: Boolean
    ): EventColorStyle {
        val theme = if (isDark) AppThemes.ClassicDark else AppThemes.ClassicLight
        return theme.styleForSubject(subject).toEventColorStyle()
    }

    fun getColorStyle(
        event: TimetableEvent,
        theme: AppThemeSpec,
        isNow: Boolean = false
    ): EventColorStyle = theme.styleForEvent(event, isNow).toEventColorStyle()

    fun getColorStyle(
        event: TimetableEvent,
        isDark: Boolean,
        isNow: Boolean = false
    ): EventColorStyle {
        val theme = if (isDark) AppThemes.ClassicDark else AppThemes.ClassicLight
        return theme.styleForEvent(event, isNow).toEventColorStyle()
    }

    fun getNowCardStyle(
        event: TimetableEvent,
        theme: AppThemeSpec
    ): ResolvedNowCardStyle = theme.nowCardStyleForEvent(event)

    fun accentForEventType(
        eventType: EventType,
        theme: AppThemeSpec = AppThemes.ClassicLight
    ): Color = theme.accentForEventType(eventType)

    private fun ResolvedEventStyle.toEventColorStyle(): EventColorStyle {
        return EventColorStyle(
            baseColor = baseColor,
            containerColor = containerColor,
            titleColor = titleColor,
            secondaryTextColor = secondaryTextColor,
            progressIndicatorColor = progressIndicatorColor,
            progressTrackColor = progressTrackColor,
            isPosting = isPosting
        )
    }
}

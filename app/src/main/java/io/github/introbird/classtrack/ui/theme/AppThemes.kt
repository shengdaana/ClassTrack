package io.github.introbird.classtrack.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import kotlin.math.abs

enum class AppThemeId(
    val prefValue: String,
    val displayName: String,
    val isDark: Boolean,
    val description: String
) {
    CLASSIC_LIGHT(
        prefValue = "classic_light",
        displayName = "Classic Light",
        isDark = false,
        description = "Soft cool canvas with crisp white cards"
    ),
    CLASSIC_DARK(
        prefValue = "classic_dark",
        displayName = "Classic Dark",
        isDark = true,
        description = "Calm obsidian dark with soft pastel tiles"
    ),
    CITRUS_POP(
        prefValue = "citrus_pop",
        displayName = "Citrus Pop",
        isDark = false,
        description = "Warm off-white with high-contrast black and lime"
    ),
    OCEAN_DUSK(
        prefValue = "ocean_dusk",
        displayName = "Ocean Dusk",
        isDark = true,
        description = "Deep indigo-slate surfaces with warm coral accents"
    );

    companion object {
        fun fromPrefValue(value: String?, defaultTheme: AppThemeId): AppThemeId {
            return entries.firstOrNull { it.prefValue == value } ?: defaultTheme
        }

        val lightThemes: List<AppThemeId>
            get() = listOf(CLASSIC_LIGHT, CITRUS_POP)

        val darkThemes: List<AppThemeId>
            get() = listOf(CLASSIC_DARK, OCEAN_DUSK)
    }
}

enum class AppearanceMode(
    val prefValue: String,
    val label: String
) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromPrefValue(value: String?): AppearanceMode {
            return entries.firstOrNull { it.prefValue == value } ?: SYSTEM
        }
    }
}

@Immutable
data class ThemeEventPair(
    val baseColor: Color,
    val containerColor: Color,
    val titleColor: Color,
    val hue: Float? = null
)

@Immutable
data class ResolvedEventStyle(
    val baseColor: Color,
    val containerColor: Color,
    val titleColor: Color,
    val secondaryTextColor: Color,
    val progressIndicatorColor: Color,
    val progressTrackColor: Color,
    val isPosting: Boolean = false
)

@Immutable
data class ResolvedNowCardStyle(
    val containerColor: Color,
    val badgeBg: Color,
    val badgeTextColor: Color,
    val titleColor: Color,
    val secondaryTextColor: Color,
    val progressColor: Color,
    val trackColor: Color
)

@Immutable
data class AgendaCircleColors(
    val backgroundColor: Color,
    val foregroundColor: Color
)

@Immutable
data class AssessmentUrgencyBadgeColors(
    val backgroundColor: Color,
    val foregroundColor: Color,
    val borderColor: Color = Color.Transparent
)

@Immutable
data class AppThemeSpec(
    val id: AppThemeId,
    val isDark: Boolean,
    val usesSubjectNowCardTint: Boolean,
    val screenBg: Color,
    val surfaceBg: Color,
    val surfaceVariantBg: Color,
    val outlineColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val primaryBtnBg: Color,
    val primaryBtnFg: Color,
    val selectedDayPillBg: Color,
    val selectedDayPillFg: Color,
    val todayRingColor: Color,
    val dayDotColor: Color,
    val linkAccentColor: Color,
    val nowCardBg: Color,
    val nowCardTitleColor: Color,
    val nowCardSecondaryColor: Color,
    val nowCardBadgeBg: Color,
    val nowCardBadgeTextColor: Color,
    val nowCardProgressColor: Color,
    val nowCardTrackColor: Color,
    val navPillBg: Color,
    val navSelectedBg: Color,
    val navSelectedFg: Color,
    val navUnselectedFg: Color,
    val fabBg: Color,
    val fabFg: Color,
    val navScrimBase: Color,
    val lectureAccent: Color,
    val practicalAccent: Color,
    val seminarAccent: Color,
    val examAccent: Color,
    val holidayAccent: Color,
    val personalAccent: Color,
    val onCategoryAccent: Color,
    val switchCheckedThumb: Color,
    val switchCheckedTrack: Color,
    val switchUncheckedThumb: Color,
    val switchUncheckedTrack: Color,
    val checkboxCheckedBg: Color,
    val checkboxCheckmarkColor: Color,
    val snackbarContainerColor: Color,
    val snackbarContentColor: Color,
    val snackbarActionColor: Color,
    val errorColor: Color,
    val onErrorColor: Color,
    val errorContainerColor: Color,
    val onErrorContainerColor: Color,
    val overdueBg: Color,
    val overdueFg: Color,
    val dueSoonBg: Color,
    val dueSoonFg: Color,
    val urgencySafeBg: Color = dueSoonBg,
    val urgencySafeFg: Color = dueSoonFg,
    val urgencySoonBg: Color = dueSoonBg,
    val urgencySoonFg: Color = dueSoonFg,
    val urgencyUrgentBg: Color = overdueBg,
    val urgencyUrgentFg: Color = overdueFg,
    val assessmentBadgeSafeBg: Color,
    val assessmentBadgeSafeFg: Color,
    val assessmentBadgeSoonBg: Color,
    val assessmentBadgeSoonFg: Color,
    val assessmentBadgeUrgentBg: Color,
    val assessmentBadgeUrgentFg: Color,
    val assessmentBadgePastBg: Color,
    val assessmentBadgePastFg: Color,
    val assessmentBadgeBorder: Color,
    val subjectPalette: List<ThemeEventPair>,
    val faPalette: List<ThemeEventPair> = subjectPalette,
    val explicitColorPairs: Map<Int, ThemeEventPair> = emptyMap(),
    val neutralPair: ThemeEventPair,
    val examPair: ThemeEventPair?,
    val holidayPair: ThemeEventPair?,
    val personalPair: ThemeEventPair?,
    val secondaryBlendTarget: Color,
    val darkTextFallback: Color,
    val lightTextTarget: Color,
    val customContainerBlend: Float,
    val usesExplicitOrGeneratedPairs: Boolean,
    val materialColorScheme: ColorScheme
) {

    fun accentForEventType(eventType: EventType): Color = when (eventType) {
        EventType.LECTURE -> lectureAccent
        EventType.PRACTICAL -> practicalAccent
        EventType.SEMINAR -> seminarAccent
        EventType.EXAM -> examAccent
        EventType.HOLIDAY -> holidayAccent
        EventType.PERSONAL -> personalAccent
    }

    fun swatchBaseColor(index: Int): Color {
        val classicBase = AppThemes.CLASSIC_SUBJECT_BASES.getOrElse(index) { lectureAccent }
        return if (usesExplicitOrGeneratedPairs) {
            resolveThemePair(classicBase).baseColor
        } else {
            classicBase
        }
    }

    fun subjectBaseColor(subject: String): Color {
        return styleForSubject(subject).baseColor
    }

    fun styleForSubject(subject: String): ResolvedEventStyle {
        val clean = subject.trim().lowercase()
        val isPosting = AppThemes.isPostingSubject(subject)
        val knownBase = AppThemes.knownBaseColorForSubject(subject)
        if (knownBase != null) {
            return if (usesExplicitOrGeneratedPairs) {
                buildStyleFromPair(resolveThemePair(knownBase), isNow = false, isPosting = isPosting)
            } else {
                buildStyleFromCustomBase(knownBase, isNow = false, isPosting = isPosting)
            }
        }
        return if (usesExplicitOrGeneratedPairs) {
            val hue = (abs(clean.hashCode()) % 360).toFloat()
            val syntheticBase = AppThemes.hslToColor(hue, 0.80f, 0.48f)
            buildStyleFromPair(resolveThemePair(syntheticBase), isNow = false, isPosting = isPosting)
        } else {
            val idx = abs(clean.hashCode()) % subjectPalette.size
            buildStyleFromPair(subjectPalette[idx], isNow = false, isPosting = isPosting)
        }
    }

    fun styleForEvent(event: TimetableEvent, isNow: Boolean = false): ResolvedEventStyle {
        val isPosting = AppThemes.isPostingEvent(event)
        val hex = event.color?.trim()
        if (!hex.isNullOrBlank() && hex.matches(Regex("^#[0-9a-fA-F]{6}$"))) {
            val parsed = parseHexColorOrNull(hex)
            if (parsed != null) {
                return if (usesExplicitOrGeneratedPairs) {
                    buildStyleFromPair(resolveThemePair(parsed), isNow, isPosting)
                } else {
                    buildStyleFromCustomBase(parsed, isNow, isPosting)
                }
            }
        }
        return when (event.eventType) {
            EventType.EXAM -> {
                val cleanSubject = event.subject.trim()
                if (cleanSubject.isNotEmpty() && faPalette.isNotEmpty()) {
                    val idx = AppThemes.stableSubjectPaletteIndex(cleanSubject, faPalette.size)
                    buildStyleFromPair(faPalette[idx], isNow, isPosting)
                } else if (usesExplicitOrGeneratedPairs) {
                    buildStyleFromPair(resolveThemePair(AppThemes.BASE_HEX_EXAM), isNow, isPosting)
                } else {
                    buildStyleFromCustomBase(examAccent, isNow, isPosting)
                }
            }
            EventType.HOLIDAY -> {
                if (usesExplicitOrGeneratedPairs) {
                    buildStyleFromPair(resolveThemePair(AppThemes.BASE_HEX_HOLIDAY), isNow, isPosting)
                } else {
                    buildStyleFromCustomBase(holidayAccent, isNow, isPosting)
                }
            }
            EventType.PERSONAL -> {
                if (usesExplicitOrGeneratedPairs) {
                    buildStyleFromPair(resolveThemePair(AppThemes.BASE_HEX_PERSONAL), isNow, isPosting)
                } else {
                    buildStyleFromCustomBase(personalAccent, isNow, isPosting)
                }
            }
            EventType.LECTURE,
            EventType.PRACTICAL,
            EventType.SEMINAR -> {
                val knownBase = AppThemes.knownBaseColorForSubject(event.subject)
                if (knownBase != null) {
                    if (usesExplicitOrGeneratedPairs) {
                        buildStyleFromPair(resolveThemePair(knownBase), isNow, isPosting)
                    } else {
                        buildStyleFromCustomBase(knownBase, isNow, isPosting)
                    }
                } else {
                    val clean = event.subject.trim().lowercase()
                    if (usesExplicitOrGeneratedPairs) {
                        val hue = (abs(clean.hashCode()) % 360).toFloat()
                        val syntheticBase = AppThemes.hslToColor(hue, 0.80f, 0.48f)
                        buildStyleFromPair(resolveThemePair(syntheticBase), isNow, isPosting)
                    } else {
                        val idx = abs(clean.hashCode()) % subjectPalette.size
                        buildStyleFromPair(subjectPalette[idx], isNow, isPosting)
                    }
                }
            }
        }
    }

    fun assessmentBadgeColors(urgency: AssessmentUrgency?): AssessmentUrgencyBadgeColors {
        return when (urgency) {
            AssessmentUrgency.SAFE -> AssessmentUrgencyBadgeColors(assessmentBadgeSafeBg, assessmentBadgeSafeFg, assessmentBadgeBorder)
            AssessmentUrgency.SOON -> AssessmentUrgencyBadgeColors(assessmentBadgeSoonBg, assessmentBadgeSoonFg, assessmentBadgeBorder)
            AssessmentUrgency.URGENT -> AssessmentUrgencyBadgeColors(assessmentBadgeUrgentBg, assessmentBadgeUrgentFg, assessmentBadgeBorder)
            AssessmentUrgency.PAST, null -> AssessmentUrgencyBadgeColors(assessmentBadgePastBg, assessmentBadgePastFg, assessmentBadgeBorder)
        }
    }

    fun assessmentCardStyleFor(event: TimetableEvent): ResolvedEventStyle {
        val isPosting = AppThemes.isPostingEvent(event)
        val hex = event.color?.trim()
        val parsedHex = if (!hex.isNullOrBlank() && hex.matches(Regex("^#[0-9a-fA-F]{6}$"))) {
            parseHexColorOrNull(hex)
        } else {
            null
        }
        val subjectBase = parsedHex
            ?: AppThemes.knownBaseColorForSubject(event.subject)
            ?: event.subject.trim().takeIf { it.isNotEmpty() }?.let { cleanSubject ->
                val idx = AppThemes.stableSubjectPaletteIndex(
                    cleanSubject,
                    AppThemes.CLASSIC_SUBJECT_BASES.size
                )
                AppThemes.CLASSIC_SUBJECT_BASES[idx]
            }
            ?: examAccent

        val cardBg = if (isDark) {
            lerp(surfaceBg, subjectBase, 0.18f)
        } else {
            val lightTintFactor = if (id == AppThemeId.CITRUS_POP) 0.18f else 0.16f
            lerp(surfaceBg, subjectBase, lightTintFactor)
        }

        val title = if (isDark) {
            AppThemes.accessibleLightShade(
                base = subjectBase,
                background = cardBg,
                lightTarget = lightTextTarget,
                startFactor = 0.62f
            )
        } else {
            AppThemes.accessibleDarkShade(
                base = subjectBase,
                background = cardBg,
                darkTarget = darkTextFallback,
                startFactor = 0.45f
            )
        }

        val rawSecondary = lerp(title, secondaryBlendTarget, 0.22f)
        val secondary = if (AppThemes.contrastRatio(rawSecondary, cardBg) >= 4.5) {
            rawSecondary
        } else if (isDark) {
            AppThemes.accessibleLightShade(
                base = rawSecondary,
                background = cardBg,
                lightTarget = lightTextTarget,
                startFactor = 0.35f
            )
        } else {
            AppThemes.accessibleDarkShade(
                base = rawSecondary,
                background = cardBg,
                darkTarget = darkTextFallback,
                startFactor = 0.25f
            )
        }

        val indicator = if (isDark) lerp(title, lightTextTarget, 0.15f) else title
        val track = if (isDark) subjectBase.copy(alpha = 0.22f) else subjectBase.copy(alpha = 0.16f)

        return ResolvedEventStyle(
            baseColor = subjectBase,
            containerColor = cardBg,
            titleColor = title,
            secondaryTextColor = secondary,
            progressIndicatorColor = indicator,
            progressTrackColor = track,
            isPosting = isPosting
        )
    }

    private fun resolveThemePair(baseColor: Color): ThemeEventPair {
        explicitColorPairs[baseColor.toArgb()]?.let { return it }
        return AppThemes.generateHslPair(
            baseColor = baseColor,
            isDarkTheme = isDark,
            neutralPair = neutralPair
        )
    }

    fun nowCardStyleForEvent(event: TimetableEvent): ResolvedNowCardStyle {
        if (usesSubjectNowCardTint) {
            val style = styleForEvent(event, isNow = true)
            val whiteRatio = AppThemes.contrastRatio(lightTextTarget, style.baseColor)
            val darkRatio = AppThemes.contrastRatio(darkTextFallback, style.baseColor)
            val (badgeBg, badgeFg) = when {
                whiteRatio >= 4.5 -> style.baseColor to lightTextTarget
                darkRatio >= 4.5 -> style.baseColor to darkTextFallback
                else -> AppThemes.accessibleDarkBadgeBg(style.baseColor, lightTextTarget) to lightTextTarget
            }
            return ResolvedNowCardStyle(
                containerColor = style.containerColor,
                badgeBg = badgeBg,
                badgeTextColor = badgeFg,
                titleColor = style.titleColor,
                secondaryTextColor = style.secondaryTextColor,
                progressColor = style.progressIndicatorColor,
                trackColor = style.progressTrackColor
            )
        }
        return ResolvedNowCardStyle(
            containerColor = nowCardBg,
            badgeBg = nowCardBadgeBg,
            badgeTextColor = nowCardBadgeTextColor,
            titleColor = nowCardTitleColor,
            secondaryTextColor = nowCardSecondaryColor,
            progressColor = nowCardProgressColor,
            trackColor = nowCardTrackColor
        )
    }

    val surfaceContainerColor: Color
        get() = materialColorScheme.surfaceContainer

    val outlineVariantColor: Color
        get() = materialColorScheme.outlineVariant

    fun nowHighlightAccent(event: TimetableEvent): Color {
        return if (usesSubjectNowCardTint) {
            nowCardStyleForEvent(event).badgeBg
        } else {
            when (id) {
                AppThemeId.CITRUS_POP -> nowCardBadgeBg
                AppThemeId.OCEAN_DUSK -> nowCardBg
                else -> nowCardBadgeBg
            }
        }
    }

    fun cancelledCircleColors(): AgendaCircleColors {
        val bg = if (isDark) surfaceVariantBg else outlineColor
        val fg = textSecondary
        val accessibleFg = if (AppThemes.contrastRatio(fg, bg) >= 4.5) {
            fg
        } else {
            if (isDark) lightTextTarget else darkTextFallback
        }
        return AgendaCircleColors(backgroundColor = bg, foregroundColor = accessibleFg)
    }

    fun cancelledAccentBarColor(): Color = if (isDark) outlineColor else outlineColor

    fun agendaCircleColorsFor(event: TimetableEvent): AgendaCircleColors {
        if (event.isCancelled) return cancelledCircleColors()
        val style = styleForEvent(event)
        val hueSeed = if (id == AppThemeId.OCEAN_DUSK) {
            lerp(style.containerColor, style.baseColor, 0.24f)
        } else {
            style.baseColor
        }
        val circleBg = AppThemes.accessibleCircleBackground(
            base = hueSeed,
            lightTarget = lightTextTarget,
            minContrastWithWhite = 5.5
        )
        val circleFg = AppThemes.accessibleLightShade(
            base = style.baseColor,
            background = circleBg,
            lightTarget = lightTextTarget,
            startFactor = 0.58f
        )
        return AgendaCircleColors(backgroundColor = circleBg, foregroundColor = circleFg)
    }

    fun agendaAccentBarColorFor(event: TimetableEvent): Color {
        if (event.isCancelled) return cancelledAccentBarColor()
        return styleForEvent(event).baseColor
    }

    fun agendaTypePillColors(
        eventStyle: ResolvedEventStyle,
        agendaStyle: AgendaStyle
    ): Pair<Color, Color> {
        return when (agendaStyle) {
            AgendaStyle.ICON_TIMELINE -> {
                val overlay = lightTextTarget.copy(alpha = 0.13f)
                val compositedBg = overlay.compositeOver(eventStyle.containerColor)
                val pillFg = if (AppThemes.contrastRatio(eventStyle.titleColor, compositedBg) >= 4.5) {
                    eventStyle.titleColor
                } else if (isDark) {
                    AppThemes.accessibleLightShade(
                        base = eventStyle.titleColor,
                        background = compositedBg,
                        lightTarget = lightTextTarget,
                        startFactor = 0.15f
                    )
                } else {
                    AppThemes.accessibleDarkShade(
                        base = eventStyle.titleColor,
                        background = compositedBg,
                        darkTarget = darkTextFallback,
                        startFactor = 0.15f
                    )
                }
                overlay to pillFg
            }
            AgendaStyle.ACCENT_BAR -> {
                val bg = if (isDark) {
                    lightTextTarget.copy(alpha = 0.13f)
                } else {
                    surfaceVariantBg
                }
                val compositedBg = bg.compositeOver(surfaceContainerColor)
                val pillFg = if (AppThemes.contrastRatio(textPrimary, compositedBg) >= 4.5) {
                    textPrimary
                } else if (isDark) {
                    lightTextTarget
                } else {
                    darkTextFallback
                }
                bg to pillFg
            }
        }
    }

    private fun buildStyleFromPair(
        pair: ThemeEventPair,
        isNow: Boolean,
        isPosting: Boolean = false
    ): ResolvedEventStyle {
        val baseContainer = if (usesSubjectNowCardTint) {
            val factor = when {
                isNow && isDark -> 0.42f
                isNow && !isDark -> 0.32f
                isDark -> 0.34f
                else -> 0.24f
            }
            lerp(screenBg, pair.baseColor, factor)
        } else {
            pair.containerColor
        }
        val title = if (usesSubjectNowCardTint) {
            if (isDark) AppThemes.accessibleLightShade(pair.baseColor, baseContainer, lightTextTarget)
            else AppThemes.accessibleDarkShade(pair.baseColor, baseContainer, darkTextFallback)
        } else {
            pair.titleColor
        }
        val container = if (isPosting) {
            AppThemes.applyPostingDeepening(baseContainer, title)
        } else {
            baseContainer
        }
        val secondary = lerp(title, secondaryBlendTarget, 0.25f).copy(alpha = 0.85f)
        val indicator = if (isDark) lerp(title, lightTextTarget, 0.15f) else title
        val track = if (isDark) pair.baseColor.copy(alpha = 0.22f) else pair.baseColor.copy(alpha = 0.16f)
        return ResolvedEventStyle(
            baseColor = pair.baseColor,
            containerColor = container,
            titleColor = title,
            secondaryTextColor = secondary,
            progressIndicatorColor = indicator,
            progressTrackColor = track,
            isPosting = isPosting
        )
    }

    private fun buildStyleFromCustomBase(
        base: Color,
        isNow: Boolean,
        isPosting: Boolean = false
    ): ResolvedEventStyle {
        val baseContainer = when (id) {
            AppThemeId.CLASSIC_LIGHT -> {
                val factor = if (isNow) 0.32f else 0.24f
                lerp(screenBg, base, factor)
            }
            AppThemeId.CLASSIC_DARK -> {
                val factor = if (isNow) 0.42f else 0.34f
                lerp(screenBg, base, factor)
            }
            AppThemeId.CITRUS_POP -> {
                lerp(lightTextTarget, base, customContainerBlend)
            }
            AppThemeId.OCEAN_DUSK -> {
                lerp(screenBg, base, customContainerBlend)
            }
        }
        val title = if (isDark) {
            AppThemes.accessibleLightShade(
                base = base,
                background = baseContainer,
                lightTarget = lightTextTarget,
                startFactor = if (id == AppThemeId.OCEAN_DUSK) 0.70f else 0.45f
            )
        } else {
            AppThemes.accessibleDarkShade(
                base = base,
                background = baseContainer,
                darkTarget = darkTextFallback,
                startFactor = if (id == AppThemeId.CITRUS_POP) 0.55f else 0.35f
            )
        }
        val container = if (isPosting) {
            AppThemes.applyPostingDeepening(baseContainer, title)
        } else {
            baseContainer
        }
        val secondary = lerp(title, secondaryBlendTarget, 0.25f).copy(alpha = 0.85f)
        val indicator = if (isDark) lerp(title, lightTextTarget, 0.15f) else title
        val track = if (isDark) base.copy(alpha = 0.22f) else base.copy(alpha = 0.16f)
        return ResolvedEventStyle(
            baseColor = base,
            containerColor = container,
            titleColor = title,
            secondaryTextColor = secondary,
            progressIndicatorColor = indicator,
            progressTrackColor = track,
            isPosting = isPosting
        )
    }

    private fun parseHexColorOrNull(hex: String): Color? {
        return try {
            val r = hex.substring(1, 3).toInt(16)
            val g = hex.substring(3, 5).toInt(16)
            val b = hex.substring(5, 7).toInt(16)
            Color(red = r, green = g, blue = b)
        } catch (_: Exception) {
            null
        }
    }
}

object AppThemes {

    private val PureWhite = Color(0xFFFFFFFF)
    private val DeepBlack = Color(0xFF111111)
    private val ShadeInkDark = Color(0xFF0A0A0C)

    // Classic accents
    private val ClassicLightBg = Color(0xFFF4F5F7)
    private val ClassicLightTextPrimary = Color(0xFF1C1C1E)
    private val ClassicLightTextSecondary = Color(0xFF6B6B70)
    private val ClassicLightSurfaceVariant = Color(0xFFEAEAED)
    private val ClassicLightOutline = Color(0xFFD5D5DC)
    private val ClassicLightSecondaryBlend = Color(0xFF4A4A4F)
    private val ClassicLightErrorContainer = Color(0xFFFFEBEE)
    private val ClassicLightOnErrorContainer = Color(0xFFB71C1C)
    private val ClassicLightInversePrimary = Color(0xFF64B5F6)
    private val ClassicLightDueSoonFg = Color(0xFF9A4D00)
    private val ClassicLightBadgeBorder = Color(0xFF6B6B72)
    private val ClassicLightUrgencySafeText = Color(0xFF3B6D11)
    private val ClassicLightUrgencySoonText = Color(0xFFB45309)
    private val ClassicLightUrgencyUrgentText = Color(0xFFA32D2D)
    private val ClassicLightUrgencyPastText = Color(0xFF5F6368)

    private val ClassicDarkBg = Color(0xFF0F0F11)
    private val ClassicDarkControl = Color(0xFF1E1E21)
    private val ClassicDarkTextPrimary = Color(0xFFF2F2F4)
    private val ClassicDarkTextSecondary = Color(0xFF9A9AA0)
    private val ClassicDarkSurfaceVariant = Color(0xFF28282D)
    private val ClassicDarkOutline = Color(0xFF3A3A40)
    private val ClassicDarkError = Color(0xFFFF6B6B)
    private val ClassicDarkErrorContainer = Color(0xFF4A1818)
    private val ClassicDarkOnErrorContainer = Color(0xFFFFDADA)
    private val ClassicDarkOverdueFg = Color(0xFFFF8A80)
    private val ClassicDarkDueSoonFg = Color(0xFFFFCC80)
    private val ClassicDarkBadgeBg = Color(0xFF121215)
    private val ClassicDarkBadgeBorder = Color(0xFF9699A3)
    private val ClassicDarkUrgencySafeText = Color(0xFFA5D66F)
    private val ClassicDarkUrgencySoonText = Color(0xFFFFB74D)
    private val ClassicDarkUrgencyUrgentText = Color(0xFFFF8A80)
    private val ClassicDarkUrgencyPastText = Color(0xFFA6AAB5)

    private val BaseLecture = Color(0xFF1976D2)
    private val BasePractical = Color(0xFF00897B)
    private val BaseSeminar = Color(0xFF7B1FA2)
    private val BaseExam = Color(0xFFD32F2F)
    private val BaseHoliday = Color(0xFFF57C00)
    private val BasePersonal = Color(0xFFD81B60)

    // 8 canonical subject base colors: Amber, Blue, Coral, Teal, Purple, Green, Pink, Cyan
    val CLASSIC_SUBJECT_BASES: List<Color> = listOf(
        Color(0xFFE68A00),
        Color(0xFF1976D2),
        Color(0xFFE64A19),
        Color(0xFF00897B),
        Color(0xFF7B1FA2),
        Color(0xFF2E7D32),
        Color(0xFFC2185B),
        Color(0xFF00ACC1)
    )

    // Known subject & category base hex keys
    internal val BASE_HEX_MICROBIOLOGY = Color(0xFFEAB308)
    internal val BASE_HEX_PHARMACOLOGY = Color(0xFF1976D2)
    internal val BASE_HEX_PATHOLOGY = Color(0xFFEF6C00)
    internal val BASE_HEX_FORENSIC = Color(0xFF7B1FA2)
    internal val BASE_HEX_GEN_MED = Color(0xFF00897B)
    internal val BASE_HEX_COMM_MED = Color(0xFF2E7D32)
    internal val BASE_HEX_GEN_SURG = Color(0xFF00ACC1)
    internal val BASE_HEX_OBG = Color(0xFFE64A19)
    internal val BASE_HEX_AETCOM = Color(0xFFC2185B)
    internal val BASE_HEX_PAEDIATRICS = Color(0xFFAD1457)
    internal val BASE_HEX_ENT = Color(0xFF5C6BC0)
    internal val BASE_HEX_OPHTHALMOLOGY = Color(0xFF26A69A)
    internal val BASE_HEX_EXAM = Color(0xFFD32F2F)
    internal val BASE_HEX_HOLIDAY = Color(0xFFF57C00)
    internal val BASE_HEX_PERSONAL = Color(0xFFD81B60)

    // Citrus Pop explicit 14-entry palette tokens (high saturation pastel containers + deep ink)
    private val CitrusScreenBg = Color(0xFFF7F7F2)
    private val CitrusSurfaceVariant = Color(0xFFEBEBE3)
    private val CitrusOutline = Color(0xFFD8D8CE)
    private val CitrusTextPrimary = Color(0xFF111111)
    private val CitrusTextSecondary = Color(0xFF6E6E66)
    private val CitrusLinkAccent = Color(0xFF0B57D0)
    private val CitrusLime = Color(0xFFD9F24B)
    private val CitrusLimeText = Color(0xFF1F2A00)

    private val CitrusMicroBg = Color(0xFFFFE45C)
    private val CitrusMicroText = Color(0xFF4A3A00)
    private val CitrusPharmBg = Color(0xFF8FCBFF)
    private val CitrusPharmText = Color(0xFF0A2E4D)
    private val CitrusPathBg = Color(0xFFFFB070)
    private val CitrusPathText = Color(0xFF4A2400)
    private val CitrusForensicBg = Color(0xFFCDB8FF)
    private val CitrusForensicText = Color(0xFF2A1A66)
    private val CitrusGenMedBg = Color(0xFF7EE6D2)
    private val CitrusGenMedText = Color(0xFF053D33)
    private val CitrusCommMedBg = Color(0xFFD9F24B)
    private val CitrusCommMedText = Color(0xFF1F2A00)
    private val CitrusGenSurgBg = Color(0xFF8FE3F0)
    private val CitrusGenSurgText = Color(0xFF07404A)
    private val CitrusObgBg = Color(0xFFFFA48A)
    private val CitrusObgText = Color(0xFF4D1A0E)
    private val CitrusAetcomBg = Color(0xFFFF9EC4)
    private val CitrusAetcomText = Color(0xFF4D0A2A)
    private val CitrusPaedBg = Color(0xFFF5A6E6)
    private val CitrusPaedText = Color(0xFF4A1244)
    private val CitrusEntBg = Color(0xFFAEB8FF)
    private val CitrusEntText = Color(0xFF1A2266)
    private val CitrusOphthBg = Color(0xFFB8F2C9)
    private val CitrusOphthText = Color(0xFF0B3D1F)
    private val CitrusExamBg = Color(0xFFFF7A70)
    private val CitrusExamText = Color(0xFF4D0A06)
    // PERSONAL adjusted lighter within rose-pink hue family to separate > 25 RGB distance from AETCOM #FF9EC4
    private val CitrusPersonalBg = Color(0xFFFFD4E5)
    private val CitrusPersonalText = Color(0xFF4D1230)

    private val CitrusNeutralBg = Color(0xFFE6E6E0)
    private val CitrusNeutralText = Color(0xFF3A3A36)
    private val CitrusNeutralDot = Color(0xFF5E5E57)
    private val CitrusBadgeBorder = Color(0xFF686862)
    private val CitrusUrgencySafeText = Color(0xFF3B6D11)
    private val CitrusUrgencySoonText = Color(0xFFB45309)
    private val CitrusUrgencyUrgentText = Color(0xFFA32D2D)
    private val CitrusUrgencyPastText = Color(0xFF5D5D57)

    // Ocean Dusk palette tokens (zero pure black, deep jewel tones tinted into navy)
    private val OceanScreenBg = Color(0xFF0D1224)
    private val OceanSurfaceBg = Color(0xFF161C36)
    private val OceanSurfaceVariant = Color(0xFF222A4E)
    private val OceanOutline = Color(0xFF313B69)
    private val OceanTextPrimary = Color(0xFFECEFFA)
    private val OceanTextSecondary = Color(0xFF8C93B3)
    private val OceanCoral = Color(0xFFFF7A6B)
    private val OceanOnCoral = Color(0xFF2A0A06)

    private val OceanMicroBg = Color(0xFF3A3212)
    private val OceanMicroText = Color(0xFFFFE58A)
    private val OceanPharmBg = Color(0xFF14305A)
    private val OceanPharmText = Color(0xFFB8D8FF)
    // Pathology adjusted warmer/brighter burnt-amber within orange hue family to stay > 25 RGB from Microbiology
    private val OceanPathBg = Color(0xFF5E3814)
    private val OceanPathText = Color(0xFFFFD3A8)
    private val OceanForensicBg = Color(0xFF2A2050)
    private val OceanForensicText = Color(0xFFD6CCFF)
    private val OceanGenMedBg = Color(0xFF12302F)
    private val OceanGenMedText = Color(0xFFB2EFE6)
    private val OceanCommMedBg = Color(0xFF1F3318)
    private val OceanCommMedText = Color(0xFFC8F0A8)
    // General Surgery adjusted brighter cyan-teal within cyan hue family to stay > 25 RGB from GenMed & Pharm
    private val OceanGenSurgBg = Color(0xFF0F4A61)
    private val OceanGenSurgText = Color(0xFFA8E8F5)
    // OBG adjusted deeper coral-rust within coral hue family to stay > 25 RGB from Micro, Pathology, AETCOM, EXAM
    private val OceanObgBg = Color(0xFF2C1612)
    private val OceanObgText = Color(0xFFFFC1B3)
    private val OceanAetcomBg = Color(0xFF3A1630)
    private val OceanAetcomText = Color(0xFFFFB8DD)
    // Paediatrics adjusted richer orchid-violet within magenta-purple hue family to stay > 25 RGB from AETCOM & Forensic
    private val OceanPaedBg = Color(0xFF542062)
    private val OceanPaedText = Color(0xFFF2BCFF)
    private val OceanEntBg = Color(0xFF2A2A6B)
    private val OceanEntText = Color(0xFFD0D0FF)
    // Ophthalmology adjusted brighter emerald within green-teal hue family to stay > 25 RGB from GenMed & CommMed
    private val OceanOphthBg = Color(0xFF12543B)
    private val OceanOphthText = Color(0xFFB0F0CC)
    // EXAM adjusted brighter crimson within red hue family to stay > 25 RGB from AETCOM
    private val OceanExamBg = Color(0xFF52181C)
    private val OceanExamText = Color(0xFFFFB4B4)
    // PERSONAL adjusted richer rose-berry within rose hue family to stay > 25 RGB from AETCOM, Paediatrics, EXAM
    private val OceanPersonalBg = Color(0xFF5C2442)
    private val OceanPersonalText = Color(0xFFFFC4CF)

    private val OceanNeutralBg = Color(0xFF232840)
    private val OceanNeutralText = Color(0xFFC9CEE6)
    private val OceanSoftCoral = Color(0xFFFF8F80)
    private val OceanSoftTeal = Color(0xFF4FD6C4)
    private val OceanSoftBlue = Color(0xFF7FA6FF)
    private val OceanSoftPurple = Color(0xFFCB9BFF)
    private val OceanSoftAmber = Color(0xFFFFB74D)
    private val OceanSoftPink = Color(0xFFFF85AD)
    private val OceanBadgeBg = Color(0xFF0B0F1E)
    private val OceanBadgeBorder = Color(0xFF98A0BA)
    private val OceanUrgencySafeText = Color(0xFFA5D66F)
    private val OceanUrgencySoonText = Color(0xFFFFB74D)
    private val OceanUrgencyUrgentText = Color(0xFFFF8A80)
    private val OceanUrgencyPastText = Color(0xFFA8B0CC)

    private val CitrusMicroPair = ThemeEventPair(BASE_HEX_MICROBIOLOGY, CitrusMicroBg, CitrusMicroText, hue = 45f)
    private val CitrusPharmPair = ThemeEventPair(BASE_HEX_PHARMACOLOGY, CitrusPharmBg, CitrusPharmText, hue = 210f)
    private val CitrusPathPair = ThemeEventPair(BASE_HEX_PATHOLOGY, CitrusPathBg, CitrusPathText, hue = 27f)
    private val CitrusForensicPair = ThemeEventPair(BASE_HEX_FORENSIC, CitrusForensicBg, CitrusForensicText, hue = 282f)
    private val CitrusGenMedPair = ThemeEventPair(BASE_HEX_GEN_MED, CitrusGenMedBg, CitrusGenMedText, hue = 174f)
    private val CitrusCommMedPair = ThemeEventPair(BASE_HEX_COMM_MED, CitrusCommMedBg, CitrusCommMedText, hue = 70f)
    private val CitrusGenSurgPair = ThemeEventPair(BASE_HEX_GEN_SURG, CitrusGenSurgBg, CitrusGenSurgText, hue = 187f)
    private val CitrusObgPair = ThemeEventPair(BASE_HEX_OBG, CitrusObgBg, CitrusObgText, hue = 14f)
    private val CitrusAetcomPair = ThemeEventPair(BASE_HEX_AETCOM, CitrusAetcomBg, CitrusAetcomText, hue = 336f)
    private val CitrusPaedPair = ThemeEventPair(BASE_HEX_PAEDIATRICS, CitrusPaedBg, CitrusPaedText, hue = 312f)
    private val CitrusEntPair = ThemeEventPair(BASE_HEX_ENT, CitrusEntBg, CitrusEntText, hue = 231f)
    private val CitrusOphthPair = ThemeEventPair(BASE_HEX_OPHTHALMOLOGY, CitrusOphthBg, CitrusOphthText, hue = 140f)
    private val CitrusExamPair = ThemeEventPair(BASE_HEX_EXAM, CitrusExamBg, CitrusExamText, hue = 4f)
    private val CitrusPersonalPair = ThemeEventPair(BASE_HEX_PERSONAL, CitrusPersonalBg, CitrusPersonalText, hue = 338f)
    private val CitrusNeutralPair = ThemeEventPair(CitrusNeutralDot, CitrusNeutralBg, CitrusNeutralText, hue = null)

    private val CitrusExplicitMap: Map<Int, ThemeEventPair> = mapOf(
        BASE_HEX_MICROBIOLOGY.toArgb() to CitrusMicroPair,
        BASE_HEX_PHARMACOLOGY.toArgb() to CitrusPharmPair,
        BASE_HEX_PATHOLOGY.toArgb() to CitrusPathPair,
        BASE_HEX_FORENSIC.toArgb() to CitrusForensicPair,
        BASE_HEX_GEN_MED.toArgb() to CitrusGenMedPair,
        BASE_HEX_COMM_MED.toArgb() to CitrusCommMedPair,
        BASE_HEX_GEN_SURG.toArgb() to CitrusGenSurgPair,
        BASE_HEX_OBG.toArgb() to CitrusObgPair,
        BASE_HEX_AETCOM.toArgb() to CitrusAetcomPair,
        BASE_HEX_PAEDIATRICS.toArgb() to CitrusPaedPair,
        BASE_HEX_ENT.toArgb() to CitrusEntPair,
        BASE_HEX_OPHTHALMOLOGY.toArgb() to CitrusOphthPair,
        BASE_HEX_EXAM.toArgb() to CitrusExamPair,
        BASE_HEX_PERSONAL.toArgb() to CitrusPersonalPair
    )

    private val OceanMicroPair = ThemeEventPair(OceanMicroText, OceanMicroBg, OceanMicroText, hue = 45f)
    private val OceanPharmPair = ThemeEventPair(OceanPharmText, OceanPharmBg, OceanPharmText, hue = 210f)
    private val OceanPathPair = ThemeEventPair(OceanPathText, OceanPathBg, OceanPathText, hue = 29f)
    private val OceanForensicPair = ThemeEventPair(OceanForensicText, OceanForensicBg, OceanForensicText, hue = 255f)
    private val OceanGenMedPair = ThemeEventPair(OceanGenMedText, OceanGenMedBg, OceanGenMedText, hue = 178f)
    private val OceanCommMedPair = ThemeEventPair(OceanCommMedText, OceanCommMedBg, OceanCommMedText, hue = 104f)
    private val OceanGenSurgPair = ThemeEventPair(OceanGenSurgText, OceanGenSurgBg, OceanGenSurgText, hue = 196f)
    private val OceanObgPair = ThemeEventPair(OceanObgText, OceanObgBg, OceanObgText, hue = 10f)
    private val OceanAetcomPair = ThemeEventPair(OceanAetcomText, OceanAetcomBg, OceanAetcomText, hue = 320f)
    private val OceanPaedPair = ThemeEventPair(OceanPaedText, OceanPaedBg, OceanPaedText, hue = 288f)
    private val OceanEntPair = ThemeEventPair(OceanEntText, OceanEntBg, OceanEntText, hue = 240f)
    private val OceanOphthPair = ThemeEventPair(OceanOphthText, OceanOphthBg, OceanOphthText, hue = 157f)
    private val OceanExamPair = ThemeEventPair(OceanExamText, OceanExamBg, OceanExamText, hue = 354f)
    private val OceanPersonalPair = ThemeEventPair(OceanPersonalText, OceanPersonalBg, OceanPersonalText, hue = 328f)
    private val OceanNeutralPair = ThemeEventPair(OceanNeutralText, OceanNeutralBg, OceanNeutralText, hue = null)

    private val OceanExplicitMap: Map<Int, ThemeEventPair> = mapOf(
        BASE_HEX_MICROBIOLOGY.toArgb() to OceanMicroPair,
        BASE_HEX_PHARMACOLOGY.toArgb() to OceanPharmPair,
        BASE_HEX_PATHOLOGY.toArgb() to OceanPathPair,
        BASE_HEX_FORENSIC.toArgb() to OceanForensicPair,
        BASE_HEX_GEN_MED.toArgb() to OceanGenMedPair,
        BASE_HEX_COMM_MED.toArgb() to OceanCommMedPair,
        BASE_HEX_GEN_SURG.toArgb() to OceanGenSurgPair,
        BASE_HEX_OBG.toArgb() to OceanObgPair,
        BASE_HEX_AETCOM.toArgb() to OceanAetcomPair,
        BASE_HEX_PAEDIATRICS.toArgb() to OceanPaedPair,
        BASE_HEX_ENT.toArgb() to OceanEntPair,
        BASE_HEX_OPHTHALMOLOGY.toArgb() to OceanOphthPair,
        BASE_HEX_EXAM.toArgb() to OceanExamPair,
        BASE_HEX_PERSONAL.toArgb() to OceanPersonalPair
    )

    val ClassicLight: AppThemeSpec = AppThemeSpec(
        id = AppThemeId.CLASSIC_LIGHT,
        isDark = false,
        usesSubjectNowCardTint = true,
        screenBg = ClassicLightBg,
        surfaceBg = PureWhite,
        surfaceVariantBg = ClassicLightSurfaceVariant,
        outlineColor = ClassicLightOutline,
        textPrimary = ClassicLightTextPrimary,
        textSecondary = ClassicLightTextSecondary,
        primaryBtnBg = ClassicLightTextPrimary,
        primaryBtnFg = PureWhite,
        selectedDayPillBg = ClassicLightTextPrimary,
        selectedDayPillFg = PureWhite,
        todayRingColor = BaseLecture,
        dayDotColor = ClassicLightTextPrimary,
        linkAccentColor = BaseLecture,
        nowCardBg = ClassicLightBg,
        nowCardTitleColor = ClassicLightTextPrimary,
        nowCardSecondaryColor = ClassicLightTextSecondary,
        nowCardBadgeBg = BaseLecture,
        nowCardBadgeTextColor = PureWhite,
        nowCardProgressColor = BaseLecture,
        nowCardTrackColor = BaseLecture.copy(alpha = 0.16f),
        navPillBg = PureWhite,
        navSelectedBg = ClassicLightTextPrimary,
        navSelectedFg = PureWhite,
        navUnselectedFg = ClassicLightTextSecondary,
        fabBg = ClassicLightTextPrimary,
        fabFg = PureWhite,
        navScrimBase = ClassicLightBg,
        lectureAccent = BaseLecture,
        practicalAccent = BasePractical,
        seminarAccent = BaseSeminar,
        examAccent = BaseExam,
        holidayAccent = BaseHoliday,
        personalAccent = BasePersonal,
        onCategoryAccent = PureWhite,
        switchCheckedThumb = PureWhite,
        switchCheckedTrack = BasePractical,
        switchUncheckedThumb = PureWhite,
        switchUncheckedTrack = ClassicLightSurfaceVariant,
        checkboxCheckedBg = BasePractical,
        checkboxCheckmarkColor = PureWhite,
        snackbarContainerColor = ClassicDarkControl,
        snackbarContentColor = ClassicDarkTextPrimary,
        snackbarActionColor = ClassicLightInversePrimary,
        errorColor = BaseExam,
        onErrorColor = PureWhite,
        errorContainerColor = ClassicLightErrorContainer,
        onErrorContainerColor = ClassicLightOnErrorContainer,
        overdueBg = BaseExam.copy(alpha = 0.14f),
        overdueFg = ClassicLightOnErrorContainer,
        dueSoonBg = BaseHoliday.copy(alpha = 0.16f),
        dueSoonFg = ClassicLightDueSoonFg,
        urgencySafeBg = lerp(ClassicLightBg, BasePractical, 0.22f),
        urgencySafeFg = accessibleDarkShade(BasePractical, lerp(ClassicLightBg, BasePractical, 0.22f), DeepBlack),
        urgencySoonBg = lerp(ClassicLightBg, BaseHoliday, 0.24f),
        urgencySoonFg = accessibleDarkShade(BaseHoliday, lerp(ClassicLightBg, BaseHoliday, 0.24f), DeepBlack),
        urgencyUrgentBg = lerp(ClassicLightBg, BaseExam, 0.22f),
        urgencyUrgentFg = accessibleDarkShade(BaseExam, lerp(ClassicLightBg, BaseExam, 0.22f), DeepBlack),
        assessmentBadgeSafeBg = PureWhite,
        assessmentBadgeSafeFg = ClassicLightUrgencySafeText,
        assessmentBadgeSoonBg = PureWhite,
        assessmentBadgeSoonFg = ClassicLightUrgencySoonText,
        assessmentBadgeUrgentBg = PureWhite,
        assessmentBadgeUrgentFg = ClassicLightUrgencyUrgentText,
        assessmentBadgePastBg = PureWhite,
        assessmentBadgePastFg = ClassicLightUrgencyPastText,
        assessmentBadgeBorder = ClassicLightBadgeBorder,
        subjectPalette = CLASSIC_SUBJECT_BASES.map { base ->
            val bg = lerp(ClassicLightBg, base, 0.24f)
            ThemeEventPair(base, bg, accessibleDarkShade(base, bg, DeepBlack))
        },
        faPalette = CLASSIC_SUBJECT_BASES.map { base ->
            val bg = lerp(ClassicLightBg, base, 0.24f)
            ThemeEventPair(base, bg, accessibleDarkShade(base, bg, DeepBlack))
        },
        neutralPair = lerp(ClassicLightBg, ClassicLightSecondaryBlend, 0.24f).let { bg ->
            ThemeEventPair(ClassicLightSecondaryBlend, bg, accessibleDarkShade(ClassicLightSecondaryBlend, bg, DeepBlack))
        },
        examPair = null,
        holidayPair = null,
        personalPair = null,
        secondaryBlendTarget = ClassicLightSecondaryBlend,
        darkTextFallback = DeepBlack,
        lightTextTarget = PureWhite,
        customContainerBlend = 0.24f,
        usesExplicitOrGeneratedPairs = false,
        materialColorScheme = lightColorScheme(
            primary = ClassicLightTextPrimary,
            onPrimary = PureWhite,
            primaryContainer = ClassicLightSurfaceVariant,
            onPrimaryContainer = ClassicLightTextPrimary,
            secondary = ClassicLightTextSecondary,
            onSecondary = PureWhite,
            secondaryContainer = ClassicLightSurfaceVariant,
            onSecondaryContainer = ClassicLightTextPrimary,
            tertiary = BasePractical,
            onTertiary = PureWhite,
            background = ClassicLightBg,
            onBackground = ClassicLightTextPrimary,
            surface = PureWhite,
            onSurface = ClassicLightTextPrimary,
            surfaceVariant = ClassicLightSurfaceVariant,
            onSurfaceVariant = ClassicLightTextSecondary,
            surfaceContainerLowest = ClassicLightBg,
            surfaceContainerLow = PureWhite,
            surfaceContainer = PureWhite,
            surfaceContainerHigh = PureWhite,
            surfaceContainerHighest = ClassicLightSurfaceVariant,
            outline = ClassicLightOutline,
            outlineVariant = ClassicLightSurfaceVariant,
            inverseSurface = ClassicDarkControl,
            inverseOnSurface = ClassicDarkTextPrimary,
            inversePrimary = ClassicLightInversePrimary,
            error = BaseExam,
            onError = PureWhite,
            errorContainer = ClassicLightErrorContainer,
            onErrorContainer = ClassicLightOnErrorContainer
        )
    )

    val ClassicDark: AppThemeSpec = AppThemeSpec(
        id = AppThemeId.CLASSIC_DARK,
        isDark = true,
        usesSubjectNowCardTint = true,
        screenBg = ClassicDarkBg,
        surfaceBg = ClassicDarkControl,
        surfaceVariantBg = ClassicDarkSurfaceVariant,
        outlineColor = ClassicDarkOutline,
        textPrimary = ClassicDarkTextPrimary,
        textSecondary = ClassicDarkTextSecondary,
        primaryBtnBg = ClassicDarkTextPrimary,
        primaryBtnFg = ClassicDarkBg,
        selectedDayPillBg = ClassicDarkTextPrimary,
        selectedDayPillFg = ClassicDarkBg,
        todayRingColor = ClassicDarkTextPrimary,
        dayDotColor = ClassicDarkTextPrimary,
        linkAccentColor = ClassicLightInversePrimary,
        nowCardBg = ClassicDarkControl,
        nowCardTitleColor = ClassicDarkTextPrimary,
        nowCardSecondaryColor = ClassicDarkTextSecondary,
        nowCardBadgeBg = BaseLecture,
        nowCardBadgeTextColor = PureWhite,
        nowCardProgressColor = PureWhite,
        nowCardTrackColor = PureWhite.copy(alpha = 0.22f),
        navPillBg = ClassicDarkControl,
        navSelectedBg = ClassicDarkTextPrimary,
        navSelectedFg = ClassicDarkBg,
        navUnselectedFg = ClassicDarkTextSecondary,
        fabBg = ClassicDarkTextPrimary,
        fabFg = ClassicDarkBg,
        navScrimBase = ClassicDarkBg,
        lectureAccent = BaseLecture,
        practicalAccent = BasePractical,
        seminarAccent = BaseSeminar,
        examAccent = BaseExam,
        holidayAccent = BaseHoliday,
        personalAccent = BasePersonal,
        onCategoryAccent = PureWhite,
        switchCheckedThumb = PureWhite,
        switchCheckedTrack = BasePractical,
        switchUncheckedThumb = ClassicDarkTextSecondary,
        switchUncheckedTrack = ClassicDarkSurfaceVariant,
        checkboxCheckedBg = BasePractical,
        checkboxCheckmarkColor = PureWhite,
        snackbarContainerColor = PureWhite,
        snackbarContentColor = ClassicLightTextPrimary,
        snackbarActionColor = BaseLecture,
        errorColor = ClassicDarkError,
        onErrorColor = ClassicDarkBg,
        errorContainerColor = ClassicDarkErrorContainer,
        onErrorContainerColor = ClassicDarkOnErrorContainer,
        overdueBg = BaseExam.copy(alpha = 0.26f),
        overdueFg = ClassicDarkOverdueFg,
        dueSoonBg = BaseHoliday.copy(alpha = 0.26f),
        dueSoonFg = ClassicDarkDueSoonFg,
        urgencySafeBg = lerp(ClassicDarkBg, BasePractical, 0.34f),
        urgencySafeFg = accessibleLightShade(BasePractical, lerp(ClassicDarkBg, BasePractical, 0.34f), PureWhite),
        urgencySoonBg = lerp(ClassicDarkBg, BaseHoliday, 0.34f),
        urgencySoonFg = accessibleLightShade(BaseHoliday, lerp(ClassicDarkBg, BaseHoliday, 0.34f), PureWhite),
        urgencyUrgentBg = lerp(ClassicDarkBg, BaseExam, 0.34f),
        urgencyUrgentFg = accessibleLightShade(BaseExam, lerp(ClassicDarkBg, BaseExam, 0.34f), PureWhite),
        assessmentBadgeSafeBg = ClassicDarkBadgeBg,
        assessmentBadgeSafeFg = ClassicDarkUrgencySafeText,
        assessmentBadgeSoonBg = ClassicDarkBadgeBg,
        assessmentBadgeSoonFg = ClassicDarkUrgencySoonText,
        assessmentBadgeUrgentBg = ClassicDarkBadgeBg,
        assessmentBadgeUrgentFg = ClassicDarkUrgencyUrgentText,
        assessmentBadgePastBg = ClassicDarkBadgeBg,
        assessmentBadgePastFg = ClassicDarkUrgencyPastText,
        assessmentBadgeBorder = ClassicDarkBadgeBorder,
        subjectPalette = CLASSIC_SUBJECT_BASES.map { base ->
            val bg = lerp(ClassicDarkBg, base, 0.34f)
            ThemeEventPair(base, bg, accessibleLightShade(base, bg, PureWhite))
        },
        faPalette = CLASSIC_SUBJECT_BASES.map { base ->
            val bg = lerp(ClassicDarkBg, base, 0.34f)
            ThemeEventPair(base, bg, accessibleLightShade(base, bg, PureWhite))
        },
        neutralPair = lerp(ClassicDarkBg, ClassicDarkTextSecondary, 0.34f).let { bg ->
            ThemeEventPair(ClassicDarkTextSecondary, bg, accessibleLightShade(ClassicDarkTextSecondary, bg, PureWhite))
        },
        examPair = null,
        holidayPair = null,
        personalPair = null,
        secondaryBlendTarget = ClassicDarkTextSecondary,
        darkTextFallback = DeepBlack,
        lightTextTarget = PureWhite,
        customContainerBlend = 0.34f,
        usesExplicitOrGeneratedPairs = false,
        materialColorScheme = darkColorScheme(
            primary = ClassicDarkTextPrimary,
            onPrimary = ClassicDarkControl,
            primaryContainer = ClassicDarkSurfaceVariant,
            onPrimaryContainer = ClassicDarkTextPrimary,
            secondary = ClassicDarkTextSecondary,
            onSecondary = ClassicDarkControl,
            secondaryContainer = ClassicDarkSurfaceVariant,
            onSecondaryContainer = ClassicDarkTextPrimary,
            tertiary = BasePractical,
            onTertiary = PureWhite,
            background = ClassicDarkBg,
            onBackground = ClassicDarkTextPrimary,
            surface = ClassicDarkControl,
            onSurface = ClassicDarkTextPrimary,
            surfaceVariant = ClassicDarkSurfaceVariant,
            onSurfaceVariant = ClassicDarkTextSecondary,
            surfaceContainerLowest = ClassicDarkBg,
            surfaceContainerLow = ClassicDarkControl,
            surfaceContainer = ClassicDarkControl,
            surfaceContainerHigh = ClassicDarkControl,
            surfaceContainerHighest = ClassicDarkSurfaceVariant,
            outline = ClassicDarkOutline,
            outlineVariant = ClassicDarkSurfaceVariant,
            inverseSurface = PureWhite,
            inverseOnSurface = ClassicLightTextPrimary,
            inversePrimary = BaseLecture,
            error = ClassicDarkError,
            onError = ClassicDarkBg,
            errorContainer = ClassicDarkErrorContainer,
            onErrorContainer = ClassicDarkOnErrorContainer
        )
    )

    val CitrusPop: AppThemeSpec = AppThemeSpec(
        id = AppThemeId.CITRUS_POP,
        isDark = false,
        usesSubjectNowCardTint = false,
        screenBg = CitrusScreenBg,
        surfaceBg = PureWhite,
        surfaceVariantBg = CitrusSurfaceVariant,
        outlineColor = CitrusOutline,
        textPrimary = CitrusTextPrimary,
        textSecondary = CitrusTextSecondary,
        primaryBtnBg = CitrusTextPrimary,
        primaryBtnFg = CitrusLime,
        selectedDayPillBg = CitrusTextPrimary,
        selectedDayPillFg = CitrusLime,
        todayRingColor = CitrusTextPrimary,
        dayDotColor = CitrusTextPrimary,
        linkAccentColor = CitrusLinkAccent,
        nowCardBg = CitrusTextPrimary,
        nowCardTitleColor = PureWhite,
        nowCardSecondaryColor = PureWhite.copy(alpha = 0.78f),
        nowCardBadgeBg = CitrusLime,
        nowCardBadgeTextColor = CitrusLimeText,
        nowCardProgressColor = CitrusLime,
        nowCardTrackColor = PureWhite.copy(alpha = 0.25f),
        navPillBg = PureWhite,
        navSelectedBg = CitrusTextPrimary,
        navSelectedFg = CitrusLime,
        navUnselectedFg = CitrusTextSecondary,
        fabBg = CitrusTextPrimary,
        fabFg = CitrusLime,
        navScrimBase = CitrusScreenBg,
        lectureAccent = CitrusPharmText,
        practicalAccent = CitrusGenMedText,
        seminarAccent = CitrusForensicText,
        examAccent = BaseExam,
        holidayAccent = CitrusPathText,
        personalAccent = CitrusPersonalText,
        onCategoryAccent = PureWhite,
        switchCheckedThumb = CitrusLime,
        switchCheckedTrack = CitrusTextPrimary,
        switchUncheckedThumb = PureWhite,
        switchUncheckedTrack = CitrusSurfaceVariant,
        checkboxCheckedBg = CitrusTextPrimary,
        checkboxCheckmarkColor = CitrusLime,
        snackbarContainerColor = CitrusTextPrimary,
        snackbarContentColor = PureWhite,
        snackbarActionColor = CitrusLime,
        errorColor = BaseExam,
        onErrorColor = PureWhite,
        errorContainerColor = ClassicLightErrorContainer,
        onErrorContainerColor = ClassicLightOnErrorContainer,
        overdueBg = BaseExam.copy(alpha = 0.14f),
        overdueFg = ClassicLightOnErrorContainer,
        dueSoonBg = CitrusMicroBg,
        dueSoonFg = CitrusMicroText,
        urgencySafeBg = lerp(PureWhite, BasePractical, 0.20f),
        urgencySafeFg = accessibleDarkShade(BasePractical, lerp(PureWhite, BasePractical, 0.20f), DeepBlack),
        urgencySoonBg = lerp(PureWhite, BaseHoliday, 0.24f),
        urgencySoonFg = accessibleDarkShade(BaseHoliday, lerp(PureWhite, BaseHoliday, 0.24f), DeepBlack),
        urgencyUrgentBg = lerp(PureWhite, BaseExam, 0.20f),
        urgencyUrgentFg = accessibleDarkShade(BaseExam, lerp(PureWhite, BaseExam, 0.20f), DeepBlack),
        assessmentBadgeSafeBg = PureWhite,
        assessmentBadgeSafeFg = CitrusUrgencySafeText,
        assessmentBadgeSoonBg = PureWhite,
        assessmentBadgeSoonFg = CitrusUrgencySoonText,
        assessmentBadgeUrgentBg = PureWhite,
        assessmentBadgeUrgentFg = CitrusUrgencyUrgentText,
        assessmentBadgePastBg = PureWhite,
        assessmentBadgePastFg = CitrusUrgencyPastText,
        assessmentBadgeBorder = CitrusBadgeBorder,
        subjectPalette = listOf(
            CitrusMicroPair,
            CitrusPharmPair,
            CitrusPathPair,
            CitrusForensicPair,
            CitrusGenMedPair,
            CitrusCommMedPair,
            CitrusGenSurgPair,
            CitrusObgPair,
            CitrusAetcomPair,
            CitrusPaedPair,
            CitrusEntPair,
            CitrusOphthPair
        ),
        faPalette = listOf(
            CitrusExamPair,
            CitrusPharmPair,
            CitrusPathPair,
            CitrusForensicPair,
            CitrusGenMedPair,
            CitrusCommMedPair,
            CitrusMicroPair,
            CitrusGenSurgPair,
            CitrusObgPair,
            CitrusAetcomPair,
            CitrusPaedPair,
            CitrusEntPair
        ),
        explicitColorPairs = CitrusExplicitMap,
        neutralPair = CitrusNeutralPair,
        examPair = CitrusExamPair,
        holidayPair = CitrusPathPair,
        personalPair = CitrusPersonalPair,
        secondaryBlendTarget = CitrusTextSecondary,
        darkTextFallback = DeepBlack,
        lightTextTarget = PureWhite,
        customContainerBlend = 0.55f,
        usesExplicitOrGeneratedPairs = true,
        materialColorScheme = lightColorScheme(
            primary = CitrusTextPrimary,
            onPrimary = CitrusLime,
            primaryContainer = CitrusLime,
            onPrimaryContainer = CitrusLimeText,
            secondary = CitrusTextSecondary,
            onSecondary = PureWhite,
            secondaryContainer = CitrusSurfaceVariant,
            onSecondaryContainer = CitrusTextPrimary,
            tertiary = CitrusGenMedText,
            onTertiary = PureWhite,
            background = CitrusScreenBg,
            onBackground = CitrusTextPrimary,
            surface = PureWhite,
            onSurface = CitrusTextPrimary,
            surfaceVariant = CitrusSurfaceVariant,
            onSurfaceVariant = CitrusTextSecondary,
            surfaceContainerLowest = CitrusScreenBg,
            surfaceContainerLow = PureWhite,
            surfaceContainer = PureWhite,
            surfaceContainerHigh = PureWhite,
            surfaceContainerHighest = CitrusSurfaceVariant,
            outline = CitrusOutline,
            outlineVariant = CitrusSurfaceVariant,
            inverseSurface = CitrusTextPrimary,
            inverseOnSurface = PureWhite,
            inversePrimary = CitrusLime,
            error = BaseExam,
            onError = PureWhite,
            errorContainer = ClassicLightErrorContainer,
            onErrorContainer = ClassicLightOnErrorContainer
        )
    )

    val OceanDusk: AppThemeSpec = AppThemeSpec(
        id = AppThemeId.OCEAN_DUSK,
        isDark = true,
        usesSubjectNowCardTint = false,
        screenBg = OceanScreenBg,
        surfaceBg = OceanSurfaceBg,
        surfaceVariantBg = OceanSurfaceVariant,
        outlineColor = OceanOutline,
        textPrimary = OceanTextPrimary,
        textSecondary = OceanTextSecondary,
        primaryBtnBg = OceanCoral,
        primaryBtnFg = OceanOnCoral,
        selectedDayPillBg = OceanCoral,
        selectedDayPillFg = OceanOnCoral,
        todayRingColor = OceanCoral,
        dayDotColor = OceanCoral,
        linkAccentColor = OceanCoral,
        nowCardBg = OceanCoral,
        nowCardTitleColor = OceanOnCoral,
        nowCardSecondaryColor = OceanOnCoral.copy(alpha = 0.80f),
        nowCardBadgeBg = OceanOnCoral,
        nowCardBadgeTextColor = OceanCoral,
        nowCardProgressColor = OceanOnCoral,
        nowCardTrackColor = OceanOnCoral.copy(alpha = 0.20f),
        navPillBg = OceanSurfaceBg,
        navSelectedBg = OceanCoral,
        navSelectedFg = OceanOnCoral,
        navUnselectedFg = OceanTextSecondary,
        fabBg = OceanCoral,
        fabFg = OceanOnCoral,
        navScrimBase = OceanScreenBg,
        lectureAccent = OceanSoftBlue,
        practicalAccent = OceanSoftTeal,
        seminarAccent = OceanSoftPurple,
        examAccent = OceanSoftCoral,
        holidayAccent = OceanSoftAmber,
        personalAccent = OceanSoftPink,
        onCategoryAccent = OceanOnCoral,
        switchCheckedThumb = OceanOnCoral,
        switchCheckedTrack = OceanCoral,
        switchUncheckedThumb = OceanTextSecondary,
        switchUncheckedTrack = OceanSurfaceVariant,
        checkboxCheckedBg = OceanCoral,
        checkboxCheckmarkColor = OceanOnCoral,
        snackbarContainerColor = OceanSurfaceVariant,
        snackbarContentColor = OceanTextPrimary,
        snackbarActionColor = OceanCoral,
        errorColor = ClassicDarkError,
        onErrorColor = OceanScreenBg,
        errorContainerColor = ClassicDarkErrorContainer,
        onErrorContainerColor = ClassicDarkOnErrorContainer,
        overdueBg = OceanPersonalBg,
        overdueFg = OceanPersonalText,
        dueSoonBg = OceanMicroBg,
        dueSoonFg = OceanMicroText,
        urgencySafeBg = lerp(OceanScreenBg, BasePractical, 0.34f),
        urgencySafeFg = accessibleLightShade(BasePractical, lerp(OceanScreenBg, BasePractical, 0.34f), PureWhite),
        urgencySoonBg = lerp(OceanScreenBg, OceanSoftAmber, 0.30f),
        urgencySoonFg = accessibleLightShade(OceanSoftAmber, lerp(OceanScreenBg, OceanSoftAmber, 0.30f), PureWhite),
        urgencyUrgentBg = lerp(OceanScreenBg, OceanSoftCoral, 0.32f),
        urgencyUrgentFg = accessibleLightShade(OceanSoftCoral, lerp(OceanScreenBg, OceanSoftCoral, 0.32f), PureWhite),
        assessmentBadgeSafeBg = OceanBadgeBg,
        assessmentBadgeSafeFg = OceanUrgencySafeText,
        assessmentBadgeSoonBg = OceanBadgeBg,
        assessmentBadgeSoonFg = OceanUrgencySoonText,
        assessmentBadgeUrgentBg = OceanBadgeBg,
        assessmentBadgeUrgentFg = OceanUrgencyUrgentText,
        assessmentBadgePastBg = OceanBadgeBg,
        assessmentBadgePastFg = OceanUrgencyPastText,
        assessmentBadgeBorder = OceanBadgeBorder,
        subjectPalette = listOf(
            OceanMicroPair,
            OceanPharmPair,
            OceanPathPair,
            OceanForensicPair,
            OceanGenMedPair,
            OceanCommMedPair,
            OceanGenSurgPair,
            OceanObgPair,
            OceanAetcomPair,
            OceanPaedPair,
            OceanEntPair,
            OceanOphthPair
        ),
        faPalette = listOf(
            OceanExamPair,
            OceanPharmPair,
            OceanPathPair,
            OceanForensicPair,
            OceanGenMedPair,
            OceanCommMedPair,
            OceanMicroPair,
            OceanGenSurgPair,
            OceanObgPair,
            OceanAetcomPair,
            OceanPaedPair,
            OceanEntPair
        ),
        explicitColorPairs = OceanExplicitMap,
        neutralPair = OceanNeutralPair,
        examPair = OceanExamPair,
        holidayPair = OceanPathPair,
        personalPair = OceanPersonalPair,
        secondaryBlendTarget = OceanTextSecondary,
        darkTextFallback = OceanOnCoral,
        lightTextTarget = PureWhite,
        customContainerBlend = 0.30f,
        usesExplicitOrGeneratedPairs = true,
        materialColorScheme = darkColorScheme(
            primary = OceanCoral,
            onPrimary = OceanOnCoral,
            primaryContainer = OceanSurfaceVariant,
            onPrimaryContainer = OceanTextPrimary,
            secondary = OceanTextSecondary,
            onSecondary = OceanScreenBg,
            secondaryContainer = OceanSurfaceVariant,
            onSecondaryContainer = OceanTextPrimary,
            tertiary = OceanSoftTeal,
            onTertiary = OceanScreenBg,
            background = OceanScreenBg,
            onBackground = OceanTextPrimary,
            surface = OceanSurfaceBg,
            onSurface = OceanTextPrimary,
            surfaceVariant = OceanSurfaceVariant,
            onSurfaceVariant = OceanTextSecondary,
            surfaceContainerLowest = OceanScreenBg,
            surfaceContainerLow = OceanSurfaceBg,
            surfaceContainer = OceanSurfaceBg,
            surfaceContainerHigh = OceanSurfaceBg,
            surfaceContainerHighest = OceanSurfaceVariant,
            outline = OceanOutline,
            outlineVariant = OceanSurfaceVariant,
            inverseSurface = OceanTextPrimary,
            inverseOnSurface = OceanScreenBg,
            inversePrimary = OceanCoral,
            error = ClassicDarkError,
            onError = OceanScreenBg,
            errorContainer = ClassicDarkErrorContainer,
            onErrorContainer = ClassicDarkOnErrorContainer
        )
    )

    fun specFor(id: AppThemeId): AppThemeSpec = when (id) {
        AppThemeId.CLASSIC_LIGHT -> ClassicLight
        AppThemeId.CLASSIC_DARK -> ClassicDark
        AppThemeId.CITRUS_POP -> CitrusPop
        AppThemeId.OCEAN_DUSK -> OceanDusk
    }

    fun resolveActiveTheme(
        appearanceMode: AppearanceMode,
        lightThemeId: AppThemeId,
        darkThemeId: AppThemeId,
        isSystemDark: Boolean
    ): AppThemeSpec {
        val useDark = when (appearanceMode) {
            AppearanceMode.SYSTEM -> isSystemDark
            AppearanceMode.LIGHT -> false
            AppearanceMode.DARK -> true
        }
        val selectedId = if (useDark) {
            if (darkThemeId.isDark) darkThemeId else AppThemeId.CLASSIC_DARK
        } else {
            if (!lightThemeId.isDark) lightThemeId else AppThemeId.CLASSIC_LIGHT
        }
        return specFor(selectedId)
    }

    fun knownBaseColorForSubject(subject: String): Color? {
        val clean = subject.trim().lowercase()
        return when {
            clean == "microbiology" -> BASE_HEX_MICROBIOLOGY
            clean == "pharmacology" -> BASE_HEX_PHARMACOLOGY
            clean == "pathology" -> BASE_HEX_PATHOLOGY
            clean == "forensic medicine" -> BASE_HEX_FORENSIC
            clean == "general medicine" || clean == "medicine-1 posting" ||
                clean == "medicine-2 posting" || clean == "medicine posting" -> BASE_HEX_GEN_MED
            clean == "community medicine" || clean == "community medicine posting" -> BASE_HEX_COMM_MED
            clean == "general surgery" || clean == "surgery-1 posting" ||
                clean == "surgery-2 posting" || clean == "surgery posting" -> BASE_HEX_GEN_SURG
            clean == "obstetrics & gynaecology" || clean == "obstetrics and gynaecology" ||
                clean == "obg" || clean == "obg-1 posting" ||
                clean == "obg-2 posting" || clean == "obg posting" -> BASE_HEX_OBG
            clean == "aetcom" -> BASE_HEX_AETCOM
            clean == "paediatrics" || clean == "paediatrics posting" || clean == "pediatrics" -> BASE_HEX_PAEDIATRICS
            clean == "ent" || clean == "ent posting" -> BASE_HEX_ENT
            clean == "ophthalmology" || clean == "ophthalmology posting" -> BASE_HEX_OPHTHALMOLOGY
            clean == "exam" -> BASE_HEX_EXAM
            clean == "personal" -> BASE_HEX_PERSONAL
            else -> null
        }
    }

    fun isPostingSubject(subject: String): Boolean {
        return subject.trim().endsWith(" Posting", ignoreCase = true)
    }

    fun isPostingEvent(event: TimetableEvent): Boolean {
        return event.seriesId?.startsWith("posting|") == true || isPostingSubject(event.subject)
    }

    fun stableSubjectPaletteIndex(subject: String, paletteSize: Int): Int {
        if (paletteSize <= 1) return 0
        val clean = subject.trim().lowercase()
        var hash = 0x811c9dc5.toInt()
        for (ch in clean) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        return ((hash.toLong() and 0xFFFFFFFFL) % paletteSize.toLong()).toInt()
    }

    internal fun applyPostingDeepening(container: Color, textColor: Color): Color {
        var factor = 0.20f
        while (factor > 0f) {
            val candidate = lerp(container, textColor, factor)
            if (contrastRatio(textColor, candidate) >= 4.5) {
                return candidate
            }
            factor -= 0.02f
        }
        return container
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = maxOf(foreground.luminance(), background.luminance())
        val l2 = minOf(foreground.luminance(), background.luminance())
        return (l1 + 0.05) / (l2 + 0.05)
    }

    internal fun rgbToHsl(color: Color): FloatArray {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val l = (max + min) / 2f
        val s = if (delta <= 1e-6f) {
            0f
        } else {
            val denom = 1f - abs(2f * l - 1f)
            if (denom <= 1e-6f) 0f else (delta / denom).coerceIn(0f, 1f)
        }
        val h = if (delta <= 1e-6f) {
            0f
        } else {
            val raw = when (max) {
                r -> 60f * (((g - b) / delta) % 6f)
                g -> 60f * (((b - r) / delta) + 2f)
                else -> 60f * (((r - g) / delta) + 4f)
            }
            ((raw % 360f) + 360f) % 360f
        }
        return floatArrayOf(h, s, l)
    }

    internal fun hslToColor(hDeg: Float, s: Float, l: Float): Color {
        val h = ((hDeg % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val lum = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * lum - 1f)) * sat
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = lum - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f)
        )
    }

    internal fun generateHslPair(
        baseColor: Color,
        isDarkTheme: Boolean,
        neutralPair: ThemeEventPair
    ): ThemeEventPair {
        val (h, s, _) = rgbToHsl(baseColor)
        if (s < 0.15f) {
            return neutralPair
        }
        return if (!isDarkTheme) {
            // Citrus Pop generated pair: container = HSL(H, 100%, 78%), text = HSL(H, 70%, 18%)
            var containerL = 0.78f
            var textL = 0.18f
            var container = hslToColor(h, 1.0f, containerL)
            var text = hslToColor(h, 0.70f, textL)
            while (contrastRatio(text, container) < 4.5 && textL > 0.02f) {
                textL = (textL - 0.02f).coerceAtLeast(0.02f)
                text = hslToColor(h, 0.70f, textL)
            }
            while (contrastRatio(text, container) < 4.5 && containerL < 0.94f) {
                containerL = (containerL + 0.02f).coerceAtMost(0.94f)
                container = hslToColor(h, 1.0f, containerL)
            }
            ThemeEventPair(
                baseColor = baseColor,
                containerColor = container,
                titleColor = text,
                hue = h
            )
        } else {
            // Ocean Dusk generated pair: container = HSL(H, 45%, 17%), text = HSL(H, 90%, 82%)
            var containerL = 0.17f
            var textL = 0.82f
            var container = hslToColor(h, 0.45f, containerL)
            var text = hslToColor(h, 0.90f, textL)
            while (contrastRatio(text, container) < 4.5 && textL < 0.98f) {
                textL = (textL + 0.02f).coerceAtMost(0.98f)
                text = hslToColor(h, 0.90f, textL)
            }
            while (contrastRatio(text, container) < 4.5 && containerL > 0.06f) {
                containerL = (containerL - 0.02f).coerceAtLeast(0.06f)
                container = hslToColor(h, 0.45f, containerL)
            }
            ThemeEventPair(
                baseColor = text,
                containerColor = container,
                titleColor = text,
                hue = h
            )
        }
    }

    internal fun accessibleDarkBadgeBg(
        base: Color,
        textColor: Color
    ): Color {
        var factor = 0.05f
        while (factor <= 1.0f) {
            val candidate = lerp(base, ShadeInkDark, factor)
            if (contrastRatio(textColor, candidate) >= 4.5) {
                return candidate
            }
            factor += 0.05f
        }
        return ShadeInkDark
    }

    internal fun accessibleCircleBackground(
        base: Color,
        lightTarget: Color,
        minContrastWithWhite: Double = 5.5
    ): Color {
        if (contrastRatio(lightTarget, base) >= minContrastWithWhite) {
            return base
        }
        var factor = 0.05f
        while (factor <= 1.0f) {
            val candidate = lerp(base, ShadeInkDark, factor)
            if (contrastRatio(lightTarget, candidate) >= minContrastWithWhite) {
                return candidate
            }
            factor += 0.05f
        }
        return ShadeInkDark
    }

    internal fun accessibleDarkShade(
        base: Color,
        background: Color,
        darkTarget: Color,
        startFactor: Float = 0.35f
    ): Color {
        var factor = startFactor.coerceIn(0f, 1f)
        while (factor <= 1.0f) {
            val candidate = lerp(base, ShadeInkDark, factor)
            if (contrastRatio(candidate, background) >= 4.5) {
                return candidate
            }
            factor += 0.05f
        }
        return if (contrastRatio(darkTarget, background) >= contrastRatio(PureWhite, background)) {
            darkTarget
        } else {
            PureWhite
        }
    }

    internal fun accessibleLightShade(
        base: Color,
        background: Color,
        lightTarget: Color,
        startFactor: Float = 0.45f
    ): Color {
        var factor = startFactor.coerceIn(0f, 1f)
        while (factor <= 1.0f) {
            val candidate = lerp(base, lightTarget, factor)
            if (contrastRatio(candidate, background) >= 4.5) {
                return candidate
            }
            factor += 0.05f
        }
        return if (contrastRatio(lightTarget, background) >= contrastRatio(ShadeInkDark, background)) {
            lightTarget
        } else {
            ShadeInkDark
        }
    }
}

val LocalAppTheme = staticCompositionLocalOf<AppThemeSpec> { AppThemes.ClassicLight }

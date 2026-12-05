package io.github.introbird.classtrack.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalUse24HourFormat = compositionLocalOf { true }
val LocalAgendaStyle = compositionLocalOf { AgendaStyle.ICON_TIMELINE }
val LocalShowSubjectBanners = compositionLocalOf { false }

val HyperShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ClassTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeSpec: AppThemeSpec? = null,
    dynamicColor: Boolean = false,
    use24HourFormat: Boolean = true,
    agendaStyle: AgendaStyle = AgendaStyle.ICON_TIMELINE,
    showSubjectBanners: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Dynamic color is intentionally disabled across all ClassTrack themes
    @Suppress("UNUSED_VARIABLE")
    val unusedDynamicFlag = dynamicColor

    val resolvedTheme = themeSpec ?: if (darkTheme) AppThemes.ClassicDark else AppThemes.ClassicLight
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivityWindow()
            if (window != null) {
                val bgArgb = resolvedTheme.screenBg.toArgb()
                window.setBackgroundDrawable(ColorDrawable(bgArgb))
                window.decorView.setBackgroundColor(bgArgb)
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !resolvedTheme.isDark
                controller.isAppearanceLightNavigationBars = !resolvedTheme.isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalAppTheme provides resolvedTheme,
        LocalUse24HourFormat provides use24HourFormat,
        LocalAgendaStyle provides agendaStyle,
        LocalShowSubjectBanners provides showSubjectBanners
    ) {
        MaterialTheme(
            colorScheme = resolvedTheme.materialColorScheme,
            typography = Typography,
            shapes = HyperShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}

package io.github.introbird.classtrack.ui.theme

import android.content.SharedPreferences
import java.util.Locale

enum class AgendaStyle(
    val prefValue: String,
    val label: String,
    val subtitle: String
) {
    ICON_TIMELINE(
        prefValue = "icon_timeline",
        label = "Icon timeline",
        subtitle = "Subject circles on a rail"
    ),
    ACCENT_BAR(
        prefValue = "accent_bar",
        label = "Accent bar",
        subtitle = "Clean cards with colour bar"
    );

    companion object {
        fun fromPrefValue(raw: String?): AgendaStyle? {
            val clean = raw?.trim()?.lowercase(Locale.ENGLISH) ?: return null
            return entries.firstOrNull { it.prefValue == clean }
        }
    }
}

object AgendaStylePreference {
    const val KEY_AGENDA_STYLE = "agenda_style"
    const val KEY_LEGACY_SHOW_SUBJECT_ICONS = "show_subject_icons"

    fun resolveMigratedStyle(
        hasAgendaStyle: Boolean,
        storedAgendaStyleRaw: String?,
        hasLegacyShowIcons: Boolean,
        legacyShowIcons: Boolean
    ): AgendaStyle {
        if (hasAgendaStyle) {
            AgendaStyle.fromPrefValue(storedAgendaStyleRaw)?.let { return it }
        }
        if (hasLegacyShowIcons) {
            return if (legacyShowIcons) AgendaStyle.ICON_TIMELINE else AgendaStyle.ACCENT_BAR
        }
        return AgendaStyle.ICON_TIMELINE
    }

    fun readAndMigrateOnce(prefs: SharedPreferences): AgendaStyle {
        val hasAgendaStyle = prefs.contains(KEY_AGENDA_STYLE)
        val raw = if (hasAgendaStyle) prefs.getString(KEY_AGENDA_STYLE, null) else null
        val parsedExisting = AgendaStyle.fromPrefValue(raw)
        if (hasAgendaStyle && parsedExisting != null) {
            return parsedExisting
        }

        val hasLegacy = prefs.contains(KEY_LEGACY_SHOW_SUBJECT_ICONS)
        val legacyValue = if (hasLegacy) prefs.getBoolean(KEY_LEGACY_SHOW_SUBJECT_ICONS, true) else true
        val resolved = resolveMigratedStyle(
            hasAgendaStyle = hasAgendaStyle,
            storedAgendaStyleRaw = raw,
            hasLegacyShowIcons = hasLegacy,
            legacyShowIcons = legacyValue
        )
        prefs.edit().apply {
            putString(KEY_AGENDA_STYLE, resolved.prefValue)
            if (hasLegacy) {
                remove(KEY_LEGACY_SHOW_SUBJECT_ICONS)
            }
        }.apply()
        return resolved
    }

    fun write(prefs: SharedPreferences, style: AgendaStyle) {
        prefs.edit().apply {
            putString(KEY_AGENDA_STYLE, style.prefValue)
            remove(KEY_LEGACY_SHOW_SUBJECT_ICONS)
        }.apply()
    }
}

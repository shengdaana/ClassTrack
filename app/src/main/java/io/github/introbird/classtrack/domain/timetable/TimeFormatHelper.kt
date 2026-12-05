package io.github.introbird.classtrack.domain.timetable

import android.content.Context
import android.text.format.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TimeDisplayFormat(
    val prefValue: String,
    val label: String
) {
    FOLLOW_SYSTEM("system", "Follow system"),
    HOURS_12("12h", "12-hour"),
    HOURS_24("24h", "24-hour");

    companion object {
        fun fromPrefValue(raw: String?): TimeDisplayFormat {
            val clean = raw?.trim()?.lowercase(Locale.ENGLISH) ?: return FOLLOW_SYSTEM
            return entries.firstOrNull { it.prefValue == clean } ?: FOLLOW_SYSTEM
        }
    }
}

object TimeFormatHelper {

    private const val PREFS_SETTINGS = "student_utility_prefs"
    const val KEY_TIME_DISPLAY_FORMAT = "time_display_format"

    private val inputFormatters = listOf(
        DateTimeFormatter.ofPattern("H:mm", Locale.US),
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    )
    private val out24 = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val out12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun readPreference(context: Context): TimeDisplayFormat {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        return TimeDisplayFormat.fromPrefValue(prefs.getString(KEY_TIME_DISPLAY_FORMAT, null))
    }

    fun resolveUse24Hour(context: Context, format: TimeDisplayFormat): Boolean {
        return when (format) {
            TimeDisplayFormat.HOURS_24 -> true
            TimeDisplayFormat.HOURS_12 -> false
            TimeDisplayFormat.FOLLOW_SYSTEM -> DateFormat.is24HourFormat(context)
        }
    }

    fun resolveUse24Hour(context: Context): Boolean {
        return resolveUse24Hour(context, readPreference(context))
    }

    fun parseLocalTime(rawTime: String): LocalTime? {
        val trimmed = rawTime.trim()
        if (trimmed.isEmpty()) return null
        for (formatter in inputFormatters) {
            val parsed = runCatching { LocalTime.parse(trimmed, formatter) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun formatTime(rawTime: String, use24Hour: Boolean): String {
        val parsed = parseLocalTime(rawTime) ?: return rawTime.trim()
        return parsed.format(if (use24Hour) out24 else out12)
    }

    fun formatCompactGridTime(rawTime: String, use24Hour: Boolean): String {
        val parsed = parseLocalTime(rawTime) ?: return rawTime.trim()
        return if (use24Hour) {
            parsed.format(out24)
        } else {
            val formatted = parsed.format(out12)
            val spaceIdx = formatted.indexOf(' ')
            if (spaceIdx > 0) {
                formatted.substring(0, spaceIdx) + "\n" + formatted.substring(spaceIdx + 1)
            } else {
                formatted
            }
        }
    }

    fun formatTimeRange(
        startTime: String,
        endTime: String,
        use24Hour: Boolean,
        separator: String = " - "
    ): String {
        return "${formatTime(startTime, use24Hour)}$separator${formatTime(endTime, use24Hour)}"
    }

    fun formatCompactTimeRange(
        startTime: String,
        endTime: String?,
        use24Hour: Boolean,
        separator: String = " – "
    ): String {
        val cleanStart = startTime.trim()
        val cleanEnd = endTime?.trim().orEmpty()
        if (cleanEnd.isEmpty()) {
            return if (cleanStart.isEmpty()) "" else formatTime(cleanStart, use24Hour)
        }
        val parsedStart = parseLocalTime(cleanStart)
        val parsedEnd = parseLocalTime(cleanEnd)
        if (parsedStart == null || parsedEnd == null) {
            val formattedStart = formatTime(cleanStart, use24Hour)
            val formattedEnd = formatTime(cleanEnd, use24Hour)
            return if (formattedEnd.isEmpty()) formattedStart else "$formattedStart$separator$formattedEnd"
        }
        if (use24Hour) {
            return "${parsedStart.format(out24)}$separator${parsedEnd.format(out24)}"
        }
        val startFull = parsedStart.format(out12)
        val endFull = parsedEnd.format(out12)
        val startParts = startFull.split(' ')
        val endParts = endFull.split(' ')
        return if (startParts.size == 2 && endParts.size == 2 && startParts[1] == endParts[1]) {
            "${startParts[0]}$separator${endParts[0]} ${endParts[1]}"
        } else {
            "$startFull$separator$endFull"
        }
    }

    fun formatInstantTime(
        epochMillis: Long,
        use24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val time = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
        return time.format(if (use24Hour) out24 else out12)
    }

    fun formatInstantDateTime(
        epochMillis: Long,
        use24Hour: Boolean,
        includeYear: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val datePattern = if (includeYear) "d MMM yyyy" else "d MMM"
        val datePart = zdt.format(DateTimeFormatter.ofPattern(datePattern, Locale.ENGLISH))
        val timePart = zdt.toLocalTime().format(if (use24Hour) out24 else out12)
        return "$datePart, $timePart"
    }

    fun formatRelativeDateTime(
        epochMillis: Long,
        use24Hour: Boolean,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val dayText = when (zdt.toLocalDate()) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            else -> zdt.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
        }
        val timePart = zdt.toLocalTime().format(if (use24Hour) out24 else out12)
        return "$dayText, $timePart"
    }
}

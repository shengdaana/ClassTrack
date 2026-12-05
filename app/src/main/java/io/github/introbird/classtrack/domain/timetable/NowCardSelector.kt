package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

sealed class NowCardState {
    data object Hidden : NowCardState()

    data class InProgress(
        val event: TimetableEvent,
        val remainingMinutes: Int,
        val progress: Float
    ) : NowCardState()

    data class UpNext(
        val event: TimetableEvent,
        val minutesUntilStart: Int
    ) : NowCardState()

    data object DoneForToday : NowCardState()
}

object NowCardSelector {

    fun isEligibleAcademicEvent(event: TimetableEvent): Boolean {
        if (event.isCancelled) return false
        if (EventTagHelper.isTaggedEvent(event)) return true
        return event.eventType != EventType.HOLIDAY && event.eventType != EventType.PERSONAL
    }

    fun formatDuration(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        if (clamped <= 60) return "$clamped min"
        val hours = clamped / 60
        val mins = clamped % 60
        return if (mins == 0) "$hours hr" else "$hours hr $mins min"
    }

    fun select(
        selectedDate: LocalDate,
        events: List<TimetableEvent>,
        nowDateTime: ZonedDateTime,
        holidays: List<AcademicHoliday> = emptyList(),
        showScheduledOnNoClassDays: Boolean = false,
        suppressedEventIds: Set<String> = emptySet()
    ): NowCardState {
        val today = nowDateTime.toLocalDate()
        if (selectedDate != today) return NowCardState.Hidden

        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val currentMinutes = nowDateTime.hour * 60 + nowDateTime.minute
        val isTodayNoClass = todayIso in NoClassVisibilityHelper.universityNoClassDates(holidays)

        val validAcademicToday = events.mapNotNull { event ->
            if (event.date.trim() != todayIso) return@mapNotNull null
            if (event.id in suppressedEventIds) return@mapNotNull null
            if (!isEligibleAcademicEvent(event)) return@mapNotNull null
            if (isTodayNoClass && !showScheduledOnNoClassDays && NoClassVisibilityHelper.isSuppressedOnNoClassDay(event)) {
                return@mapNotNull null
            }
            val startMin = ConflictDetector.parseMinutes(event.startTime)
            val endMin = ConflictDetector.parseMinutes(event.endTime)
            if (startMin < 0 || endMin <= startMin) return@mapNotNull null
            Triple(event, startMin, endMin)
        }

        if (validAcademicToday.isEmpty()) {
            return NowCardState.Hidden
        }

        val activeMatch = validAcademicToday
            .filter { (_, startMin, endMin) -> startMin <= currentMinutes && currentMinutes < endMin }
            .maxWithOrNull(
                compareBy<Triple<TimetableEvent, Int, Int>> { it.second }
                    .thenBy { it.third }
                    .thenBy { it.first.id }
            )

        if (activeMatch != null) {
            val (event, startMin, endMin) = activeMatch
            val duration = (endMin - startMin).coerceAtLeast(1)
            val elapsed = (currentMinutes - startMin).coerceAtLeast(0)
            val remaining = (endMin - currentMinutes).coerceAtLeast(0)
            val progress = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            return NowCardState.InProgress(
                event = event,
                remainingMinutes = remaining,
                progress = progress
            )
        }

        val nextMatch = validAcademicToday
            .filter { (_, startMin, _) -> startMin > currentMinutes }
            .minWithOrNull(
                compareBy<Triple<TimetableEvent, Int, Int>> { it.second }
                    .thenBy { it.third }
                    .thenBy { it.first.id }
            )

        if (nextMatch != null) {
            val (event, startMin, _) = nextMatch
            val minutesUntil = (startMin - currentMinutes).coerceAtLeast(0)
            return NowCardState.UpNext(
                event = event,
                minutesUntilStart = minutesUntil
            )
        }

        return NowCardState.DoneForToday
    }
}

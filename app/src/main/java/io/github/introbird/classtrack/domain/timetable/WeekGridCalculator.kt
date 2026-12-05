package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class TimeSlotRow(
    val startTime: String,
    val endTime: String
)

data class WeekGridModel(
    val weekStart: LocalDate,
    val days: List<LocalDate>,
    val slots: List<TimeSlotRow>,
    val cells: Map<Pair<LocalDate, TimeSlotRow>, List<TimetableEvent>>,
    val eventsByDate: Map<LocalDate, List<TimetableEvent>>,
    val holidaysByDate: Map<LocalDate, AcademicHoliday>
)

object WeekGridCalculator {

    fun filterEvents(
        events: List<TimetableEvent>,
        showCancelledEvents: Boolean,
        selectedEventTypeFilter: EventType?,
        searchQuery: String
    ): List<TimetableEvent> {
        return events.filter { event ->
            (showCancelledEvents || !event.isCancelled) &&
                (selectedEventTypeFilter == null || event.eventType == selectedEventTypeFilter) &&
                (searchQuery.isBlank() ||
                    event.subject.contains(searchQuery, ignoreCase = true) ||
                    (event.topic?.contains(searchQuery, ignoreCase = true) == true) ||
                    (event.faculty?.contains(searchQuery, ignoreCase = true) == true) ||
                    (event.venue?.contains(searchQuery, ignoreCase = true) == true))
        }
    }

    fun buildWeekGridModel(
        selectedDate: LocalDate,
        allEvents: List<TimetableEvent>,
        holidays: List<AcademicHoliday>,
        showCancelledEvents: Boolean = true,
        selectedEventTypeFilter: EventType? = null,
        searchQuery: String = "",
        showScheduledOnNoClassDays: Boolean = false
    ): WeekGridModel {
        val monday = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)

        val visibilityFiltered = NoClassVisibilityHelper.filterVisibleEvents(
            events = allEvents,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
        val filteredAll = filterEvents(
            events = visibilityFiltered,
            showCancelledEvents = showCancelledEvents,
            selectedEventTypeFilter = selectedEventTypeFilter,
            searchQuery = searchQuery
        )

        val eventsByDate = mutableMapOf<LocalDate, MutableList<TimetableEvent>>()
        for (event in filteredAll) {
            val parsedDate = parseLocalDateOrNull(event.date) ?: continue
            if (!parsedDate.isBefore(monday) && !parsedDate.isAfter(sunday)) {
                eventsByDate.getOrPut(parsedDate) { mutableListOf() }.add(event)
            }
        }

        val sortedEventsByDate = eventsByDate.mapValues { (_, list) ->
            list.sortedWith(
                compareBy<TimetableEvent> { parseTimeSortKey(it.startTime) }
                    .thenBy { parseTimeSortKey(it.endTime) }
                    .thenBy { it.isCancelled }
                    .thenBy { it.subject }
            )
        }

        val hasSundayEvents = sortedEventsByDate[sunday].orEmpty().isNotEmpty()
        val days = if (hasSundayEvents) {
            (0L..6L).map { monday.plusDays(it) }
        } else {
            (0L..5L).map { monday.plusDays(it) }
        }

        val weekEvents = days.flatMap { day -> sortedEventsByDate[day].orEmpty() }
        val slots = weekEvents
            .map { TimeSlotRow(it.startTime.trim(), it.endTime.trim()) }
            .distinct()
            .sortedWith(
                compareBy<TimeSlotRow> { parseTimeSortKey(it.startTime) }
                    .thenBy { it.startTime }
                    .thenBy { parseTimeSortKey(it.endTime) }
                    .thenBy { it.endTime }
            )

        val cells = weekEvents.groupBy { event ->
            val date = LocalDate.parse(event.date)
            val slot = TimeSlotRow(event.startTime.trim(), event.endTime.trim())
            date to slot
        }.mapValues { (_, list) ->
            list.sortedWith(
                compareBy<TimetableEvent> { it.isCancelled }
                    .thenBy { it.createdAt }
                    .thenBy { it.subject }
            )
        }

        val holidaysByDate = mutableMapOf<LocalDate, AcademicHoliday>()
        for (holiday in holidays) {
            val parsedDate = parseLocalDateOrNull(holiday.date) ?: continue
            if (!parsedDate.isBefore(monday) && !parsedDate.isAfter(sunday)) {
                holidaysByDate.putIfAbsent(parsedDate, holiday)
            }
        }

        return WeekGridModel(
            weekStart = monday,
            days = days,
            slots = slots,
            cells = cells,
            eventsByDate = sortedEventsByDate,
            holidaysByDate = holidaysByDate
        )
    }

    fun formatWeekRangeSubtitle(days: List<LocalDate>): String {
        val first = days.firstOrNull() ?: return ""
        val last = days.lastOrNull() ?: return ""
        val monthYearFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
        val monthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
        val fullFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

        return when {
            first.year == last.year && first.month == last.month ->
                "${first.dayOfMonth} - ${last.dayOfMonth} ${last.format(monthYearFormatter)}"
            first.year == last.year ->
                "${first.dayOfMonth} ${first.format(monthFormatter)} - ${last.dayOfMonth} ${last.format(monthYearFormatter)}"
            else ->
                "${first.format(fullFormatter)} - ${last.format(fullFormatter)}"
        }
    }

    private fun parseLocalDateOrNull(raw: String): LocalDate? {
        return try {
            LocalDate.parse(raw.trim())
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTimeSortKey(time: String): Int {
        val minutes = ConflictDetector.parseMinutes(time)
        return if (minutes >= 0) minutes else Int.MAX_VALUE
    }
}

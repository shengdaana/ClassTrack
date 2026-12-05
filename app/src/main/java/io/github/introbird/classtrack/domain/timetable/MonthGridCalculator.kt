package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class MonthGridCell(
    val date: LocalDate,
    val isCurrentMonth: Boolean,
    val dayEvents: List<TimetableEvent>,
    val holiday: AcademicHoliday?
)

object MonthGridCalculator {

    fun filterEvents(
        events: List<TimetableEvent>,
        showCancelledEvents: Boolean,
        selectedEventTypeFilter: EventType?,
        searchQuery: String
    ): List<TimetableEvent> {
        val trimmedQuery = searchQuery.trim()
        return events.filter { event ->
            (showCancelledEvents || !event.isCancelled) &&
                (selectedEventTypeFilter == null || event.eventType == selectedEventTypeFilter) &&
                (trimmedQuery.isBlank() ||
                    event.subject.contains(trimmedQuery, ignoreCase = true) ||
                    (event.topic?.contains(trimmedQuery, ignoreCase = true) == true) ||
                    (event.faculty?.contains(trimmedQuery, ignoreCase = true) == true) ||
                    (event.venue?.contains(trimmedQuery, ignoreCase = true) == true))
        }
    }

    fun buildMonthGrid(
        month: YearMonth,
        allEvents: List<TimetableEvent>,
        holidays: List<AcademicHoliday>,
        showCancelledEvents: Boolean,
        selectedEventTypeFilter: EventType?,
        searchQuery: String,
        showScheduledOnNoClassDays: Boolean = false
    ): List<List<MonthGridCell>> {
        val visibilityFiltered = NoClassVisibilityHelper.filterVisibleEvents(
            events = allEvents,
            holidays = holidays,
            showScheduledOnNoClassDays = showScheduledOnNoClassDays
        )
        val filteredEvents = filterEvents(
            events = visibilityFiltered,
            showCancelledEvents = showCancelledEvents,
            selectedEventTypeFilter = selectedEventTypeFilter,
            searchQuery = searchQuery
        )
        val eventsByDate = filteredEvents.groupBy { it.date }
            .mapValues { (_, list) -> list.sortedBy { it.startTime } }
        val holidaysByDate = holidays.associateBy { it.date }

        val firstOfMonth = month.atDay(1)
        val daysBefore = (firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
        val gridStart = firstOfMonth.minusDays(daysBefore.toLong())

        val lastOfMonth = month.atEndOfMonth()
        val daysAfter = (DayOfWeek.SUNDAY.value - lastOfMonth.dayOfWeek.value + 7) % 7
        val gridEnd = lastOfMonth.plusDays(daysAfter.toLong())

        val allCells = mutableListOf<MonthGridCell>()
        var cursor = gridStart
        while (!cursor.isAfter(gridEnd)) {
            val iso = cursor.format(DateTimeFormatter.ISO_LOCAL_DATE)
            allCells.add(
                MonthGridCell(
                    date = cursor,
                    isCurrentMonth = YearMonth.from(cursor) == month,
                    dayEvents = eventsByDate[iso].orEmpty(),
                    holiday = holidaysByDate[iso]
                )
            )
            cursor = cursor.plusDays(1)
        }

        return allCells.chunked(7)
    }
}

package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.HolidayType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec

object NoClassVisibilityHelper {

    fun isUniversityNoClassHoliday(holiday: AcademicHoliday?): Boolean {
        return holiday != null && holiday.holidayType == HolidayType.UNIVERSITY
    }

    fun universityNoClassDates(holidays: List<AcademicHoliday>): Set<String> {
        return holidays
            .filter { it.holidayType == HolidayType.UNIVERSITY }
            .mapTo(mutableSetOf()) { it.date.trim() }
    }

    fun isSuppressedOnNoClassDay(event: TimetableEvent): Boolean {
        if (FaTopicCodec.isFaEvent(event)) return false
        if (EventTagHelper.isTaggedEvent(event)) return false
        return when (event.eventType) {
            EventType.LECTURE, EventType.PRACTICAL, EventType.SEMINAR -> true
            EventType.EXAM, EventType.PERSONAL, EventType.HOLIDAY -> false
        }
    }

    fun filterVisibleEvents(
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday>,
        showScheduledOnNoClassDays: Boolean
    ): List<TimetableEvent> {
        if (showScheduledOnNoClassDays) return events
        val noClassDates = universityNoClassDates(holidays)
        if (noClassDates.isEmpty()) return events
        return events.filter { event ->
            event.date.trim() !in noClassDates || !isSuppressedOnNoClassDay(event)
        }
    }
}

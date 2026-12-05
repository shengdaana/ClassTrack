package io.github.introbird.classtrack.domain.conflict

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.data.repository.EventRepository
import io.github.introbird.classtrack.data.repository.HolidayRepository
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import kotlinx.coroutines.flow.first

class ConflictDetector(
    private val eventRepository: EventRepository,
    private val holidayRepository: HolidayRepository
) {
    data class Conflict(
        val type: ConflictType,
        val newEvent: TimetableEvent,
        val existingEvent: TimetableEvent? = null,
        val holiday: AcademicHoliday? = null,
        val message: String
    )

    enum class ConflictType {
        TIME_OVERLAP,           // Two events at same time
        EVENT_ON_HOLIDAY,       // Event scheduled during holiday
        INVALID_TIME,           // endTime <= startTime
        INVALID_DATE,           // Malformed date
        DUPLICATE_EVENT         // Same event imported twice
    }

    suspend fun detectConflicts(newEvents: List<TimetableEvent>): List<Conflict> {
        val conflicts = mutableListOf<Conflict>()
        val validDates = newEvents.mapNotNull { it.date.takeIf { d -> isValidDate(d) } }
        val existingEvents = if (validDates.isNotEmpty()) {
            val minDate = validDates.min()
            val maxDate = validDates.max()
            eventRepository.getEventsByDateRange(minDate, maxDate).first()
        } else {
            emptyList()
        }
        val holidays = holidayRepository.getAllHolidays().first()

        val existingByDate = existingEvents
            .filter { !it.isCancelled && it.originSource != FaTopicCodec.ORIGIN_FA_FEED }
            .groupBy { it.date }
        val holidaysByDate = holidays.associateBy { it.date }
        val seenBatchKeys = mutableSetOf<String>()

        for (newEvent in newEvents) {
            // Check 1: Invalid date format
            if (!isValidDate(newEvent.date)) {
                conflicts.add(
                    Conflict(
                        type = ConflictType.INVALID_DATE,
                        newEvent = newEvent,
                        message = "Invalid date format '${newEvent.date}' (expected YYYY-MM-DD)"
                    )
                )
                continue
            }

            // Check 2: Invalid time range
            val startMin = parseMinutes(newEvent.startTime)
            val endMin = parseMinutes(newEvent.endTime)
            if (startMin == -1 || endMin == -1 || endMin <= startMin) {
                conflicts.add(
                    Conflict(
                        type = ConflictType.INVALID_TIME,
                        newEvent = newEvent,
                        message = "Event ends before or at start time: ${newEvent.startTime} - ${newEvent.endTime}"
                    )
                )
                continue
            }

            if (newEvent.originSource == FaTopicCodec.ORIGIN_FA_FEED) {
                continue
            }

            // Check 3: Event on holiday
            val dayHoliday = holidaysByDate[newEvent.date]
            if (dayHoliday != null && newEvent.eventType != EventType.HOLIDAY) {
                conflicts.add(
                    Conflict(
                        type = ConflictType.EVENT_ON_HOLIDAY,
                        newEvent = newEvent,
                        holiday = dayHoliday,
                        message = "Scheduled on holiday '${dayHoliday.holidayName}' (${dayHoliday.date})"
                    )
                )
            }

            // Check 4: Time overlap with existing database events on the same date
            val dayExisting = existingByDate[newEvent.date] ?: emptyList()
            val overlappingEvent = dayExisting.find { existing ->
                existing.id != newEvent.id &&
                        timesOverlap(existing.startTime, existing.endTime, newEvent.startTime, newEvent.endTime)
            }
            if (overlappingEvent != null) {
                conflicts.add(
                    Conflict(
                        type = ConflictType.TIME_OVERLAP,
                        newEvent = newEvent,
                        existingEvent = overlappingEvent,
                        message = "Overlaps with existing '${overlappingEvent.subject}' (${overlappingEvent.startTime} - ${overlappingEvent.endTime})"
                    )
                )
            }

            // Check 5: Duplicate in the same import batch
            val batchKey = "${newEvent.date}|${newEvent.startTime}|${newEvent.endTime}|${newEvent.subject.trim().lowercase()}"
            if (!seenBatchKeys.add(batchKey)) {
                conflicts.add(
                    Conflict(
                        type = ConflictType.DUPLICATE_EVENT,
                        newEvent = newEvent,
                        message = "Duplicate event in batch: '${newEvent.subject}' at ${newEvent.startTime}"
                    )
                )
            }
        }

        return conflicts
    }

    suspend fun checkSingleEvent(
        event: TimetableEvent,
        excludeEventId: String? = null
    ): List<Conflict> {
        val conflicts = mutableListOf<Conflict>()
        val existingEvents = eventRepository.getAllActiveEvents().first()
        val holidays = holidayRepository.getAllHolidays().first()

        val startMin = parseMinutes(event.startTime)
        val endMin = parseMinutes(event.endTime)
        if (startMin == -1 || endMin == -1 || endMin <= startMin) {
            conflicts.add(
                Conflict(
                    type = ConflictType.INVALID_TIME,
                    newEvent = event,
                    message = "End time must be after start time"
                )
            )
        }

        if (event.originSource == FaTopicCodec.ORIGIN_FA_FEED) {
            return conflicts
        }

        val dayHoliday = holidays.find { it.date == event.date }
        if (dayHoliday != null && event.eventType != EventType.HOLIDAY) {
            conflicts.add(
                Conflict(
                    type = ConflictType.EVENT_ON_HOLIDAY,
                    newEvent = event,
                    holiday = dayHoliday,
                    message = "Warning: ${dayHoliday.holidayName} is marked on ${dayHoliday.date}"
                )
            )
        }

        val overlap = existingEvents.find { existing ->
            existing.id != excludeEventId &&
                    existing.originSource != FaTopicCodec.ORIGIN_FA_FEED &&
                    existing.date == event.date &&
                    !existing.isCancelled &&
                    timesOverlap(existing.startTime, existing.endTime, event.startTime, event.endTime)
        }
        if (overlap != null) {
            conflicts.add(
                Conflict(
                    type = ConflictType.TIME_OVERLAP,
                    newEvent = event,
                    existingEvent = overlap,
                    message = "Overlaps with '${overlap.subject}' (${overlap.startTime} - ${overlap.endTime})"
                )
            )
        }

        return conflicts
    }

    companion object {
        fun timesOverlap(start1: String, end1: String, start2: String, end2: String): Boolean {
            val s1 = parseMinutes(start1)
            val e1 = parseMinutes(end1)
            val s2 = parseMinutes(start2)
            val e2 = parseMinutes(end2)
            if (s1 == -1 || e1 == -1 || s2 == -1 || e2 == -1) return false
            return s1 < e2 && s2 < e1
        }

        fun parseMinutes(timeStr: String): Int {
            return try {
                val clean = timeStr.trim()
                val parts = clean.split(":")
                if (parts.size >= 2) {
                    val hour = parts[0].toInt()
                    val minute = parts[1].toInt()
                    hour * 60 + minute
                } else -1
            } catch (_: Exception) {
                -1
            }
        }

        fun isValidDate(dateStr: String): Boolean {
            return try {
                val parts = dateStr.trim().split("-")
                if (parts.size != 3) return false
                val year = parts[0].toInt()
                val month = parts[1].toInt()
                val day = parts[2].toInt()
                year in 2000..2100 && month in 1..12 && day in 1..31
            } catch (_: Exception) {
                false
            }
        }
    }
}

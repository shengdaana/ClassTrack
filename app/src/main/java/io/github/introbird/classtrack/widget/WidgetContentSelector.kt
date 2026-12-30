package io.github.introbird.classtrack.widget

import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.domain.common.AssessmentUrgencyHelper
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.timetable.NoClassVisibilityHelper
import io.github.introbird.classtrack.domain.timetable.NowCardSelector
import io.github.introbird.classtrack.domain.timetable.NowCardState
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

sealed class WidgetState {
    data class InProgress(
        val event: TimetableEvent,
        val remainingText: String,
        val progress: Float,
        val upcoming: List<TimetableEvent>
    ) : WidgetState()

    data class UpNext(
        val event: TimetableEvent,
        val startsInText: String,
        val upcoming: List<TimetableEvent>
    ) : WidgetState()

    data object DoneForToday : WidgetState()

    data object NoClassesToday : WidgetState()
}

data class TodayWidgetData(
    val statusBadge: String,
    val title: String,
    val subtitle: String,
    val totalClassesToday: Int,
    val doneClassesToday: Int,
    val activeSegmentIndex: Int?
)

data class DueSoonWidgetRow(
    val assignmentId: String,
    val subject: String,
    val text: String,
    val dueLabel: String,
    val isUrgent: Boolean
)

data class DueSoonWidgetData(
    val pendingCount: Int,
    val items: List<DueSoonWidgetRow>
)

data class ExamCountdownWidgetData(
    val hasAssessment: Boolean,
    val daysNumberOrWord: String,
    val daysUnitLabel: String?,
    val title: String,
    val dateTimeLine: String,
    val eventId: String? = null,
    val subject: String = "",
    val urgency: AssessmentUrgency? = null
)

object WidgetContentSelector {

    private data class TimedEvent(
        val event: TimetableEvent,
        val startMinutes: Int,
        val endMinutes: Int
    )

    fun selectTodayWidget(
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday> = emptyList(),
        nowDateTime: ZonedDateTime = ZonedDateTime.now(),
        use24Hour: Boolean = true
    ): TodayWidgetData {
        val today = nowDateTime.toLocalDate()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val currentMinutes = nowDateTime.hour * 60 + nowDateTime.minute

        val timedToday = eligibleEventsForDate(
            events = events,
            holidays = holidays,
            dateIso = todayIso
        )
        val totalToday = timedToday.size
        val doneToday = timedToday.count { currentMinutes >= it.endMinutes }
        val tomorrowIso = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val tomorrowFirst = eligibleEventsForDate(events, holidays, tomorrowIso).firstOrNull()?.event

        val nowState = NowCardSelector.select(
            selectedDate = today,
            events = timedToday.map { it.event },
            nowDateTime = nowDateTime,
            holidays = holidays
        )

        return when (nowState) {
            is NowCardState.InProgress -> {
                val activeIdx = timedToday.indexOfFirst { it.event.id == nowState.event.id }
                    .takeIf { it >= 0 }
                TodayWidgetData(
                    statusBadge = "Now · ${NowCardSelector.formatDuration(nowState.remainingMinutes)} left",
                    title = nowState.event.subject,
                    subtitle = TimeFormatHelper.formatTimeRange(
                        nowState.event.startTime,
                        nowState.event.endTime,
                        use24Hour
                    ),
                    totalClassesToday = totalToday,
                    doneClassesToday = doneToday,
                    activeSegmentIndex = activeIdx
                )
            }

            is NowCardState.UpNext -> {
                TodayWidgetData(
                    statusBadge = "Up next · in ${NowCardSelector.formatDuration(nowState.minutesUntilStart)}",
                    title = nowState.event.subject,
                    subtitle = TimeFormatHelper.formatTimeRange(
                        nowState.event.startTime,
                        nowState.event.endTime,
                        use24Hour
                    ),
                    totalClassesToday = totalToday,
                    doneClassesToday = doneToday,
                    activeSegmentIndex = null
                )
            }

            NowCardState.DoneForToday -> {
                val tomorrowLine = tomorrowFirst?.let {
                    "Tomorrow · ${it.subject} · ${TimeFormatHelper.formatTime(it.startTime, use24Hour)}"
                } ?: "No classes tomorrow"
                TodayWidgetData(
                    statusBadge = "Today",
                    title = "Done for today",
                    subtitle = tomorrowLine,
                    totalClassesToday = totalToday,
                    doneClassesToday = totalToday,
                    activeSegmentIndex = null
                )
            }

            NowCardState.Hidden -> {
                val tomorrowLine = tomorrowFirst?.let {
                    "Tomorrow · ${it.subject} · ${TimeFormatHelper.formatTime(it.startTime, use24Hour)}"
                } ?: "Tap to open schedule"
                TodayWidgetData(
                    statusBadge = "Today",
                    title = "No classes today",
                    subtitle = tomorrowLine,
                    totalClassesToday = 0,
                    doneClassesToday = 0,
                    activeSegmentIndex = null
                )
            }
        }
    }

    fun selectDueSoonWidget(
        assignments: List<AssignmentItem>,
        today: LocalDate = LocalDate.now()
    ): DueSoonWidgetData {
        val pending = assignments.filter { !it.isDone }
        val sorted = pending.sortedWith(
            compareBy<AssignmentItem> { parseDateOrNull(it.deadline) ?: LocalDate.MAX }
                .thenBy { parseDateOrNull(it.date) ?: LocalDate.MAX }
                .thenBy { it.id }
        )
        val rows = sorted.take(3).map { item ->
            val dueDate = parseDateOrNull(item.deadline)
            val (dueLabel, isUrgent) = if (dueDate == null) {
                "No due date" to false
            } else {
                val days = ChronoUnit.DAYS.between(today, dueDate)
                when {
                    days < 0L -> "Overdue" to true
                    days == 0L -> "Today" to true
                    days == 1L -> "Tomorrow" to false
                    else -> "In ${days}d" to false
                }
            }
            DueSoonWidgetRow(
                assignmentId = item.id,
                subject = item.subject,
                text = item.text,
                dueLabel = dueLabel,
                isUrgent = isUrgent
            )
        }
        return DueSoonWidgetData(
            pendingCount = pending.size,
            items = rows
        )
    }

    fun selectExamCountdownWidget(
        events: List<TimetableEvent>,
        today: LocalDate = LocalDate.now(),
        use24Hour: Boolean = true
    ): ExamCountdownWidgetData {
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nextExam = events
            .asSequence()
            .filter { event ->
                !event.isCancelled &&
                    (event.eventType == EventType.EXAM || FaTopicCodec.isFaEvent(event)) &&
                    event.date.trim() >= todayIso
            }
            .sortedWith(compareBy<TimetableEvent> { it.date.trim() }.thenBy { it.startTime }.thenBy { it.id })
            .firstOrNull()

        if (nextExam == null) {
            return ExamCountdownWidgetData(
                hasAssessment = false,
                daysNumberOrWord = "",
                daysUnitLabel = null,
                title = "",
                dateTimeLine = ""
            )
        }

        val parsedDate = parseDateOrNull(nextExam.date) ?: today
        val urgencyInfo = AssessmentUrgencyHelper.classify(
            eventDateIso = nextExam.date,
            startTime = nextExam.startTime,
            endTime = nextExam.endTime,
            nowDate = today
        )
        val daysLeft = ChronoUnit.DAYS.between(today, parsedDate).coerceAtLeast(0L)
        val (daysWord, unitLabel) = when (daysLeft) {
            0L -> "Today" to null
            1L -> "Tomorrow" to null
            else -> "$daysLeft days" to null
        }

        val (decodedTitle, _) = FaTopicCodec.decode(nextExam.topic)
        val displayTitle = when {
            decodedTitle.isNotBlank() && !decodedTitle.equals(nextExam.subject, ignoreCase = true) ->
                "${nextExam.subject} · $decodedTitle"
            decodedTitle.isNotBlank() -> decodedTitle
            else -> nextExam.subject
        }

        val datePart = parsedDate.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
        val timeRange = TimeFormatHelper.formatTimeRange(
            nextExam.startTime,
            nextExam.endTime,
            use24Hour,
            separator = " to "
        )
        val dateTimeLine = "$datePart · $timeRange"

        return ExamCountdownWidgetData(
            hasAssessment = true,
            daysNumberOrWord = daysWord,
            daysUnitLabel = unitLabel,
            title = displayTitle,
            dateTimeLine = dateTimeLine,
            eventId = nextExam.id,
            subject = nextExam.subject,
            urgency = urgencyInfo?.urgency ?: AssessmentUrgency.SAFE
        )
    }

    fun select(
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday> = emptyList(),
        nowDateTime: ZonedDateTime = ZonedDateTime.now(),
        maxUpcomingRows: Int = 3
    ): WidgetState {
        val today = nowDateTime.toLocalDate()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val currentMinutes = nowDateTime.hour * 60 + nowDateTime.minute

        val visibleEligibleEvents = eligibleEventsForDate(
            events = events,
            holidays = holidays,
            dateIso = todayIso
        )

        val nowState = NowCardSelector.select(
            selectedDate = today,
            events = visibleEligibleEvents.map { it.event },
            nowDateTime = nowDateTime
        )

        return when (nowState) {
            is NowCardState.InProgress -> {
                val upcoming = visibleEligibleEvents
                    .asSequence()
                    .filter { it.startMinutes > currentMinutes && it.event.id != nowState.event.id }
                    .map { it.event }
                    .take(maxUpcomingRows.coerceAtLeast(0))
                    .toList()
                WidgetState.InProgress(
                    event = nowState.event,
                    remainingText = "${NowCardSelector.formatDuration(nowState.remainingMinutes)} left",
                    progress = nowState.progress,
                    upcoming = upcoming
                )
            }

            is NowCardState.UpNext -> {
                val upcoming = visibleEligibleEvents
                    .asSequence()
                    .filter { it.startMinutes > currentMinutes }
                    .map { it.event }
                    .dropWhile { it.id != nowState.event.id }
                    .drop(1)
                    .take(maxUpcomingRows.coerceAtLeast(0))
                    .toList()
                WidgetState.UpNext(
                    event = nowState.event,
                    startsInText = "Up next · in ${NowCardSelector.formatDuration(nowState.minutesUntilStart)}",
                    upcoming = upcoming
                )
            }

            NowCardState.DoneForToday -> WidgetState.DoneForToday
            NowCardState.Hidden -> WidgetState.NoClassesToday
        }
    }

    fun nextBoundaryMillis(
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday> = emptyList(),
        nowDateTime: ZonedDateTime = ZonedDateTime.now()
    ): Long {
        val today = nowDateTime.toLocalDate()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val currentMinutes = nowDateTime.hour * 60 + nowDateTime.minute
        val zone = nowDateTime.zone

        val midnightTomorrowMillis = today.plusDays(1)
            .atTime(0, 5)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val timedToday = eligibleEventsForDate(events, holidays, todayIso)
        if (timedToday.isEmpty()) {
            return midnightTomorrowMillis
        }

        val candidates = mutableListOf<Long>()
        candidates.add(midnightTomorrowMillis)

        for (item in timedToday) {
            if (item.startMinutes > currentMinutes) {
                val startInstant = today
                    .atTime(item.startMinutes / 60, item.startMinutes % 60)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
                candidates.add(startInstant)
            }
            if (item.endMinutes > currentMinutes) {
                val endInstant = today
                    .atTime(item.endMinutes / 60, item.endMinutes % 60)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
                candidates.add(endInstant)
            }
        }

        val nowMillis = nowDateTime.toInstant().toEpochMilli()
        return candidates
            .filter { it > nowMillis }
            .minOrNull()
            ?: midnightTomorrowMillis
    }

    private fun eligibleEventsForDate(
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday>,
        dateIso: String
    ): List<TimedEvent> {
        val nonFaOnDate = events.filter { event ->
            event.date.trim() == dateIso &&
                !FaTopicCodec.isFaEvent(event) &&
                NowCardSelector.isEligibleAcademicEvent(event)
        }
        val visibleOnDate = NoClassVisibilityHelper.filterVisibleEvents(
            events = nonFaOnDate,
            holidays = holidays,
            showScheduledOnNoClassDays = false
        )
        return visibleOnDate.mapNotNull { event ->
            val startMin = ConflictDetector.parseMinutes(event.startTime)
            val endMin = ConflictDetector.parseMinutes(event.endTime)
            if (startMin < 0 || endMin <= startMin) return@mapNotNull null
            TimedEvent(event = event, startMinutes = startMin, endMinutes = endMin)
        }.sortedWith(
            compareBy<TimedEvent> { it.startMinutes }
                .thenBy { it.endMinutes }
                .thenBy { it.event.id }
        )
    }

    private fun parseDateOrNull(raw: String?): LocalDate? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { LocalDate.parse(clean) }.getOrNull()
    }
}

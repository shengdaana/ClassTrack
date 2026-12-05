package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector

enum class EditScope {
    ONLY_THIS,
    THIS_AND_FOLLOWING,
    ALL_IN_SERIES
}

enum class ScopedActionType {
    EDIT,
    CANCEL,
    RESTORE,
    DELETE
}

data class ScopedEditOutcome(
    val previousEvents: List<TimetableEvent>,
    val updatedEvents: List<TimetableEvent>,
    val newOverlapCount: Int,
    val dateChangeIgnored: Boolean
)

object ScopedEventEditor {

    fun targetsForScope(
        allEvents: List<TimetableEvent>,
        anchor: TimetableEvent,
        scope: EditScope
    ): List<TimetableEvent> {
        val liveAnchor = allEvents.find { it.id == anchor.id } ?: anchor
        val seriesId = liveAnchor.seriesId?.takeIf { it.isNotBlank() }
        if (seriesId == null || scope == EditScope.ONLY_THIS) {
            return listOf(liveAnchor)
        }

        val seriesEvents = allEvents.filter { it.seriesId == seriesId }
        return when (scope) {
            EditScope.ONLY_THIS -> listOf(liveAnchor)
            EditScope.THIS_AND_FOLLOWING -> seriesEvents.filter { candidate ->
                candidate.id == liveAnchor.id ||
                    candidate.date > liveAnchor.date ||
                    (candidate.date == liveAnchor.date && candidate.startTime >= liveAnchor.startTime)
            }
            EditScope.ALL_IN_SERIES -> seriesEvents
        }
    }

    fun hasEditableChanges(original: TimetableEvent, draft: TimetableEvent): Boolean {
        return original.subject != draft.subject ||
            original.topic != draft.topic ||
            original.faculty != draft.faculty ||
            original.venue != draft.venue ||
            original.eventType != draft.eventType ||
            original.color != draft.color ||
            original.startTime != draft.startTime ||
            original.endTime != draft.endTime ||
            original.date != draft.date ||
            original.packageTag != draft.packageTag
    }

    fun buildScopedEdit(
        allEvents: List<TimetableEvent>,
        original: TimetableEvent,
        draft: TimetableEvent,
        scope: EditScope,
        now: Long = System.currentTimeMillis()
    ): ScopedEditOutcome {
        val targets = targetsForScope(allEvents, original, scope)
        val liveOriginal = allEvents.find { it.id == original.id } ?: original

        val subjectChanged = draft.subject != liveOriginal.subject
        val topicChanged = draft.topic != liveOriginal.topic
        val facultyChanged = draft.faculty != liveOriginal.faculty
        val venueChanged = draft.venue != liveOriginal.venue
        val categoryChanged = draft.eventType != liveOriginal.eventType
        val colorChanged = draft.color != liveOriginal.color
        val startTimeChanged = draft.startTime != liveOriginal.startTime
        val endTimeChanged = draft.endTime != liveOriginal.endTime
        val dateChanged = draft.date != liveOriginal.date
        val packageTagChanged = draft.packageTag != liveOriginal.packageTag

        val applyDate = scope == EditScope.ONLY_THIS && dateChanged
        val dateChangeIgnored = scope != EditScope.ONLY_THIS && dateChanged

        val updatedTargets = targets.map { target ->
            target.copy(
                date = if (applyDate) draft.date else target.date,
                startTime = if (startTimeChanged) draft.startTime else target.startTime,
                endTime = if (endTimeChanged) draft.endTime else target.endTime,
                subject = if (subjectChanged) draft.subject else target.subject,
                topic = if (topicChanged) draft.topic else target.topic,
                faculty = if (facultyChanged) draft.faculty else target.faculty,
                venue = if (venueChanged) draft.venue else target.venue,
                eventType = if (categoryChanged) draft.eventType else target.eventType,
                color = if (colorChanged) draft.color else target.color,
                packageTag = if (packageTagChanged) draft.packageTag else target.packageTag,
                // slotKey never changes after creation; isEdited becomes true
                slotKey = target.slotKey,
                isEdited = true,
                updatedAt = now
            )
        }

        val updatedById = updatedTargets.associateBy { it.id }
        val afterAll = allEvents.map { updatedById[it.id] ?: it }
        val touchedDates = buildSet {
            targets.forEach { add(it.date) }
            updatedTargets.forEach { add(it.date) }
        }
        val newOverlaps = countNewOverlaps(
            beforeAll = allEvents,
            afterAll = afterAll,
            dates = touchedDates
        )

        return ScopedEditOutcome(
            previousEvents = targets,
            updatedEvents = updatedTargets,
            newOverlapCount = newOverlaps,
            dateChangeIgnored = dateChangeIgnored
        )
    }

    fun buildScopedCancelToggle(
        allEvents: List<TimetableEvent>,
        original: TimetableEvent,
        cancel: Boolean,
        scope: EditScope,
        now: Long = System.currentTimeMillis()
    ): ScopedEditOutcome {
        val targets = targetsForScope(allEvents, original, scope)
        val updatedTargets = targets.map { target ->
            target.copy(
                isCancelled = cancel,
                isEdited = true,
                updatedAt = now
            )
        }
        val updatedById = updatedTargets.associateBy { it.id }
        val afterAll = allEvents.map { updatedById[it.id] ?: it }
        val touchedDates = targets.mapTo(mutableSetOf()) { it.date }
        val newOverlaps = countNewOverlaps(
            beforeAll = allEvents,
            afterAll = afterAll,
            dates = touchedDates
        )

        return ScopedEditOutcome(
            previousEvents = targets,
            updatedEvents = updatedTargets,
            newOverlapCount = newOverlaps,
            dateChangeIgnored = false
        )
    }

    fun countNewOverlaps(
        beforeAll: List<TimetableEvent>,
        afterAll: List<TimetableEvent>,
        dates: Set<String>
    ): Int {
        if (dates.isEmpty()) return 0
        val beforePairs = overlapPairsOnDates(beforeAll, dates)
        val afterPairs = overlapPairsOnDates(afterAll, dates)
        return (afterPairs - beforePairs).size
    }

    private fun overlapPairsOnDates(
        events: List<TimetableEvent>,
        dates: Set<String>
    ): Set<Pair<String, String>> {
        val pairs = mutableSetOf<Pair<String, String>>()
        val byDate = events
            .asSequence()
            .filter { !it.isCancelled && it.date in dates }
            .groupBy { it.date }

        for ((_, dayEvents) in byDate) {
            for (i in 0 until dayEvents.size) {
                val a = dayEvents[i]
                for (j in i + 1 until dayEvents.size) {
                    val b = dayEvents[j]
                    if (ConflictDetector.timesOverlap(a.startTime, a.endTime, b.startTime, b.endTime)) {
                        val key = if (a.id < b.id) a.id to b.id else b.id to a.id
                        pairs.add(key)
                    }
                }
            }
        }
        return pairs
    }
}

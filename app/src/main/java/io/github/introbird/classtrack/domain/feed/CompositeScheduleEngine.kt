package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.conflict.ConflictDetector
import io.github.introbird.classtrack.domain.timetable.EventTagHelper

data class OverlayEventMeta(
    val replacesSubject: String? = null,
    val changeNote: String? = null,
    val isFromChangeFeed: Boolean = false,
    val isAddedByChange: Boolean = false,
    val changeAction: String? = null
)

data class CompositeScheduleResult(
    val events: List<TimetableEvent>,
    val suppressedBaseEventIds: Set<String>,
    val overlayMetaByEventId: Map<String, OverlayEventMeta>
)

object CompositeScheduleEngine {

    const val ORIGIN_FEED_CHANGE = "FEED_CHANGE"

    fun isOverlayEvent(event: TimetableEvent): Boolean {
        return event.originSource == ORIGIN_FEED_CHANGE
    }

    fun compose(
        baseEvents: List<TimetableEvent>,
        changes: List<TimetableChange>,
        batchCode: String?
    ): CompositeScheduleResult {
        if (baseEvents.isEmpty() && changes.isEmpty()) {
            return CompositeScheduleResult(emptyList(), emptySet(), emptyMap())
        }

        val suppressedIds = LinkedHashSet<String>()
        val metaById = LinkedHashMap<String, OverlayEventMeta>()
        val cancelledOverrides = LinkedHashMap<String, TimetableEvent>()
        val syntheticEvents = mutableListOf<TimetableEvent>()

        // 1. Apply FA feeds flagged with replaces=yes onto active regular classes
        val replacingFas = baseEvents.filter {
            !it.isCancelled && FaTopicCodec.isReplacingFa(it)
        }
        for (fa in replacingFas) {
            val faStart = ConflictDetector.parseMinutes(fa.startTime)
            val faEnd = ConflictDetector.parseMinutes(fa.endTime)
            if (faStart < 0 || faEnd <= faStart) continue
            val faDate = fa.date.trim()
            val overlappingTargets = baseEvents.filter { candidate ->
                candidate.id != fa.id &&
                    !candidate.isCancelled &&
                    !FaTopicCodec.isFaEvent(candidate) &&
                    candidate.date.trim() == faDate &&
                    isReplaceableClassType(candidate.eventType) &&
                    overlaps(candidate.startTime, candidate.endTime, faStart, faEnd)
            }
            if (overlappingTargets.isNotEmpty()) {
                overlappingTargets.forEach { suppressedIds.add(it.id) }
                val replacedNames = overlappingTargets
                    .map { it.subject.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                if (replacedNames.isNotEmpty()) {
                    metaById[fa.id] = OverlayEventMeta(replacesSubject = replacedNames)
                }
            }
        }

        // 2. Filter changes matching batchCode and apply deterministically (cancel / replace / add)
        val matchingChanges = changes
            .filter { FeedTimetableParser.matchesBatch(it.batch, batchCode) }
            .sortedWith(compareBy({ it.date }, { it.startTime }, { it.changeId }))

        for (change in matchingChanges) {
            val changeDate = change.date.trim()
            val cStart = ConflictDetector.parseMinutes(change.startTime)
            val cEnd = ConflictDetector.parseMinutes(change.endTime)
            if (cStart < 0 || cEnd <= cStart) continue

            val overlappingTargets = baseEvents.filter { candidate ->
                candidate.id !in suppressedIds &&
                    !candidate.isCancelled &&
                    candidate.date.trim() == changeDate &&
                    isTargetableByChange(candidate.eventType) &&
                    overlaps(candidate.startTime, candidate.endTime, cStart, cEnd)
            }

            when (change.normalizedAction()) {
                TimetableChange.ACTION_CANCEL -> {
                    for (target in overlappingTargets) {
                        val updatedTarget = (cancelledOverrides[target.id] ?: target).copy(isCancelled = true)
                        cancelledOverrides[target.id] = updatedTarget
                        val existingMeta = metaById[target.id]
                        metaById[target.id] = OverlayEventMeta(
                            replacesSubject = existingMeta?.replacesSubject,
                            changeNote = change.note ?: existingMeta?.changeNote,
                            isFromChangeFeed = true,
                            changeAction = TimetableChange.ACTION_CANCEL
                        )
                    }
                }

                TimetableChange.ACTION_REPLACE -> {
                    val primaryTarget = overlappingTargets.firstOrNull()
                    overlappingTargets.forEach {
                        suppressedIds.add(it.id)
                        cancelledOverrides.remove(it.id)
                    }
                    val replacedSubjects = overlappingTargets
                        .map { it.subject.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(", ")
                        .ifBlank { null }

                    val resolvedSubject = change.subject?.trim()?.takeIf { it.isNotEmpty() }
                        ?: primaryTarget?.subject
                        ?: "Rescheduled Class"
                    val resolvedTopic = change.topic?.trim()?.takeIf { it.isNotEmpty() }
                        ?: primaryTarget?.topic
                    val syntheticId = "chg|${change.feedKey}|${change.changeId}"
                    val resolvedTag = EventTagHelper.resolveTag(
                        subject = resolvedSubject,
                        topic = resolvedTopic,
                        explicitTag = change.tag
                    )?.wireName

                    syntheticEvents.add(
                        TimetableEvent(
                            id = syntheticId,
                            date = changeDate,
                            startTime = change.startTime,
                            endTime = change.endTime,
                            subject = resolvedSubject,
                            topic = resolvedTopic,
                            faculty = change.faculty?.trim()?.takeIf { it.isNotEmpty() } ?: primaryTarget?.faculty,
                            venue = change.venue?.trim()?.takeIf { it.isNotEmpty() } ?: primaryTarget?.venue,
                            seriesId = null,
                            color = change.color ?: primaryTarget?.color,
                            eventType = change.resolvedEventType() ?: primaryTarget?.eventType ?: EventType.LECTURE,
                            originSource = ORIGIN_FEED_CHANGE,
                            packageTag = change.programId,
                            isCancelled = false,
                            isEdited = false,
                            slotKey = syntheticId,
                            tag = resolvedTag,
                            feedKey = change.feedKey,
                            createdAt = change.updatedAt,
                            updatedAt = change.updatedAt
                        )
                    )
                    metaById[syntheticId] = OverlayEventMeta(
                        replacesSubject = replacedSubjects,
                        changeNote = change.note,
                        isFromChangeFeed = true,
                        isAddedByChange = false,
                        changeAction = TimetableChange.ACTION_REPLACE
                    )
                }

                TimetableChange.ACTION_ADD -> {
                    val resolvedSubject = change.subject?.trim()?.takeIf { it.isNotEmpty() } ?: "Added Session"
                    val resolvedTopic = change.topic?.trim()?.takeIf { it.isNotEmpty() }
                    val syntheticId = "chg|${change.feedKey}|${change.changeId}"
                    val resolvedTag = EventTagHelper.resolveTag(
                        subject = resolvedSubject,
                        topic = resolvedTopic,
                        explicitTag = change.tag
                    )?.wireName

                    syntheticEvents.add(
                        TimetableEvent(
                            id = syntheticId,
                            date = changeDate,
                            startTime = change.startTime,
                            endTime = change.endTime,
                            subject = resolvedSubject,
                            topic = resolvedTopic,
                            faculty = change.faculty?.trim()?.takeIf { it.isNotEmpty() },
                            venue = change.venue?.trim()?.takeIf { it.isNotEmpty() },
                            seriesId = null,
                            color = change.color,
                            eventType = change.resolvedEventType() ?: EventType.LECTURE,
                            originSource = ORIGIN_FEED_CHANGE,
                            packageTag = change.programId,
                            isCancelled = false,
                            isEdited = false,
                            slotKey = syntheticId,
                            tag = resolvedTag,
                            feedKey = change.feedKey,
                            createdAt = change.updatedAt,
                            updatedAt = change.updatedAt
                        )
                    )
                    metaById[syntheticId] = OverlayEventMeta(
                        replacesSubject = null,
                        changeNote = change.note,
                        isFromChangeFeed = true,
                        isAddedByChange = true,
                        changeAction = TimetableChange.ACTION_ADD
                    )
                }
            }
        }

        val combined = buildList {
            for (ev in baseEvents) {
                if (ev.id in suppressedIds) continue
                add(cancelledOverrides[ev.id] ?: ev)
            }
            addAll(syntheticEvents)
        }.sortedWith(compareBy({ it.date }, { it.startTime }, { it.subject }))

        return CompositeScheduleResult(
            events = combined,
            suppressedBaseEventIds = suppressedIds,
            overlayMetaByEventId = metaById
        )
    }

    private fun isReplaceableClassType(type: EventType): Boolean {
        return type == EventType.LECTURE || type == EventType.PRACTICAL || type == EventType.SEMINAR
    }

    private fun isTargetableByChange(type: EventType): Boolean {
        return type != EventType.PERSONAL && type != EventType.HOLIDAY
    }

    private fun overlaps(baseStartStr: String, baseEndStr: String, targetStart: Int, targetEnd: Int): Boolean {
        val bStart = ConflictDetector.parseMinutes(baseStartStr)
        val bEnd = ConflictDetector.parseMinutes(baseEndStr)
        if (bStart < 0 || bEnd <= bStart) return false
        return bStart < targetEnd && targetStart < bEnd
    }
}

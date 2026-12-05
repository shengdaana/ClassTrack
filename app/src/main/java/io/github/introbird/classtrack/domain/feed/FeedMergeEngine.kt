package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.BatchSwitchPlanner

data class AssignmentFeedMergePlan(
    val itemsToInsert: List<AssignmentItem>,
    val itemsToUpdate: List<AssignmentItem>,
    val itemsToDelete: List<AssignmentItem>
) {
    val totalChanges: Int
        get() = itemsToInsert.size + itemsToUpdate.size + itemsToDelete.size
}

data class ChangesFeedMergePlan(
    val changesToUpsert: List<TimetableChange>,
    val feedKeysToDelete: Set<String>,
    val added: Int,
    val updated: Int,
    val removed: Int
) {
    val totalChanges: Int
        get() = added + updated + removed
}

data class FeedDiffSummary(
    val added: Int,
    val updated: Int,
    val cancelled: Int,
    val keptEdited: Int,
    val existingFeedCount: Int
) {
    val totalChanges: Int
        get() = added + updated + cancelled

    val changeRatio: Double
        get() = if (existingFeedCount <= 0) 0.0 else totalChanges.toDouble() / existingFeedCount.toDouble()

    val requiresSafetyConfirmation: Boolean
        get() = existingFeedCount > 0 && changeRatio > FeedMergeEngine.SAFETY_CHANGE_RATIO_THRESHOLD
}

data class FeedMergePlan(
    val diff: FeedDiffSummary,
    val eventsToInsert: List<TimetableEvent>,
    val eventsToUpdate: List<TimetableEvent>,
    val eventsToDelete: List<TimetableEvent>
)

object FeedMergeEngine {

    const val ORIGIN_FEED_TIMETABLE = FeedTimetableParser.ORIGIN_FEED_TIMETABLE
    const val ORIGIN_LEGACY_BUILTIN = "BUILTIN_TIMETABLE"
    const val SAFETY_CHANGE_RATIO_THRESHOLD = 0.40

    fun planAssignmentMerge(
        existingAssignments: List<AssignmentItem>,
        incomingEntries: List<FeedAssignmentEntry>,
        now: Long = System.currentTimeMillis()
    ): AssignmentFeedMergePlan {
        val incomingById = LinkedHashMap<String, FeedAssignmentEntry>()
        for (entry in incomingEntries) {
            incomingById[entry.itemId] = entry
        }

        val existingFeed = existingAssignments.filter { AssignmentFeedParser.isFeedAssignment(it) }
        val existingFeedById = existingFeed.associateBy { it.id }

        val toInsert = mutableListOf<AssignmentItem>()
        val toUpdate = mutableListOf<AssignmentItem>()
        val toDelete = mutableListOf<AssignmentItem>()

        for ((itemId, incoming) in incomingById) {
            val existing = existingFeedById[itemId]
            if (existing == null) {
                toInsert.add(incoming.toAssignmentItem(now))
                continue
            }

            val changed = existing.subjectKey != incoming.subjectKey ||
                existing.subject != incoming.subject ||
                existing.date != incoming.classDate ||
                existing.text != incoming.text ||
                existing.teacher != incoming.teacher ||
                existing.deadline != incoming.deadline ||
                existing.attachments != incoming.attachmentsEncoded

            if (changed) {
                toUpdate.add(
                    existing.copy(
                        subjectKey = incoming.subjectKey,
                        subject = incoming.subject,
                        date = incoming.classDate,
                        text = incoming.text,
                        teacher = incoming.teacher,
                        deadline = incoming.deadline,
                        attachments = incoming.attachmentsEncoded,
                        updatedAt = now
                    )
                )
            }
        }

        for (existing in existingFeed) {
            if (existing.id !in incomingById) {
                toDelete.add(existing)
            }
        }

        return AssignmentFeedMergePlan(
            itemsToInsert = toInsert,
            itemsToUpdate = toUpdate,
            itemsToDelete = toDelete
        )
    }

    fun planChangesMerge(
        existingChanges: List<TimetableChange>,
        incomingByFeedKey: Map<String, List<TimetableChange>>,
        activeChangeFeedKeys: Set<String>,
        removedChangeFeedKeys: Set<String>
    ): ChangesFeedMergePlan {
        val existingByFeedKey = existingChanges.groupBy { it.feedKey }
        val toUpsert = mutableListOf<TimetableChange>()
        val keysToDelete = LinkedHashSet<String>()
        var added = 0
        var updated = 0
        var removed = 0

        for (removedKey in removedChangeFeedKeys) {
            if (removedKey in existingByFeedKey) {
                keysToDelete.add(removedKey)
                removed += existingByFeedKey[removedKey].orEmpty().size
            }
        }

        // Also clean up any stale change keys that belong to no active change feed anymore
        for (existingKey in existingByFeedKey.keys) {
            if (existingKey !in activeChangeFeedKeys && existingKey !in keysToDelete) {
                keysToDelete.add(existingKey)
                removed += existingByFeedKey[existingKey].orEmpty().size
            }
        }

        for ((feedKey, incomingList) in incomingByFeedKey) {
            val currentForKey = existingByFeedKey[feedKey].orEmpty()
            val currentById = currentForKey.associateBy { it.id }
            val incomingById = incomingList.associateBy { it.id }

            var feedDiffers = currentById.size != incomingById.size
            for ((id, inc) in incomingById) {
                val cur = currentById[id]
                if (cur == null) {
                    added++
                    feedDiffers = true
                } else if (!changesEquivalent(cur, inc)) {
                    updated++
                    feedDiffers = true
                }
            }
            for ((id, _) in currentById) {
                if (id !in incomingById) {
                    removed++
                    feedDiffers = true
                }
            }

            if (feedDiffers) {
                keysToDelete.add(feedKey)
                toUpsert.addAll(incomingById.values)
            }
        }

        return ChangesFeedMergePlan(
            changesToUpsert = toUpsert,
            feedKeysToDelete = keysToDelete,
            added = added,
            updated = updated,
            removed = removed
        )
    }

    private fun changesEquivalent(a: TimetableChange, b: TimetableChange): Boolean {
        return a.changeId == b.changeId &&
            a.programId == b.programId &&
            a.date == b.date &&
            a.startTime == b.startTime &&
            a.endTime == b.endTime &&
            a.normalizedAction() == b.normalizedAction() &&
            a.subject == b.subject &&
            a.topic == b.topic &&
            a.faculty == b.faculty &&
            a.venue == b.venue &&
            a.eventTypeName == b.eventTypeName &&
            a.color == b.color &&
            a.batch == b.batch &&
            a.note == b.note &&
            a.tag == b.tag
    }

    fun planTimetableMerge(
        existingEvents: List<TimetableEvent>,
        incomingFeedEvents: List<TimetableEvent>,
        programId: String,
        migrateBuiltin: Boolean = true,
        isProgramSwitch: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): FeedMergePlan {
        val defaultFeedKey = incomingFeedEvents.firstOrNull { !it.feedKey.isNullOrBlank() }?.feedKey
        val incomingMap = if (incomingFeedEvents.isNotEmpty() || defaultFeedKey != null) {
            val grouped = incomingFeedEvents.groupBy { it.feedKey ?: "__default__" }
            grouped
        } else {
            emptyMap()
        }
        val activeKeys = if (incomingMap.isEmpty()) emptySet() else incomingMap.keys
        return planMultiFeedTimetableMerge(
            existingEvents = existingEvents,
            incomingEventsByFeedKey = incomingMap,
            activeFeedKeys = activeKeys,
            removedFeedKeys = emptySet(),
            programId = programId,
            migrateBuiltin = migrateBuiltin,
            isProgramSwitch = isProgramSwitch,
            now = now
        )
    }

    fun planMultiFeedTimetableMerge(
        existingEvents: List<TimetableEvent>,
        incomingEventsByFeedKey: Map<String, List<TimetableEvent>>,
        activeFeedKeys: Set<String>,
        removedFeedKeys: Set<String>,
        programId: String,
        migrateBuiltin: Boolean = true,
        isProgramSwitch: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): FeedMergePlan {
        val eventsToInsert = mutableListOf<TimetableEvent>()
        val eventsToUpdate = mutableListOf<TimetableEvent>()
        val eventsToDelete = mutableListOf<TimetableEvent>()
        val protectedEditedKeys = mutableSetOf<String>()
        var keptEditedCount = 0

        // 1. Handle legacy built-in timetable migration on first feed load (or program switch)
        val existingBuiltin = existingEvents.filter { it.originSource == ORIGIN_LEGACY_BUILTIN }
        if (migrateBuiltin || isProgramSwitch) {
            existingBuiltin.forEach { ev ->
                if (BatchSwitchPlanner.isPreservedEditedNonPosting(ev)) {
                    keptEditedCount++
                    ev.slotKey?.takeIf { it.isNotBlank() }?.let { protectedEditedKeys.add(it) }
                    if (ev.packageTag != programId) {
                        eventsToUpdate.add(ev.copy(packageTag = programId, updatedAt = now))
                    }
                } else {
                    eventsToDelete.add(ev)
                }
            }
        }

        // 2. Partition existing FEED_TIMETABLE events (leave CSV_IMPORT, PERSONAL, FA_FEED untouched)
        val existingFeed = existingEvents.filter { it.originSource == ORIGIN_FEED_TIMETABLE }

        val existingFeedBySlotKey = LinkedHashMap<String, TimetableEvent>()
        val existingWithoutSlotKey = mutableListOf<TimetableEvent>()
        existingFeed.forEach { ev ->
            val key = ev.slotKey?.takeIf { it.isNotBlank() }
            if (key != null && !existingFeedBySlotKey.containsKey(key)) {
                existingFeedBySlotKey[key] = ev
            } else {
                existingWithoutSlotKey.add(ev)
            }
        }

        val deduplicatedIncoming = LinkedHashMap<String, TimetableEvent>()
        incomingEventsByFeedKey.forEach { (feedKeyToken, feedEvents) ->
            val resolvedFeedKey = feedKeyToken.takeUnless { it == "__default__" }
            feedEvents.forEachIndexed { idx, ev ->
                val effectiveKey = ev.feedKey ?: resolvedFeedKey
                val slotKey = ev.slotKey?.takeIf { it.isNotBlank() }
                    ?: "anon|${effectiveKey ?: feedKeyToken}|$idx|${ev.date}|${ev.startTime}"
                deduplicatedIncoming[slotKey] = ev.copy(feedKey = effectiveKey)
            }
        }

        var addedCount = 0
        var updatedCount = 0
        var cancelledCount = 0
        val matchedExistingKeys = mutableSetOf<String>()

        for ((slotKey, incoming) in deduplicatedIncoming) {
            if (slotKey in protectedEditedKeys) {
                continue
            }

            val existing = existingFeedBySlotKey[slotKey]
            if (existing == null) {
                eventsToInsert.add(incoming.copy(packageTag = programId))
                addedCount++
                continue
            }

            matchedExistingKeys.add(slotKey)

            if (existing.isEdited) {
                keptEditedCount++
                continue
            }

            val changed = existing.date != incoming.date ||
                existing.startTime != incoming.startTime ||
                existing.endTime != incoming.endTime ||
                existing.subject != incoming.subject ||
                existing.topic != incoming.topic ||
                existing.faculty != incoming.faculty ||
                existing.venue != incoming.venue ||
                existing.seriesId != incoming.seriesId ||
                existing.color != incoming.color ||
                existing.eventType != incoming.eventType ||
                existing.packageTag != programId ||
                existing.tag != incoming.tag ||
                existing.feedKey != incoming.feedKey ||
                existing.isCancelled

            if (changed) {
                eventsToUpdate.add(
                    existing.copy(
                        date = incoming.date,
                        startTime = incoming.startTime,
                        endTime = incoming.endTime,
                        subject = incoming.subject,
                        topic = incoming.topic,
                        faculty = incoming.faculty,
                        venue = incoming.venue,
                        seriesId = incoming.seriesId,
                        color = incoming.color,
                        eventType = incoming.eventType,
                        packageTag = programId,
                        tag = incoming.tag,
                        feedKey = incoming.feedKey,
                        isCancelled = false,
                        updatedAt = now
                    )
                )
                updatedCount++
            }
        }

        // 3. Vanished feed events
        val vanishedFeed = existingFeedBySlotKey
            .filterKeys { it !in matchedExistingKeys }
            .values + existingWithoutSlotKey

        val realActiveKeys = activeFeedKeys.filter { it != "__default__" }.toSet()
        for (vanished in vanishedFeed) {
            val belongsToRemovedFeed = vanished.feedKey != null &&
                (vanished.feedKey in removedFeedKeys || (realActiveKeys.isNotEmpty() && vanished.feedKey !in realActiveKeys))

            if (isProgramSwitch || belongsToRemovedFeed) {
                if (BatchSwitchPlanner.isPreservedEditedNonPosting(vanished)) {
                    keptEditedCount++
                } else {
                    eventsToDelete.add(vanished)
                }
            } else {
                if (vanished.isEdited) {
                    keptEditedCount++
                } else if (!vanished.isCancelled) {
                    eventsToUpdate.add(vanished.copy(isCancelled = true, updatedAt = now))
                    cancelledCount++
                }
            }
        }

        val activeExistingFeedCount = existingFeed.count { !it.isCancelled }
        val diff = FeedDiffSummary(
            added = addedCount,
            updated = updatedCount,
            cancelled = cancelledCount + eventsToDelete.count { it.originSource == ORIGIN_FEED_TIMETABLE && !it.isCancelled },
            keptEdited = keptEditedCount,
            existingFeedCount = activeExistingFeedCount
        )

        return FeedMergePlan(
            diff = diff,
            eventsToInsert = eventsToInsert,
            eventsToUpdate = eventsToUpdate,
            eventsToDelete = eventsToDelete
        )
    }

    fun planFaMerge(
        existingEvents: List<TimetableEvent>,
        incomingFaEvents: List<TimetableEvent>,
        programId: String,
        isProgramSwitch: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): FeedMergePlan {
        val incomingMap = if (incomingFaEvents.isNotEmpty()) {
            incomingFaEvents.groupBy { it.feedKey ?: "__default__" }
        } else {
            emptyMap()
        }
        return planMultiFeedFaMerge(
            existingEvents = existingEvents,
            incomingFaByFeedKey = incomingMap,
            activeFaFeedKeys = incomingMap.keys,
            removedFaFeedKeys = emptySet(),
            programId = programId,
            isProgramSwitch = isProgramSwitch,
            now = now
        )
    }

    fun planMultiFeedFaMerge(
        existingEvents: List<TimetableEvent>,
        incomingFaByFeedKey: Map<String, List<TimetableEvent>>,
        activeFaFeedKeys: Set<String>,
        removedFaFeedKeys: Set<String>,
        programId: String,
        isProgramSwitch: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): FeedMergePlan {
        val existingFa = existingEvents.filter { it.originSource == FaTopicCodec.ORIGIN_FA_FEED }
        val existingBySlotKey = LinkedHashMap<String, TimetableEvent>()
        val existingWithoutKey = mutableListOf<TimetableEvent>()
        existingFa.forEach { ev ->
            val key = ev.slotKey?.takeIf { it.isNotBlank() }
            if (key != null && !existingBySlotKey.containsKey(key)) {
                existingBySlotKey[key] = ev
            } else {
                existingWithoutKey.add(ev)
            }
        }

        val deduplicatedIncoming = LinkedHashMap<String, TimetableEvent>()
        incomingFaByFeedKey.forEach { (feedKeyToken, feedEvents) ->
            val resolvedFeedKey = feedKeyToken.takeUnless { it == "__default__" }
            feedEvents.forEachIndexed { idx, ev ->
                val effectiveKey = ev.feedKey ?: resolvedFeedKey
                val slotKey = ev.slotKey?.takeIf { it.isNotBlank() }
                    ?: "fa|${effectiveKey ?: feedKeyToken}|$idx|${ev.date}|${ev.startTime}"
                deduplicatedIncoming[slotKey] = ev.copy(feedKey = effectiveKey)
            }
        }

        val toInsert = mutableListOf<TimetableEvent>()
        val toUpdate = mutableListOf<TimetableEvent>()
        val toDelete = mutableListOf<TimetableEvent>()
        val matchedKeys = mutableSetOf<String>()
        var added = 0
        var updated = 0
        var cancelled = 0
        var keptEdited = 0

        for ((slotKey, incoming) in deduplicatedIncoming) {
            val existing = existingBySlotKey[slotKey]
            if (existing == null) {
                toInsert.add(incoming.copy(packageTag = programId))
                added++
                continue
            }
            matchedKeys.add(slotKey)
            if (existing.isEdited) {
                keptEdited++
                continue
            }
            val changed = existing.date != incoming.date ||
                existing.startTime != incoming.startTime ||
                existing.endTime != incoming.endTime ||
                existing.subject != incoming.subject ||
                existing.topic != incoming.topic ||
                existing.venue != incoming.venue ||
                existing.seriesId != incoming.seriesId ||
                existing.tag != incoming.tag ||
                existing.feedKey != incoming.feedKey ||
                existing.packageTag != programId ||
                existing.isCancelled

            if (changed) {
                toUpdate.add(
                    existing.copy(
                        date = incoming.date,
                        startTime = incoming.startTime,
                        endTime = incoming.endTime,
                        subject = incoming.subject,
                        topic = incoming.topic,
                        venue = incoming.venue,
                        seriesId = incoming.seriesId,
                        tag = incoming.tag,
                        feedKey = incoming.feedKey,
                        packageTag = programId,
                        isCancelled = false,
                        updatedAt = now
                    )
                )
                updated++
            }
        }

        val realActiveKeys = activeFaFeedKeys.filter { it != "__default__" }.toSet()
        val vanished = existingBySlotKey.filterKeys { it !in matchedKeys }.values + existingWithoutKey
        for (ev in vanished) {
            val belongsToRemovedFeed = ev.feedKey != null &&
                (ev.feedKey in removedFaFeedKeys || (realActiveKeys.isNotEmpty() && ev.feedKey !in realActiveKeys))
            if (isProgramSwitch || belongsToRemovedFeed) {
                if (!ev.isEdited) toDelete.add(ev) else keptEdited++
            } else {
                if (ev.isEdited) {
                    keptEdited++
                } else if (!ev.isCancelled) {
                    toUpdate.add(ev.copy(isCancelled = true, updatedAt = now))
                    cancelled++
                }
            }
        }

        val diff = FeedDiffSummary(
            added = added,
            updated = updated,
            cancelled = cancelled + toDelete.count { !it.isCancelled },
            keptEdited = keptEdited,
            existingFeedCount = existingFa.count { !it.isCancelled }
        )

        return FeedMergePlan(
            diff = diff,
            eventsToInsert = toInsert,
            eventsToUpdate = toUpdate,
            eventsToDelete = toDelete
        )
    }
}

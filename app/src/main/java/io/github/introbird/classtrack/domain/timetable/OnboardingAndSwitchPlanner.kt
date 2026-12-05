package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent

object OnboardingPolicy {
    fun shouldShowOnboarding(
        hasOnboardingDonePref: Boolean,
        onboardingDonePrefValue: Boolean,
        hasBatchPref: Boolean,
        hasSampleSeededPref: Boolean,
        hasBuiltinEventsInDb: Boolean
    ): Boolean {
        if (hasOnboardingDonePref) {
            return !onboardingDonePrefValue
        }
        val existingInstall = hasBatchPref || hasSampleSeededPref || hasBuiltinEventsInDb
        return !existingInstall
    }
}

data class BatchSwitchPlan(
    val eventsToDelete: List<TimetableEvent>,
    val retaggedKeptEvents: List<TimetableEvent>,
    val eventsToInsert: List<TimetableEvent>,
    val keptCount: Int
)

object BatchSwitchPlanner {
    private const val POSTING_SERIES_PREFIX = "posting|"

    fun isPreservedEditedNonPosting(event: TimetableEvent): Boolean {
        if (!event.isEdited) return false
        val series = event.seriesId.orEmpty()
        return !series.startsWith(POSTING_SERIES_PREFIX)
    }

    fun planSwitch(
        existingBuiltin: List<TimetableEvent>,
        generatedEvents: List<TimetableEvent>,
        now: Long = System.currentTimeMillis()
    ): BatchSwitchPlan {
        val kept = mutableListOf<TimetableEvent>()
        val toDelete = mutableListOf<TimetableEvent>()

        existingBuiltin.forEach { ev ->
            if (isPreservedEditedNonPosting(ev)) {
                kept.add(ev)
            } else {
                toDelete.add(ev)
            }
        }

        val targetPackageTag = generatedEvents.firstOrNull()?.packageTag
        val retaggedKept = kept.mapNotNull { ev ->
            if (targetPackageTag != null && ev.packageTag != targetPackageTag) {
                ev.copy(packageTag = targetPackageTag, updatedAt = now)
            } else {
                null
            }
        }

        val keptSlotKeys = kept.mapNotNull { it.slotKey }.toSet()
        val toInsert = generatedEvents.filter { candidate ->
            candidate.slotKey == null || candidate.slotKey !in keptSlotKeys
        }

        return BatchSwitchPlan(
            eventsToDelete = toDelete,
            retaggedKeptEvents = retaggedKept,
            eventsToInsert = toInsert,
            keptCount = kept.size
        )
    }
}

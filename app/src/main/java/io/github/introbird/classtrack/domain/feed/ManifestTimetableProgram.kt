package io.github.introbird.classtrack.domain.feed

import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.timetable.ProgramBatch
import io.github.introbird.classtrack.domain.timetable.TimetableProgram
import io.github.introbird.classtrack.domain.timetable.TimetableSourceType
import io.github.introbird.classtrack.domain.timetable.UpcomingTimetableProgram

data class ManifestTimetableProgram(
    override val id: String,
    override val title: String,
    override val subtitle: String,
    override val batches: List<ProgramBatch>,
    val feedUrl: String? = null
) : TimetableProgram {
    override val sourceType: TimetableSourceType = TimetableSourceType.CSV
    override val isAvailable: Boolean = true
    override val hasBatches: Boolean = batches.isNotEmpty()
    override val defaultBatchCode: String = batches.firstOrNull()?.code ?: ""
    override val minRoll: Int = batches.mapNotNull { it.rollFrom }.minOrNull() ?: 0
    override val maxRoll: Int = batches.mapNotNull { it.rollTo }.maxOrNull() ?: 0

    override fun generate(batchCode: String): List<TimetableEvent> = emptyList()
}

object FeedCatalogResolver {

    fun resolvePrograms(manifest: ParsedManifest?): List<TimetableProgram> {
        if (manifest == null) {
            return emptyList()
        }

        if (manifest.programs.isEmpty()) {
            if (manifest.feeds.isEmpty() && manifest.batches.isEmpty()) {
                return emptyList()
            }
            val globalBatches = toProgramBatches(manifest.batches)
            val feedEntry = manifest.feedFor(FeedKind.TIMETABLE, "*")
                ?: manifest.feedFor(FeedKind.PATTERN, "*")
                ?: manifest.feedFor(FeedKind.ROTATION, "*")
                ?: manifest.feeds.firstOrNull()
            return listOf(
                ManifestTimetableProgram(
                    id = "*",
                    title = "Class schedule",
                    subtitle = if (globalBatches.isNotEmpty()) "${globalBatches.size} batches · Live feed" else "Live timetable feed",
                    batches = globalBatches,
                    feedUrl = feedEntry?.url
                )
            )
        }

        return manifest.programs.map { entry ->
            val rawBatches = manifest.batchesForProgram(entry.programId)
                .ifEmpty { manifest.batchesForProgram("*") }
            val manifestBatches = toProgramBatches(rawBatches)

            if (entry.isAvailable) {
                val feedEntry = manifest.feedFor(FeedKind.TIMETABLE, entry.programId)
                    ?: manifest.feedFor(FeedKind.PATTERN, entry.programId)
                    ?: manifest.feedFor(FeedKind.ROTATION, entry.programId)
                val subtitle = if (manifestBatches.isNotEmpty()) {
                    "${manifestBatches.size} batches · Live timetable feed"
                } else {
                    "Live timetable feed"
                }
                ManifestTimetableProgram(
                    id = entry.programId,
                    title = entry.title,
                    subtitle = subtitle,
                    batches = manifestBatches,
                    feedUrl = feedEntry?.url
                )
            } else {
                UpcomingTimetableProgram(
                    id = entry.programId,
                    title = entry.title,
                    subtitle = "Schedule feed coming soon"
                )
            }
        }
    }

    fun toProgramBatches(rawBatches: List<ManifestBatch>): List<ProgramBatch> {
        return rawBatches.map { mb ->
            val code = mb.batchCode.trim().uppercase()
            val subBatch = code.dropWhile { it.isLetter() }.toIntOrNull() ?: 1
            ProgramBatch(
                code = code,
                letter = mb.letter,
                subBatch = subBatch,
                rollFrom = mb.rollFrom,
                rollTo = mb.rollTo
            )
        }
    }
}

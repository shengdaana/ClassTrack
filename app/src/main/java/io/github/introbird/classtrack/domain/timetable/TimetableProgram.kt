package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent

data class ProgramBatch(
    val code: String,
    val letter: Char,
    val subBatch: Int,
    val rollFrom: Int? = null,
    val rollTo: Int? = null
)

interface TimetableProgram {
    val id: String
    val title: String
    val subtitle: String
    val sourceType: TimetableSourceType
    val isAvailable: Boolean
    val hasBatches: Boolean
    val defaultBatchCode: String
    val minRoll: Int
    val maxRoll: Int
    val batches: List<ProgramBatch>

    val hasRollRanges: Boolean
        get() = batches.any { it.rollFrom != null && it.rollTo != null }

    fun resolveBatchForRoll(roll: Int): ProgramBatch? =
        batches.firstOrNull {
            val from = it.rollFrom
            val to = it.rollTo
            from != null && to != null && roll in from..to
        }

    fun letterRangeFor(letter: Char): IntRange? {
        val matching = batches.filter { it.letter == letter && it.rollFrom != null && it.rollTo != null }
        if (matching.isEmpty()) return null
        return matching.minOf { it.rollFrom!! }..matching.maxOf { it.rollTo!! }
    }

    fun generate(batchCode: String): List<TimetableEvent> = emptyList()
}

data class UpcomingTimetableProgram(
    override val id: String,
    override val title: String,
    override val subtitle: String,
    override val sourceType: TimetableSourceType = TimetableSourceType.CSV,
    override val isAvailable: Boolean = false,
    override val hasBatches: Boolean = false
) : TimetableProgram {
    override val defaultBatchCode: String = ""
    override val minRoll: Int = 0
    override val maxRoll: Int = 0
    override val batches: List<ProgramBatch> = emptyList()

    override fun generate(batchCode: String): List<TimetableEvent> = emptyList()
}

object EmptyTimetableProgram : TimetableProgram {
    override val id: String = ""
    override val title: String = "No class set up yet"
    override val subtitle: String = "Add a class link or CSV file"
    override val sourceType: TimetableSourceType = TimetableSourceType.CSV
    override val isAvailable: Boolean = false
    override val hasBatches: Boolean = false
    override val defaultBatchCode: String = ""
    override val minRoll: Int = 0
    override val maxRoll: Int = 0
    override val batches: List<ProgramBatch> = emptyList()

    override fun generate(batchCode: String): List<TimetableEvent> = emptyList()
}

object TimetableRegistry {
    const val DEFAULT_PROGRAM_ID = ""
    const val CUSTOM_CSV_PROGRAM_ID = "custom-csv"

    val programs: List<TimetableProgram> = emptyList()

    val defaultProgram: TimetableProgram = EmptyTimetableProgram

    fun findProgram(
        id: String?,
        catalog: List<TimetableProgram> = emptyList()
    ): TimetableProgram {
        val clean = id?.trim().orEmpty()
        catalog.firstOrNull { it.id.equals(clean, ignoreCase = true) && it.isAvailable }?.let { return it }
        catalog.firstOrNull { it.isAvailable }?.let { return it }
        return EmptyTimetableProgram
    }

    fun isCustomCsv(id: String?): Boolean = id?.trim().equals(CUSTOM_CSV_PROGRAM_ID, ignoreCase = true)
}

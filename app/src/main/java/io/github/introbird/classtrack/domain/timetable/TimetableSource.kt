package io.github.introbird.classtrack.domain.timetable

import io.github.introbird.classtrack.data.model.TimetableEvent

enum class TimetableSourceType {
    CSV
}

interface TimetableSource {
    val sourceId: String
    val sourceType: TimetableSourceType

    fun loadEvents(batchCode: String? = null): List<TimetableEvent>
}

class PlaceholderRemoteTimetableSource(
    override val sourceId: String
) : TimetableSource {
    override val sourceType: TimetableSourceType = TimetableSourceType.CSV

    override fun loadEvents(batchCode: String?): List<TimetableEvent> = emptyList()
}

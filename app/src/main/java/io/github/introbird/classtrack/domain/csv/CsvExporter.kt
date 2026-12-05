package io.github.introbird.classtrack.domain.csv

import io.github.introbird.classtrack.data.model.TimetableEvent

class CsvExporter {
    fun exportToCsv(events: List<TimetableEvent>): String {
        val sb = StringBuilder()
        sb.append("date,startTime,endTime,subject,topic,faculty,venue,eventType,isCancelled,packageTag,seriesId,color\n")

        for (e in events) {
            sb.append(escape(e.date)).append(",")
            sb.append(escape(e.startTime)).append(",")
            sb.append(escape(e.endTime)).append(",")
            sb.append(escape(e.subject)).append(",")
            sb.append(escape(e.topic ?: "")).append(",")
            sb.append(escape(e.faculty ?: "")).append(",")
            sb.append(escape(e.venue ?: "")).append(",")
            sb.append(e.eventType.name).append(",")
            sb.append(e.isCancelled).append(",")
            sb.append(escape(e.packageTag ?: "")).append(",")
            sb.append(escape(e.seriesId ?: "")).append(",")
            sb.append(escape(e.color ?: "")).append("\n")
        }
        return sb.toString()
    }

    private fun escape(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }
}

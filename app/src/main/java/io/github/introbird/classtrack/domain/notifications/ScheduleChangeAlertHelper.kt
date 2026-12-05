package io.github.introbird.classtrack.domain.notifications

import io.github.introbird.classtrack.data.model.TimetableChange
import io.github.introbird.classtrack.domain.feed.FeedTimetableParser
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ScheduleChangeAlertDigest(
    val newChangesCount: Int,
    val title: String,
    val body: String,
    val firstEventDateIso: String?,
    val newlyAlertedFingerprints: Set<String>
)

object ScheduleChangeAlertHelper {

    const val DEFAULT_HORIZON_DAYS = 14L
    private val dateDisplayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    fun fingerprintFor(change: TimetableChange): String {
        return listOf(
            change.id.trim(),
            change.date.trim(),
            change.startTime.trim(),
            change.endTime.trim(),
            change.normalizedAction(),
            change.subject?.trim().orEmpty(),
            change.venue?.trim().orEmpty(),
            change.batch?.trim().orEmpty()
        ).joinToString("|")
    }

    fun buildDigest(
        changes: List<TimetableChange>,
        batchCode: String?,
        alreadyAlertedFingerprints: Set<String>,
        today: LocalDate = LocalDate.now(),
        horizonDays: Long = DEFAULT_HORIZON_DAYS,
        use24Hour: Boolean = true
    ): ScheduleChangeAlertDigest? {
        if (changes.isEmpty()) return null
        val horizonEnd = today.plusDays(horizonDays.coerceAtLeast(1L))

        val matchingNew = changes
            .mapNotNull { change ->
                val date = runCatching { LocalDate.parse(change.date.trim()) }.getOrNull()
                    ?: return@mapNotNull null
                if (date.isBefore(today) || date.isAfter(horizonEnd)) return@mapNotNull null
                if (!FeedTimetableParser.matchesBatch(change.batch, batchCode)) return@mapNotNull null
                val fp = fingerprintFor(change)
                if (fp in alreadyAlertedFingerprints) return@mapNotNull null
                Triple(date, change, fp)
            }
            .sortedWith(
                compareBy<Triple<LocalDate, TimetableChange, String>> { it.first }
                    .thenBy { it.second.startTime }
            )

        if (matchingNew.isEmpty()) return null

        val count = matchingNew.size
        val title = if (count == 1) {
            "1 upcoming schedule change"
        } else {
            "$count upcoming schedule changes"
        }

        val lines = matchingNew.take(3).map { (date, change, _) ->
            val dateLabel = date.format(dateDisplayFmt)
            val timeLabel = TimeFormatHelper.formatTime(change.startTime, use24Hour)
            val actionWord = when (change.normalizedAction()) {
                TimetableChange.ACTION_CANCEL -> "Cancelled"
                TimetableChange.ACTION_ADD -> "Added"
                else -> "Replaced"
            }
            val subj = change.subject?.trim()?.takeIf { it.isNotEmpty() } ?: "Class"
            "$dateLabel ($timeLabel): $actionWord · $subj"
        }
        val extraLine = if (count > 3) "\n+${count - 3} more in the next ${horizonDays.toInt()} days" else ""

        return ScheduleChangeAlertDigest(
            newChangesCount = count,
            title = title,
            body = lines.joinToString("\n") + extraLine,
            firstEventDateIso = matchingNew.first().second.date.trim(),
            newlyAlertedFingerprints = matchingNew.map { it.third }.toSet()
        )
    }
}

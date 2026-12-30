package io.github.introbird.classtrack.domain.notifications

import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.EventType
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.FaTopicCodec
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class NotificationPreferences(
    val notifyClasses: Boolean,
    val notifyPersonal: Boolean,
    val notifyDeadlines: Boolean,
    val leadMinutes: Int,
    val notifyAssessments: Boolean = false,
    val mutedAssessmentIds: Set<String> = emptySet(),
    val mutedAssignmentIds: Set<String> = emptySet(),
    val use24Hour: Boolean = true
) {
    val anyEnabled: Boolean
        get() = notifyClasses || notifyPersonal || notifyDeadlines || notifyAssessments
}

data class ScheduledNotificationTrigger(
    val requestCode: Int,
    val notificationId: Int,
    val channelId: String,
    val triggerAtMillis: Long,
    val title: String,
    val body: String,
    val stableKey: String,
    val eventDateIso: String? = null,
    val autoCancelAtMillis: Long? = null,
    val isNextClass: Boolean = false,
    val assignmentId: String? = null,
    val eventId: String? = null
)

data class NotificationPlan(
    val triggers: List<ScheduledNotificationTrigger>,
    val dailyRolloverAtMillis: Long?
)

object NotificationTriggerCalculator {

    const val CHANNEL_NEXT_CLASS = "classtrack_next_class"
    const val LEGACY_CHANNEL_CLASSES = "classtrack_classes"
    const val CHANNEL_REMINDERS = "classtrack_reminders"
    const val CHANNEL_ASSIGNMENTS = "classtrack_assignments"
    const val CHANNEL_ASSESSMENTS = "classtrack_assessments"
    const val CHANNEL_UPDATES = "classtrack_updates"
    const val CHANNEL_ANNOUNCEMENTS = "classtrack_announcements"
    const val CHANNEL_SCHEDULE_CHANGES = "classtrack_schedule_changes"

    const val NEXT_CLASS_NOTIFICATION_ID = 1001
    const val FEED_UPDATE_NOTIFICATION_ID = 1002
    const val ANNOUNCEMENT_NOTIFICATION_ID = 1003
    const val SCHEDULE_CHANGES_NOTIFICATION_ID = 1004

    const val EVENT_HORIZON_MS = 72L * 3600_000L
    const val DEADLINE_HORIZON_MS = 7L * 24L * 3600_000L
    const val MAX_TRIGGERS = 150

    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    fun computePlan(
        events: List<TimetableEvent>,
        assignments: List<AssignmentItem>,
        prefs: NotificationPreferences,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        personalReminders: List<PersonalReminder> = emptyList()
    ): NotificationPlan {
        if (!prefs.anyEnabled) {
            return NotificationPlan(triggers = emptyList(), dailyRolloverAtMillis = null)
        }

        val triggers = mutableListOf<ScheduledNotificationTrigger>()
        val eventHorizonEnd = nowMillis + EVENT_HORIZON_MS
        val deadlineHorizonEnd = nowMillis + DEADLINE_HORIZON_MS
        val leadMs = prefs.leadMinutes.coerceIn(5, 120) * 60_000L

        if (prefs.notifyClasses || prefs.notifyPersonal) {
            for (event in events) {
                if (event.isCancelled) continue
                if (event.eventType == EventType.HOLIDAY) continue
                if (FaTopicCodec.isFaEvent(event)) continue
                if (event.eventType == EventType.EXAM && prefs.notifyAssessments) continue

                val isPersonal = event.eventType == EventType.PERSONAL
                if (isPersonal && !prefs.notifyPersonal) continue
                if (!isPersonal && !prefs.notifyClasses) continue

                val startMillis = parseDateTimeMillis(event.date, event.startTime, zoneId) ?: continue
                val triggerAt = startMillis - leadMs
                if (triggerAt <= nowMillis || triggerAt > eventHorizonEnd) continue

                val venueClean = event.venue?.trim()?.takeIf { it.isNotEmpty() }
                val key = "event|${event.id}|$triggerAt"
                val code = stableRequestCode(key)

                val startDisplay = TimeFormatHelper.formatTime(event.startTime, prefs.use24Hour)
                val endDisplay = TimeFormatHelper.formatTime(event.endTime, prefs.use24Hour)

                if (isPersonal) {
                    val venueSuffix = venueClean?.let { " · $it" }.orEmpty()
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_REMINDERS,
                            triggerAtMillis = triggerAt,
                            title = event.subject,
                            body = "Reminder at $startDisplay$venueSuffix",
                            stableKey = key,
                            eventDateIso = event.date.trim(),
                            autoCancelAtMillis = null,
                            isNextClass = false
                        )
                    )
                } else {
                    val venueSegment = venueClean?.let { " · $it" }.orEmpty()
                    val title = "Next: ${event.subject} · $startDisplay$venueSegment"
                    val detailParts = listOfNotNull(
                        event.topic?.trim()?.takeIf { it.isNotEmpty() },
                        event.faculty?.trim()?.takeIf { it.isNotEmpty() }
                    )
                    val body = if (detailParts.isNotEmpty()) {
                        detailParts.joinToString(" · ")
                    } else {
                        "$startDisplay – $endDisplay"
                    }
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = NEXT_CLASS_NOTIFICATION_ID,
                            channelId = CHANNEL_NEXT_CLASS,
                            triggerAtMillis = triggerAt,
                            title = title,
                            body = body,
                            stableKey = key,
                            eventDateIso = event.date.trim(),
                            autoCancelAtMillis = startMillis,
                            isNextClass = true
                        )
                    )
                }
            }
        }

        if (prefs.notifyPersonal && personalReminders.isNotEmpty()) {
            val horizonEndDate = Instant.ofEpochMilli(eventHorizonEnd + leadMs).atZone(zoneId).toLocalDate()
            for (reminder in personalReminders) {
                if (reminder.isDone || !reminder.isReminderEnabled) continue
                val baseDate = parseDate(reminder.date) ?: continue
                val time = try {
                    LocalTime.parse(reminder.time.trim(), timeFormatter)
                } catch (_: Exception) {
                    continue
                }
                val occurrenceDates = buildList {
                    when (reminder.repeatRule.uppercase()) {
                        PersonalReminder.REPEAT_DAILY -> {
                            var cursor = baseDate
                            val minDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
                            if (cursor.isBefore(minDate)) {
                                cursor = minDate
                            }
                            while (!cursor.isAfter(horizonEndDate)) {
                                add(cursor)
                                cursor = cursor.plusDays(1)
                            }
                        }
                        PersonalReminder.REPEAT_WEEKLY -> {
                            var cursor = baseDate
                            val minDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
                            while (cursor.isBefore(minDate)) {
                                cursor = cursor.plusWeeks(1)
                            }
                            while (!cursor.isAfter(horizonEndDate)) {
                                add(cursor)
                                cursor = cursor.plusWeeks(1)
                            }
                        }
                        else -> add(baseDate)
                    }
                }
                val startDisplay = TimeFormatHelper.formatTime(reminder.time, prefs.use24Hour)
                val notesClean = reminder.notes?.trim()?.takeIf { it.isNotEmpty() }
                for (occDate in occurrenceDates) {
                    val occurrenceMillis = occDate.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
                    val triggerAt = occurrenceMillis - leadMs
                    if (triggerAt <= nowMillis || triggerAt > eventHorizonEnd) continue
                    val key = "prem|${reminder.id}|$triggerAt"
                    val code = stableRequestCode(key)
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_REMINDERS,
                            triggerAtMillis = triggerAt,
                            title = reminder.title,
                            body = if (notesClean != null) "Reminder at $startDisplay · $notesClean" else "Reminder at $startDisplay",
                            stableKey = key,
                            eventDateIso = occDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                            autoCancelAtMillis = null,
                            isNextClass = false
                        )
                    )
                }
            }
        }

        if (prefs.notifyDeadlines) {
            for (item in assignments) {
                if (item.isDone) continue
                if (item.id in prefs.mutedAssignmentIds) continue
                val deadlineStr = item.deadline?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val deadlineDate = parseDate(deadlineStr) ?: continue

                val eveningBeforeMillis = deadlineDate.minusDays(1)
                    .atTime(19, 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()

                if (eveningBeforeMillis in (nowMillis + 1)..deadlineHorizonEnd) {
                    val key = "assign_eve|${item.id}|$eveningBeforeMillis"
                    val code = stableRequestCode(key)
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_ASSIGNMENTS,
                            triggerAtMillis = eveningBeforeMillis,
                            title = "Due tomorrow · ${item.subject}",
                            body = item.text,
                            stableKey = key,
                            eventDateIso = item.date.trim(),
                            autoCancelAtMillis = null,
                            isNextClass = false,
                            assignmentId = item.id
                        )
                    )
                }

                val morningOfMillis = deadlineDate
                    .atTime(8, 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()

                if (morningOfMillis in (nowMillis + 1)..deadlineHorizonEnd) {
                    val key = "assign_day|${item.id}|$morningOfMillis"
                    val code = stableRequestCode(key)
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_ASSIGNMENTS,
                            triggerAtMillis = morningOfMillis,
                            title = "Due today · ${item.subject}",
                            body = item.text,
                            stableKey = key,
                            eventDateIso = item.date.trim(),
                            autoCancelAtMillis = null,
                            isNextClass = false,
                            assignmentId = item.id
                        )
                    )
                }
            }
        }

        if (prefs.notifyAssessments) {
            for (event in events) {
                if (event.isCancelled) continue
                if (event.eventType != EventType.EXAM && !FaTopicCodec.isFaEvent(event)) continue
                if (event.id in prefs.mutedAssessmentIds) continue
                val examDate = parseDate(event.date) ?: continue
                val startMillis = parseDateTimeMillis(event.date, event.startTime, zoneId) ?: continue

                val startDisplay = TimeFormatHelper.formatTime(event.startTime, prefs.use24Hour)
                val endDisplay = TimeFormatHelper.formatTime(event.endTime, prefs.use24Hour)

                val eveningBeforeMillis = examDate.minusDays(1)
                    .atTime(19, 0)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()

                if (eveningBeforeMillis in (nowMillis + 1)..deadlineHorizonEnd) {
                    val key = "assess_eve|${event.id}|$eveningBeforeMillis"
                    val code = stableRequestCode(key)
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_ASSESSMENTS,
                            triggerAtMillis = eveningBeforeMillis,
                            title = NotificationDefaults.formatAssessmentEveningTitle(event.subject),
                            body = NotificationDefaults.formatAssessmentEveningBody(
                                startDisplay = startDisplay,
                                endDisplay = endDisplay,
                                venue = event.venue
                            ),
                            stableKey = key,
                            eventDateIso = event.date.trim(),
                            autoCancelAtMillis = null,
                            isNextClass = false,
                            eventId = event.id
                        )
                    )
                }

                val oneHourBeforeMillis = startMillis - 60L * 60_000L
                if (oneHourBeforeMillis in (nowMillis + 1)..deadlineHorizonEnd) {
                    val key = "assess_1h|${event.id}|$oneHourBeforeMillis"
                    val code = stableRequestCode(key)
                    triggers.add(
                        ScheduledNotificationTrigger(
                            requestCode = code,
                            notificationId = code,
                            channelId = CHANNEL_ASSESSMENTS,
                            triggerAtMillis = oneHourBeforeMillis,
                            title = NotificationDefaults.formatAssessmentOneHourTitle(
                                subject = event.subject,
                                startDisplay = startDisplay
                            ),
                            body = NotificationDefaults.formatAssessmentOneHourBody(event.venue),
                            stableKey = key,
                            eventDateIso = event.date.trim(),
                            autoCancelAtMillis = null,
                            isNextClass = false,
                            eventId = event.id
                        )
                    )
                }
            }
        }

        val sortedCapped = triggers
            .sortedBy { it.triggerAtMillis }
            .distinctBy { it.requestCode }
            .take(MAX_TRIGGERS)

        return NotificationPlan(
            triggers = sortedCapped,
            dailyRolloverAtMillis = computeNextRolloverMillis(nowMillis, zoneId)
        )
    }

    fun computeNextRolloverMillis(
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val nowZoned = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val todayRollover = nowZoned.toLocalDate().atTime(0, 5).atZone(zoneId).toInstant().toEpochMilli()
        return if (todayRollover > nowMillis) {
            todayRollover
        } else {
            nowZoned.toLocalDate().plusDays(1).atTime(0, 5).atZone(zoneId).toInstant().toEpochMilli()
        }
    }

    private fun parseDate(dateStr: String): LocalDate? {
        return try {
            LocalDate.parse(dateStr.trim())
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDateTimeMillis(dateStr: String, timeStr: String, zoneId: ZoneId): Long? {
        return try {
            val date = LocalDate.parse(dateStr.trim())
            val time = LocalTime.parse(timeStr.trim(), timeFormatter)
            date.atTime(time).atZone(zoneId).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    fun assignmentNotificationIds(
        item: AssignmentItem,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<Int> {
        val deadlineStr = item.deadline?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        val deadlineDate = parseDate(deadlineStr) ?: return emptyList()
        val eveningBeforeMillis = deadlineDate.minusDays(1)
            .atTime(19, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        val morningOfMillis = deadlineDate
            .atTime(8, 0)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
        return listOf(
            stableRequestCode("assign_eve|${item.id}|$eveningBeforeMillis"),
            stableRequestCode("assign_day|${item.id}|$morningOfMillis")
        )
    }

    private fun stableRequestCode(key: String): Int {
        val positive = (key.hashCode().toLong() and 0x7FFFFFFFL) % 800_000_000L
        return positive.toInt() + 2_000 // Keep well above fixed NEXT_CLASS_NOTIFICATION_ID = 1001
    }
}

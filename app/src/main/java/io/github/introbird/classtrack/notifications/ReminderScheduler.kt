package io.github.introbird.classtrack.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AssignmentItem
import io.github.introbird.classtrack.data.model.PersonalReminder
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.notifications.NotificationPreferences
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object ReminderScheduler {

    private const val PREFS_SETTINGS = "student_utility_prefs"
    private const val PREFS_ALARMS = "classtrack_alarm_prefs"
    private const val KEY_SCHEDULED_CODES = "scheduled_request_codes"
    private const val KEY_ASSIGNMENT_TRIGGER_MAP = "scheduled_assignment_trigger_map"
    private const val REQUEST_CODE_MIDNIGHT_ROLLOVER = 900_000_001

    private const val KEY_NOTIFY_CLASSES = "notify_classes"
    private const val KEY_NOTIFY_PERSONAL = "notify_personal"
    private const val KEY_NOTIFY_DEADLINES = "notify_deadlines"
    private const val KEY_NOTIFY_ASSESSMENTS = "notify_assessments"
    private const val KEY_NOTIFY_LEAD_MINUTES = "notify_lead_minutes"
    private const val KEY_MUTED_ASSESSMENT_IDS = "muted_assessment_ids"
    private const val KEY_MUTED_ASSIGNMENT_IDS = "muted_assignment_ids"

    fun readPreferences(context: Context): NotificationPreferences {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        return NotificationPreferences(
            notifyClasses = prefs.getBoolean(KEY_NOTIFY_CLASSES, false),
            notifyPersonal = prefs.getBoolean(KEY_NOTIFY_PERSONAL, false),
            notifyDeadlines = prefs.getBoolean(KEY_NOTIFY_DEADLINES, false),
            leadMinutes = prefs.getInt(KEY_NOTIFY_LEAD_MINUTES, 10),
            notifyAssessments = prefs.getBoolean(KEY_NOTIFY_ASSESSMENTS, false),
            mutedAssessmentIds = prefs.getStringSet(KEY_MUTED_ASSESSMENT_IDS, emptySet()).orEmpty().toSet(),
            mutedAssignmentIds = prefs.getStringSet(KEY_MUTED_ASSIGNMENT_IDS, emptySet()).orEmpty().toSet(),
            use24Hour = TimeFormatHelper.resolveUse24Hour(context)
        )
    }

    fun getMutedAssessmentIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_MUTED_ASSESSMENT_IDS, emptySet()).orEmpty().toSet()
    }

    fun setAssessmentReminderEnabled(context: Context, eventId: String, enabled: Boolean): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_MUTED_ASSESSMENT_IDS, emptySet()).orEmpty().toMutableSet()
        if (enabled) {
            updated.remove(eventId)
        } else {
            updated.add(eventId)
        }
        val persisted = HashSet(updated)
        prefs.edit().putStringSet(KEY_MUTED_ASSESSMENT_IDS, persisted).apply()
        return persisted
    }

    fun getMutedAssignmentIds(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_MUTED_ASSIGNMENT_IDS, emptySet()).orEmpty().toSet()
    }

    fun setAssignmentReminderEnabled(context: Context, assignmentId: String, enabled: Boolean): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_MUTED_ASSIGNMENT_IDS, emptySet()).orEmpty().toMutableSet()
        if (enabled) {
            updated.remove(assignmentId)
        } else {
            updated.add(assignmentId)
        }
        val persisted = HashSet(updated)
        prefs.edit().putStringSet(KEY_MUTED_ASSIGNMENT_IDS, persisted).apply()
        return persisted
    }

    suspend fun rescheduleFromStorage(context: Context) {
        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val rawEvents = db.timetableEventDao().getAllEvents().first()
        val changes = db.timetableChangeDao().getAllChangesList()
        val batchCode = appContext
            .getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            .getString("batch", null)
        val events = CompositeScheduleEngine
            .compose(rawEvents, changes, batchCode)
            .events
        val assignments = db.assignmentDao().getAllAssignments().first()
        val personalReminders = db.personalReminderDao().getAllRemindersList()
        val prefs = readPreferences(appContext)
        rescheduleFromData(appContext, events, assignments, prefs, personalReminders = personalReminders)
    }

    fun rescheduleFromData(
        context: Context,
        events: List<TimetableEvent>,
        assignments: List<AssignmentItem>,
        prefs: NotificationPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        personalReminders: List<PersonalReminder> = emptyList()
    ) {
        val appContext = context.applicationContext
        NotificationChannels.ensureCreated(appContext)

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val alarmPrefs = appContext.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)

        // 1. Cancel every previously scheduled notification alarm & midnight rollover
        val previousCodes = alarmPrefs.getStringSet(KEY_SCHEDULED_CODES, emptySet()).orEmpty()
        for (rawCode in previousCodes) {
            val code = rawCode.toIntOrNull() ?: continue
            cancelAlarm(appContext, alarmManager, code, ClassTrackAlarmReceiver.ACTION_SHOW_NOTIFICATION)
        }
        cancelAlarm(
            appContext,
            alarmManager,
            REQUEST_CODE_MIDNIGHT_ROLLOVER,
            ClassTrackAlarmReceiver.ACTION_RESCHEDULE_DAILY
        )

        if (!prefs.anyEnabled) {
            alarmPrefs.edit()
                .remove(KEY_SCHEDULED_CODES)
                .remove(KEY_ASSIGNMENT_TRIGGER_MAP)
                .apply()
            return
        }

        // 2. Compute upcoming trigger plan
        val plan = NotificationTriggerCalculator.computePlan(
            events = events,
            assignments = assignments,
            prefs = prefs,
            nowMillis = nowMillis,
            personalReminders = personalReminders
        )

        val scheduledCodes = mutableSetOf<String>()
        val assignmentTriggerEntries = mutableSetOf<String>()
        for (trigger in plan.triggers) {
            val intent = Intent(appContext, ClassTrackAlarmReceiver::class.java).apply {
                action = ClassTrackAlarmReceiver.ACTION_SHOW_NOTIFICATION
                putExtra(ClassTrackAlarmReceiver.EXTRA_NOTIFICATION_ID, trigger.notificationId)
                putExtra(ClassTrackAlarmReceiver.EXTRA_CHANNEL_ID, trigger.channelId)
                putExtra(ClassTrackAlarmReceiver.EXTRA_TITLE, trigger.title)
                putExtra(ClassTrackAlarmReceiver.EXTRA_BODY, trigger.body)
                putExtra(ClassTrackAlarmReceiver.EXTRA_EVENT_DATE, trigger.eventDateIso)
                putExtra(
                    ClassTrackAlarmReceiver.EXTRA_AUTO_CANCEL_AT_MILLIS,
                    trigger.autoCancelAtMillis ?: -1L
                )
                putExtra(ClassTrackAlarmReceiver.EXTRA_IS_NEXT_CLASS, trigger.isNextClass)
                trigger.eventId?.let { evId ->
                    putExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_EVENT_ID, evId)
                }
            }
            val pending = PendingIntent.getBroadcast(
                appContext,
                trigger.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleIdleAware(alarmManager, trigger.triggerAtMillis, pending)
            scheduledCodes.add(trigger.requestCode.toString())
            trigger.assignmentId?.let { aId ->
                assignmentTriggerEntries.add("${trigger.requestCode}|$aId")
            }
        }

        // 3. Schedule daily 00:05 rollover reschedule
        plan.dailyRolloverAtMillis?.let { rolloverMillis ->
            val rolloverIntent = Intent(appContext, ClassTrackAlarmReceiver::class.java).apply {
                action = ClassTrackAlarmReceiver.ACTION_RESCHEDULE_DAILY
            }
            val rolloverPending = PendingIntent.getBroadcast(
                appContext,
                REQUEST_CODE_MIDNIGHT_ROLLOVER,
                rolloverIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleIdleAware(alarmManager, rolloverMillis, rolloverPending)
        }

        alarmPrefs.edit()
            .putStringSet(KEY_SCHEDULED_CODES, scheduledCodes)
            .putStringSet(KEY_ASSIGNMENT_TRIGGER_MAP, assignmentTriggerEntries)
            .apply()
    }

    fun cancelForRemovedAssignments(
        context: Context,
        removedAssignments: List<AssignmentItem>
    ) {
        if (removedAssignments.isEmpty()) return
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val alarmPrefs = appContext.getSharedPreferences(PREFS_ALARMS, Context.MODE_PRIVATE)
        val removedIds = removedAssignments.map { it.id }.toSet()

        val trackedEntries = alarmPrefs.getStringSet(KEY_ASSIGNMENT_TRIGGER_MAP, emptySet()).orEmpty()
        val remainingEntries = mutableSetOf<String>()
        val codesToCancel = mutableSetOf<Int>()

        for (entry in trackedEntries) {
            val sep = entry.indexOf('|')
            if (sep <= 0) continue
            val code = entry.substring(0, sep).toIntOrNull()
            val assignmentId = entry.substring(sep + 1)
            if (assignmentId in removedIds && code != null) {
                codesToCancel.add(code)
            } else {
                remainingEntries.add(entry)
            }
        }

        for (item in removedAssignments) {
            codesToCancel.addAll(NotificationTriggerCalculator.assignmentNotificationIds(item))
        }

        val notifManager = NotificationManagerCompat.from(appContext)
        for (code in codesToCancel) {
            if (alarmManager != null) {
                cancelAlarm(appContext, alarmManager, code, ClassTrackAlarmReceiver.ACTION_SHOW_NOTIFICATION)
            }
            runCatching { notifManager.cancel(code) }
        }

        val remainingCodes = alarmPrefs.getStringSet(KEY_SCHEDULED_CODES, emptySet()).orEmpty()
            .filterNot { it.toIntOrNull() in codesToCancel }
            .toSet()

        alarmPrefs.edit()
            .putStringSet(KEY_SCHEDULED_CODES, remainingCodes)
            .putStringSet(KEY_ASSIGNMENT_TRIGGER_MAP, remainingEntries)
            .apply()
    }

    fun sendSampleNextClassNotification(context: Context): Boolean {
        val appContext = context.applicationContext
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val use24Hour = TimeFormatHelper.resolveUse24Hour(appContext)
        val startDisplay = TimeFormatHelper.formatTime("09:00", use24Hour)
        val rangeDisplay = TimeFormatHelper.formatTimeRange("09:00", "10:00", use24Hour, separator = " – ")
        return ClassTrackAlarmReceiver.postNotification(
            context = appContext,
            notificationId = NotificationTriggerCalculator.NEXT_CLASS_NOTIFICATION_ID,
            channelId = NotificationTriggerCalculator.CHANNEL_NEXT_CLASS,
            title = "Next: Physics · $startDisplay",
            body = "$rangeDisplay · Sample next-class alert",
            eventDateIso = todayIso,
            autoCancelAtMillis = System.currentTimeMillis() + 10 * 60_000L,
            isNextClass = true
        )
    }

    private fun scheduleIdleAware(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        try {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } catch (_: SecurityException) {
            // Gracefully ignore if OS denies alarm scheduling
        }
    }

    private fun cancelAlarm(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        actionName: String
    ) {
        val intent = Intent(context, ClassTrackAlarmReceiver::class.java).apply {
            action = actionName
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }
}

package io.github.introbird.classtrack.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.introbird.classtrack.MainActivity
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.domain.feed.FeedAnnouncement
import io.github.introbird.classtrack.domain.feed.FeedPreferences
import io.github.introbird.classtrack.domain.notifications.AnnouncementNotificationPlan
import io.github.introbird.classtrack.domain.notifications.AnnouncementNotificationPlanner
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.domain.notifications.ScheduleChangeAlertHelper
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ClassTrackAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SHOW_NOTIFICATION -> {
                val notificationId = intent.getIntExtra(
                    EXTRA_NOTIFICATION_ID,
                    NotificationTriggerCalculator.NEXT_CLASS_NOTIFICATION_ID
                )
                val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID)
                    ?: NotificationTriggerCalculator.CHANNEL_NEXT_CLASS
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: return
                val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
                val eventDateIso = intent.getStringExtra(EXTRA_EVENT_DATE)
                val autoCancelAtMillis = intent.getLongExtra(EXTRA_AUTO_CANCEL_AT_MILLIS, -1L)
                val isNextClass = intent.getBooleanExtra(EXTRA_IS_NEXT_CLASS, false)
                val targetEventId = intent.getStringExtra(EXTRA_TARGET_EVENT_ID)

                if (isNextClass && autoCancelAtMillis > 0L && System.currentTimeMillis() >= autoCancelAtMillis) {
                    // Class has already started before alarm fired; don't post a stale "Next:" banner
                    return
                }

                postNotification(
                    context = context,
                    notificationId = notificationId,
                    channelId = channelId,
                    title = title,
                    body = body,
                    eventDateIso = eventDateIso,
                    autoCancelAtMillis = autoCancelAtMillis.takeIf { it > 0L },
                    isNextClass = isNextClass,
                    targetEventId = targetEventId
                )
            }

            ACTION_DISMISS_NOTIFICATION -> {
                val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                if (notificationId != -1) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                }
            }

            ACTION_RESCHEDULE_DAILY -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        ReminderScheduler.rescheduleFromStorage(context.applicationContext)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_SHOW_NOTIFICATION = "io.github.introbird.classtrack.notifications.ACTION_SHOW_NOTIFICATION"
        const val ACTION_DISMISS_NOTIFICATION = "io.github.introbird.classtrack.notifications.ACTION_DISMISS_NOTIFICATION"
        const val ACTION_RESCHEDULE_DAILY = "io.github.introbird.classtrack.notifications.ACTION_RESCHEDULE_DAILY"
        const val ACTION_OPEN_DAY_FROM_NOTIFICATION = "io.github.introbird.classtrack.notifications.ACTION_OPEN_DAY"

        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_CHANNEL_ID = "extra_channel_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_EVENT_DATE = "extra_event_date"
        const val EXTRA_AUTO_CANCEL_AT_MILLIS = "extra_auto_cancel_at_millis"
        const val EXTRA_IS_NEXT_CLASS = "extra_is_next_class"
        const val EXTRA_TARGET_DATE = "extra_target_date"
        const val EXTRA_TARGET_PLANNER_TAB = "extra_target_planner_tab"
        const val PLANNER_TAB_ANNOUNCEMENTS = "announcements"
        const val PLANNER_TAB_ASSESSMENTS = "assessments"
        const val EXTRA_TARGET_NAV_TAB = "extra_target_nav_tab"
        const val NAV_TAB_ASSIGNMENTS = "assignments"
        const val EXTRA_TARGET_ASSIGNMENT_ID = "extra_target_assignment_id"
        const val EXTRA_TARGET_ANNOUNCEMENT_ID = "extra_target_announcement_id"
        const val EXTRA_TARGET_EVENT_ID = "extra_target_event_id"

        fun postAnnouncementNotifications(
            context: Context,
            incomingAnnouncements: List<FeedAnnouncement>
        ): Boolean {
            if (incomingAnnouncements.isEmpty()) return false
            val appContext = context.applicationContext
            val feedPrefs = FeedPreferences(appContext)
            if (!feedPrefs.isNotifyAnnouncementsEnabled()) return false

            val plan = AnnouncementNotificationPlanner.plan(
                incomingAnnouncements = incomingAnnouncements,
                alreadyNotifiedIds = feedPrefs.getNotifiedAnnouncementIds()
            )
            if (plan is AnnouncementNotificationPlan.None) return false

            val idsToMark = when (plan) {
                is AnnouncementNotificationPlan.Individual -> plan.allIds
                is AnnouncementNotificationPlan.Summary -> plan.allIds
                AnnouncementNotificationPlan.None -> emptyList()
            }
            // Record immediately so we never notify twice for the same announcement
            feedPrefs.recordNotifiedAnnouncementIds(idsToMark)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }

            NotificationChannels.ensureCreated(appContext)
            val manager = NotificationManagerCompat.from(appContext)

            return when (plan) {
                is AnnouncementNotificationPlan.Individual -> {
                    var postedAny = false
                    plan.items.forEach { item ->
                        val openIntent = Intent(appContext, MainActivity::class.java).apply {
                            action = ACTION_OPEN_DAY_FROM_NOTIFICATION
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_TARGET_PLANNER_TAB, PLANNER_TAB_ANNOUNCEMENTS)
                            putExtra(EXTRA_TARGET_ANNOUNCEMENT_ID, item.announcementId)
                        }
                        val pendingIntent = PendingIntent.getActivity(
                            appContext,
                            item.notificationId,
                            openIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val builder = NotificationCompat.Builder(
                            appContext,
                            NotificationTriggerCalculator.CHANNEL_ANNOUNCEMENTS
                        )
                            .setSmallIcon(R.drawable.ic_notification_classtrack)
                            .setContentTitle(item.title)
                            .setContentText(item.previewLine.ifBlank { item.fullText })
                            .setStyle(NotificationCompat.BigTextStyle().bigText(item.fullText.ifBlank { item.title }))
                            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                            .setAutoCancel(true)
                            .setOngoing(false)
                            .setContentIntent(pendingIntent)

                        try {
                            manager.notify(item.notificationId, builder.build())
                            postedAny = true
                        } catch (_: SecurityException) {
                            // Gracefully ignore missing notification permission
                        }
                    }
                    postedAny
                }
                is AnnouncementNotificationPlan.Summary -> {
                    postAnnouncementSummaryNotification(appContext, plan.count)
                }
                AnnouncementNotificationPlan.None -> false
            }
        }

        fun postAnnouncementSummaryNotification(
            context: Context,
            newAnnouncementCount: Int
        ): Boolean {
            if (newAnnouncementCount <= 0) return false
            val appContext = context.applicationContext
            val feedPrefs = FeedPreferences(appContext)
            if (!feedPrefs.isNotifyAnnouncementsEnabled()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }

            NotificationChannels.ensureCreated(appContext)

            val openAnnouncementsIntent = Intent(appContext, MainActivity::class.java).apply {
                action = ACTION_OPEN_DAY_FROM_NOTIFICATION
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_PLANNER_TAB, PLANNER_TAB_ANNOUNCEMENTS)
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                NotificationTriggerCalculator.ANNOUNCEMENT_NOTIFICATION_ID,
                openAnnouncementsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val unit = if (newAnnouncementCount == 1) "announcement" else "announcements"
            val title = "$newAnnouncementCount new $unit"
            val builder = NotificationCompat.Builder(appContext, NotificationTriggerCalculator.CHANNEL_ANNOUNCEMENTS)
                .setSmallIcon(R.drawable.ic_notification_classtrack)
                .setContentTitle(title)
                .setContentText("Tap to read in Planner")
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .setOngoing(false)
                .setContentIntent(pendingIntent)

            return try {
                NotificationManagerCompat.from(appContext)
                    .notify(NotificationTriggerCalculator.ANNOUNCEMENT_NOTIFICATION_ID, builder.build())
                true
            } catch (_: SecurityException) {
                false
            }
        }

        suspend fun postScheduleChangeDigestIfNeeded(
            context: Context,
            batchCode: String?
        ): Boolean {
            val appContext = context.applicationContext
            val feedPrefs = FeedPreferences(appContext)
            if (!feedPrefs.isNotifyScheduleChangesEnabled()) return false

            val db = AppDatabase.getInstance(appContext)
            val changes = db.timetableChangeDao().getAllChangesList()
            val use24Hour = TimeFormatHelper.resolveUse24Hour(appContext)
            val digest = ScheduleChangeAlertHelper.buildDigest(
                changes = changes,
                batchCode = batchCode,
                alreadyAlertedFingerprints = feedPrefs.getAlertedChangeFingerprints(),
                use24Hour = use24Hour
            ) ?: return false

            // Mark seen even if permission is currently off so granting permission later doesn't replay old digests
            feedPrefs.recordAlertedChangeFingerprints(digest.newlyAlertedFingerprints)

            return postNotification(
                context = appContext,
                notificationId = NotificationTriggerCalculator.SCHEDULE_CHANGES_NOTIFICATION_ID,
                channelId = NotificationTriggerCalculator.CHANNEL_SCHEDULE_CHANGES,
                title = digest.title,
                body = digest.body,
                eventDateIso = digest.firstEventDateIso,
                autoCancelAtMillis = null,
                isNextClass = false
            )
        }

        fun postNotification(
            context: Context,
            notificationId: Int,
            channelId: String,
            title: String,
            body: String,
            eventDateIso: String?,
            autoCancelAtMillis: Long?,
            isNextClass: Boolean,
            targetEventId: String? = null
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }

            NotificationChannels.ensureCreated(context)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_DAY_FROM_NOTIFICATION
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!eventDateIso.isNullOrBlank()) {
                    putExtra(EXTRA_TARGET_DATE, eventDateIso)
                }
                if (!targetEventId.isNullOrBlank()) {
                    putExtra(EXTRA_TARGET_PLANNER_TAB, PLANNER_TAB_ASSESSMENTS)
                    putExtra(EXTRA_TARGET_EVENT_ID, targetEventId)
                }
            }
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_classtrack)
                .setContentTitle(title)
                .setOngoing(false)
                .setAutoCancel(true)
                .setContentIntent(contentPendingIntent)

            if (body.isNotBlank()) {
                builder.setContentText(body)
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
            }

            if (isNextClass) {
                builder.setPriority(NotificationCompat.PRIORITY_LOW)
                autoCancelAtMillis?.let { targetEnd ->
                    val timeoutMs = targetEnd - System.currentTimeMillis()
                    if (timeoutMs > 0L) {
                        builder.setTimeoutAfter(timeoutMs)
                    }
                }

                val dismissIntent = Intent(context, ClassTrackAlarmReceiver::class.java).apply {
                    action = ACTION_DISMISS_NOTIFICATION
                    putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                }
                val dismissPendingIntent = PendingIntent.getBroadcast(
                    context,
                    notificationId + 500_000,
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Dismiss", dismissPendingIntent)
            } else {
                builder.setPriority(NotificationCompat.PRIORITY_DEFAULT)
            }

            return try {
                NotificationManagerCompat.from(context).notify(notificationId, builder.build())
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }
}

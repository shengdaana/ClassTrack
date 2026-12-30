package io.github.introbird.classtrack.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.introbird.classtrack.domain.feed.FeedCheckOutcome
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.feed.FeedSyncOrchestrator
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator
import io.github.introbird.classtrack.widget.WidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class FeedSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_NIGHTLY_FEED_SYNC) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val orchestrator = FeedSyncOrchestrator(appContext)
                val outcome = orchestrator.runScheduledSync()
                if (outcome is FeedCheckOutcome.AppliedSilently) {
                    if (outcome.timetableChanges > 0 || outcome.assignmentChanges > 0) {
                        val unit = if (outcome.totalChanges == 1) "change" else "changes"
                        ClassTrackAlarmReceiver.postNotification(
                            context = appContext,
                            notificationId = NotificationTriggerCalculator.FEED_UPDATE_NOTIFICATION_ID,
                            channelId = NotificationTriggerCalculator.CHANNEL_UPDATES,
                            title = if (outcome.timetableChanges > 0) "Timetable updated: ${outcome.totalChanges} $unit" else "ClassTrack updated",
                            body = outcome.summaryText,
                            eventDateIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                            autoCancelAtMillis = null,
                            isNextClass = false
                        )
                    }
                    if (outcome.newAnnouncementItems.isNotEmpty()) {
                        ClassTrackAlarmReceiver.postAnnouncementNotifications(
                            context = appContext,
                            incomingAnnouncements = outcome.newAnnouncementItems
                        )
                    } else if (outcome.newUnreadAnnouncements > 0) {
                        ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                            context = appContext,
                            newAnnouncementCount = outcome.newUnreadAnnouncements
                        )
                    }
                    if (outcome.timetableChanges > 0) {
                        val batchCode = appContext
                            .getSharedPreferences(FeedConfig.PREFS_NAME, Context.MODE_PRIVATE)
                            .getString("batch", null)
                        ClassTrackAlarmReceiver.postScheduleChangeDigestIfNeeded(appContext, batchCode)
                    }
                } else if (outcome is FeedCheckOutcome.NeedsConfirmation &&
                    (outcome.newAnnouncementItems.isNotEmpty() || outcome.newUnreadAnnouncements > 0)
                ) {
                    if (outcome.newAnnouncementItems.isNotEmpty()) {
                        ClassTrackAlarmReceiver.postAnnouncementNotifications(
                            context = appContext,
                            incomingAnnouncements = outcome.newAnnouncementItems
                        )
                    } else {
                        ClassTrackAlarmReceiver.postAnnouncementSummaryNotification(
                            context = appContext,
                            newAnnouncementCount = outcome.newUnreadAnnouncements
                        )
                    }
                }
                ReminderScheduler.rescheduleFromStorage(appContext)
                WidgetScheduler.refreshAllWidgets(appContext)
            } finally {
                FeedSyncScheduler.scheduleNextSync(appContext)
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_NIGHTLY_FEED_SYNC = "io.github.introbird.classtrack.notifications.ACTION_NIGHTLY_FEED_SYNC"
    }
}

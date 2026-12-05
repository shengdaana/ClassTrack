package io.github.introbird.classtrack.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import io.github.introbird.classtrack.domain.notifications.NotificationTriggerCalculator

object NotificationChannels {

    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        // Remove superseded high-importance class channel so users see only the low-importance Next class channel
        manager.deleteNotificationChannel(NotificationTriggerCalculator.LEGACY_CHANNEL_CLASSES)

        val channels = listOf(
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_NEXT_CLASS,
                "Next class",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent upcoming class alert that disappears at class start time"
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_REMINDERS,
                "Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Personal study blocks and duty reminders"
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_ASSIGNMENTS,
                "Assignments",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Evening-before and due-day reminders for assignment deadlines"
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_ASSESSMENTS,
                "Assessments",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Evening-before and 1-hour-before reminders for formative assessments and exams"
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_UPDATES,
                "Timetable updates",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Quiet summary when timetable feeds update overnight"
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_ANNOUNCEMENTS,
                "Announcements",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Quiet alert when new announcements are posted"
                setSound(null, null)
                enableVibration(false)
            },
            NotificationChannel(
                NotificationTriggerCalculator.CHANNEL_SCHEDULE_CHANGES,
                "Schedule changes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Class cancellations, swaps, and replacement sessions for your batch"
            }
        )

        manager.createNotificationChannels(channels)
    }
}

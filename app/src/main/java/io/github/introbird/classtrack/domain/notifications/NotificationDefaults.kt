package io.github.introbird.classtrack.domain.notifications

/**
 * Shared Stage 8 defaults and assessment alert wording rules.
 */
object NotificationDefaults {
    const val TOTAL_ALERT_TYPES = 6

    // Recommended defaults for new installs: 4 of 6 alerts on.
    const val DEFAULT_NOTIFY_CLASSES = false
    const val DEFAULT_NOTIFY_PERSONAL = false
    const val DEFAULT_NOTIFY_DEADLINES = true
    const val DEFAULT_NOTIFY_ASSESSMENTS = true
    const val DEFAULT_NOTIFY_ANNOUNCEMENTS = true
    const val DEFAULT_NOTIFY_SCHEDULE_CHANGES = true

    fun activeAlertCount(
        notifyClasses: Boolean,
        notifyPersonal: Boolean,
        notifyDeadlines: Boolean,
        notifyAssessments: Boolean,
        notifyAnnouncements: Boolean,
        notifyScheduleChanges: Boolean
    ): Int = listOf(
        notifyClasses,
        notifyPersonal,
        notifyDeadlines,
        notifyAssessments,
        notifyAnnouncements,
        notifyScheduleChanges
    ).count { it }

    fun recommendedActiveCount(): Int = activeAlertCount(
        notifyClasses = DEFAULT_NOTIFY_CLASSES,
        notifyPersonal = DEFAULT_NOTIFY_PERSONAL,
        notifyDeadlines = DEFAULT_NOTIFY_DEADLINES,
        notifyAssessments = DEFAULT_NOTIFY_ASSESSMENTS,
        notifyAnnouncements = DEFAULT_NOTIFY_ANNOUNCEMENTS,
        notifyScheduleChanges = DEFAULT_NOTIFY_SCHEDULE_CHANGES
    )

    fun formatSummary(activeCount: Int): String {
        return if (activeCount <= 0) "All alerts off" else "$activeCount of $TOTAL_ALERT_TYPES alerts on"
    }

    fun formatAssessmentEveningTitle(subject: String): String {
        return "${subject.trim()} internal tomorrow"
    }

    fun formatAssessmentEveningBody(
        startDisplay: String,
        endDisplay: String,
        venue: String?
    ): String {
        val timeRange = "$startDisplay–$endDisplay"
        val cleanVenue = venue?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanVenue != null) "$timeRange · $cleanVenue" else timeRange
    }

    fun formatAssessmentOneHourTitle(subject: String, startDisplay: String): String {
        return "${subject.trim()} internal starts at $startDisplay"
    }

    fun formatAssessmentOneHourBody(venue: String?): String {
        return venue?.trim().orEmpty()
    }
}

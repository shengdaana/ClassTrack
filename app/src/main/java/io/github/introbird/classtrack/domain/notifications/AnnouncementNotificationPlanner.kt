package io.github.introbird.classtrack.domain.notifications

import io.github.introbird.classtrack.domain.feed.FeedAnnouncement

data class IndividualAnnouncementNotification(
    val announcementId: String,
    val notificationId: Int,
    val title: String,
    val previewLine: String,
    val fullText: String
)

sealed class AnnouncementNotificationPlan {
    data object None : AnnouncementNotificationPlan()

    data class Individual(
        val items: List<IndividualAnnouncementNotification>
    ) : AnnouncementNotificationPlan() {
        val allIds: List<String> get() = items.map { it.announcementId }
    }

    data class Summary(
        val count: Int,
        val title: String,
        val body: String,
        val allIds: List<String>
    ) : AnnouncementNotificationPlan()
}

object AnnouncementNotificationPlanner {

    const val MAX_INDIVIDUAL_NOTIFICATIONS = 3
    private const val BASE_ANNOUNCEMENT_NOTIFICATION_ID = 900_200

    fun plan(
        incomingAnnouncements: List<FeedAnnouncement>,
        alreadyNotifiedIds: Set<String>
    ): AnnouncementNotificationPlan {
        val fresh = incomingAnnouncements
            .asSequence()
            .filter { it.id.isNotBlank() && it.id !in alreadyNotifiedIds }
            .distinctBy { it.id }
            .toList()

        if (fresh.isEmpty()) return AnnouncementNotificationPlan.None

        if (fresh.size <= MAX_INDIVIDUAL_NOTIFICATIONS) {
            return AnnouncementNotificationPlan.Individual(
                items = fresh.map { ann ->
                    IndividualAnnouncementNotification(
                        announcementId = ann.id,
                        notificationId = notificationIdFor(ann.id),
                        title = ann.title.ifBlank { "Announcement" },
                        previewLine = firstNonBlankLine(ann.body),
                        fullText = ann.body.trim()
                    )
                }
            )
        }

        val count = fresh.size
        return AnnouncementNotificationPlan.Summary(
            count = count,
            title = "$count new announcements",
            body = "Tap to read in Planner",
            allIds = fresh.map { it.id }
        )
    }

    fun firstNonBlankLine(body: String): String {
        return body.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
    }

    fun notificationIdFor(announcementId: String): Int {
        val positiveHash = announcementId.hashCode() and 0x0FFF_FFFF
        return BASE_ANNOUNCEMENT_NOTIFICATION_ID + (positiveHash % 50_000)
    }
}

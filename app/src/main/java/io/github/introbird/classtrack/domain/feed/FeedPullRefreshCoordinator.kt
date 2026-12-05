package io.github.introbird.classtrack.domain.feed

enum class CheckTrigger {
    BACKGROUND,
    APP_OPENED,
    SETTINGS_MANUAL,
    PULL_TO_REFRESH
}

data class PullRefreshPresentation(
    val snackbarMessage: String,
    val proposalToOpen: FeedUpdateProposal? = null
)

class FeedPullRefreshCoordinator(
    private val throttleWindowMs: Long = THROTTLE_WINDOW_MS
) {
    private var lastCheckFinishedAtMs: Long? = null
    private var lastOutcome: FeedCheckOutcome? = null

    fun getThrottledOutcome(nowMs: Long = System.currentTimeMillis()): FeedCheckOutcome? {
        val finishedAt = lastCheckFinishedAtMs ?: return null
        val outcome = lastOutcome ?: return null
        return if (nowMs - finishedAt in 0L until throttleWindowMs) {
            outcome
        } else {
            null
        }
    }

    fun recordCompletedCheck(
        outcome: FeedCheckOutcome,
        finishedAtMs: Long = System.currentTimeMillis()
    ) {
        if (outcome != FeedCheckOutcome.Skipped) {
            lastCheckFinishedAtMs = finishedAtMs
            lastOutcome = outcome
        }
    }

    fun clear() {
        lastCheckFinishedAtMs = null
        lastOutcome = null
    }

    companion object {
        const val THROTTLE_WINDOW_MS = 30_000L

        fun present(outcome: FeedCheckOutcome): PullRefreshPresentation {
            return when (outcome) {
                FeedCheckOutcome.NotConfigured -> PullRefreshPresentation("Updates aren't set up yet")
                FeedCheckOutcome.Skipped -> PullRefreshPresentation("Up to date")
                FeedCheckOutcome.UpToDate -> PullRefreshPresentation("Up to date")
                is FeedCheckOutcome.Error -> {
                    val msg = if (outcome.isOffline) {
                        "Couldn't reach the server"
                    } else {
                        outcome.message
                    }
                    PullRefreshPresentation(msg)
                }
                is FeedCheckOutcome.NeedsConfirmation -> {
                    PullRefreshPresentation(
                        snackbarMessage = "Timetable update ready",
                        proposalToOpen = outcome.proposal
                    )
                }
                is FeedCheckOutcome.AppliedSilently -> {
                    val parts = buildList {
                        if (outcome.newUnreadAnnouncements > 0) {
                            add(
                                if (outcome.newUnreadAnnouncements == 1) {
                                    "1 new announcement"
                                } else {
                                    "${outcome.newUnreadAnnouncements} new announcements"
                                }
                            )
                        }
                        if (outcome.assignmentChanges > 0) {
                            add(
                                if (outcome.assignmentChanges == 1) {
                                    "1 assignment updated"
                                } else {
                                    "${outcome.assignmentChanges} assignments updated"
                                }
                            )
                        }
                        if (outcome.timetableChanges > 0) {
                            add("Timetable updated")
                        }
                    }
                    val message = if (parts.isEmpty()) "Up to date" else parts.joinToString(" · ")
                    PullRefreshPresentation(message)
                }
            }
        }
    }
}

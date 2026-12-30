package io.github.introbird.classtrack.domain.tips

enum class TipActionTarget {
    NONE,
    APPEARANCE_SETTINGS,
    NOTIFICATIONS_SETTINGS,
    MY_TIMETABLE_SETTINGS,
    ADD_DETAILS_WITH_AI,
    UPDATES_SETTINGS,
    APP_INFO_BACKGROUND,
    MONTH_POSTINGS_HELP,
    ASSIGNMENTS_TAB
}

data class TipEntry(
    val id: String,
    val title: String,
    val shortSummary: String,
    val body: String,
    val actionLabel: String? = null,
    val actionTarget: TipActionTarget = TipActionTarget.NONE
)

/**
 * Local, offline-only catalog of 8 helpful tips for ClassTrack students.
 */
object TipsCatalog {

    val allTips: List<TipEntry> = listOf(
        TipEntry(
            id = "tip_themes",
            title = "Switch themes in one tap",
            shortSummary = "Try Classic Light, Classic Dark, Citrus Pop, or Ocean Dusk.",
            body = "Open Settings → Appearance to preview all four built-in themes side by side and switch styles right away.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.APPEARANCE_SETTINGS
        ),
        TipEntry(
            id = "tip_alerts",
            title = "Get alerts without checking the app",
            shortSummary = "Recommended setup turns on 4 of 6 essential alerts.",
            body = "Exams, assignment deadlines, announcements, and schedule changes stay on while class and personal reminders stay optional.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.NOTIFICATIONS_SETTINGS
        ),
        TipEntry(
            id = "tip_background_apps",
            title = "Phones that stop background apps",
            shortSummary = "Some phones pause reminders unless battery saving is relaxed.",
            body = "On Xiaomi, Oppo, Vivo, Realme, OnePlus, or Samsung phones, open App info → Battery and allow background activity so reminders arrive on time.",
            actionLabel = "Open App info",
            actionTarget = TipActionTarget.APP_INFO_BACKGROUND
        ),
        TipEntry(
            id = "tip_add_details_ai",
            title = "Add topics, faculty & venues with AI",
            shortSummary = "Turn a monthly PDF or photo timetable into rich class details.",
            body = "Copy the built-in prompt, paste the CSV you get back, and ClassTrack fills blank fields on your existing classes without touching hand-edited cards.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.ADD_DETAILS_WITH_AI
        ),
        TipEntry(
            id = "tip_plus_menu",
            title = "Use the + button anywhere",
            shortSummary = "Add an assignment, reminder, or class from any main tab.",
            body = "Tap + to pick Add assignment, Add reminder, or Add class. Deadlines come with quick chips like Tomorrow and In 3 days.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.ASSIGNMENTS_TAB
        ),
        TipEntry(
            id = "tip_postings_overlay",
            title = "See monthly postings at a glance",
            shortSummary = "Toggle Postings on Month view to highlight rotation ranges.",
            body = "In Schedule → Month, turn on the Postings chip to color each posting date range and spot change days.",
            actionLabel = "Got it",
            actionTarget = TipActionTarget.NONE
        ),
        TipEntry(
            id = "tip_offline_downloads",
            title = "Keep PDFs available offline",
            shortSummary = "Tap Download on assignment or announcement attachments.",
            body = "Drive files, Docs, Sheets, Slides, and direct PDFs save right inside ClassTrack so you can open them even without internet.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.ASSIGNMENTS_TAB
        ),
        TipEntry(
            id = "tip_updates_notice",
            title = "Opt-in new version notices",
            shortSummary = "Stay informed about GitHub releases without automatic downloads.",
            body = "Turn on 'Tell me about new versions' in Settings → Updates. It checks github.com at most once a day and stays off by default.",
            actionLabel = "Take me there",
            actionTarget = TipActionTarget.UPDATES_SETTINGS
        )
    )

    fun tipOfTheDay(epochDay: Long): TipEntry {
        val index = ((epochDay % allTips.size) + allTips.size).toInt() % allTips.size
        return allTips[index]
    }
}

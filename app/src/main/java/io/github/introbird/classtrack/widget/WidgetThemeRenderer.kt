package io.github.introbird.classtrack.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import io.github.introbird.classtrack.MainActivity
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.notifications.ClassTrackAlarmReceiver
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object WidgetThemeRenderer {

    private const val REQUEST_OPEN_TODAY = 9101
    private const val REQUEST_OPEN_ASSIGNMENTS = 9102
    private const val REQUEST_OPEN_ASSESSMENTS = 9103
    private const val REQUEST_OPEN_ASSIGNMENT_ROW_BASE = 9120
    private const val REQUEST_REFRESH_BASE = 9200

    fun formatUpdatedStatus(
        updatedAtMillis: Long,
        isUpdating: Boolean,
        use24Hour: Boolean = false
    ): String {
        if (isUpdating) return "Updating…"
        if (updatedAtMillis <= 0L) return "Updated just now"
        val formatted = TimeFormatHelper.formatInstantTime(
            epochMillis = updatedAtMillis,
            use24Hour = use24Hour,
            zoneId = ZoneId.systemDefault()
        )
        return "Updated $formatted"
    }

    fun buildTodayRemoteViews(
        context: Context,
        data: TodayWidgetData,
        today: LocalDate,
        updatedAtMillis: Long,
        isUpdating: Boolean,
        use24Hour: Boolean = TimeFormatHelper.resolveUse24Hour(context)
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        views.setOnClickPendingIntent(
            R.id.widget_today_root,
            createOpenTodayIntent(context, today)
        )
        views.setOnClickPendingIntent(
            R.id.widget_today_refresh_btn,
            createManualRefreshIntent(context, REQUEST_REFRESH_BASE + 1)
        )

        views.setTextViewText(R.id.widget_today_badge, data.statusBadge)
        views.setTextViewText(R.id.widget_today_title, data.title)
        views.setTextViewText(R.id.widget_today_subtitle, data.subtitle)

        if (data.totalClassesToday > 0) {
            views.setViewVisibility(R.id.widget_today_progress_container, View.VISIBLE)
            val fillColor = ContextCompat.getColor(context, R.color.widget_primary_accent)
            val trackColor = ContextCompat.getColor(context, R.color.widget_primary_track)
            val activeColor = ContextCompat.getColor(context, R.color.widget_primary_on_bg)
            views.setImageViewBitmap(
                R.id.widget_today_segmented_bar,
                segmentedProgressBitmap(
                    totalSegments = data.totalClassesToday,
                    doneSegments = data.doneClassesToday,
                    activeSegmentIndex = data.activeSegmentIndex,
                    doneColor = fillColor,
                    activeColor = activeColor,
                    trackColor = trackColor
                )
            )
            views.setTextViewText(
                R.id.widget_today_progress_label,
                "${data.doneClassesToday} of ${data.totalClassesToday} done"
            )
        } else {
            views.setViewVisibility(R.id.widget_today_progress_container, View.GONE)
        }

        val iconTint = ContextCompat.getColor(context, R.color.widget_primary_on_bg)
        views.setInt(R.id.widget_today_refresh_icon, "setColorFilter", iconTint)
        views.setTextViewText(
            R.id.widget_today_updated,
            formatUpdatedStatus(updatedAtMillis, isUpdating, use24Hour)
        )
        return views
    }

    fun buildDueSoonRemoteViews(
        context: Context,
        data: DueSoonWidgetData,
        updatedAtMillis: Long,
        isUpdating: Boolean,
        use24Hour: Boolean = TimeFormatHelper.resolveUse24Hour(context)
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_due_soon)
        views.setOnClickPendingIntent(
            R.id.widget_due_soon_root,
            createOpenAssignmentsIntent(context)
        )
        views.setOnClickPendingIntent(
            R.id.widget_due_refresh_btn,
            createManualRefreshIntent(context, REQUEST_REFRESH_BASE + 2)
        )

        views.setTextViewText(R.id.widget_due_count_chip, data.pendingCount.toString())

        if (data.items.isEmpty()) {
            views.setViewVisibility(R.id.widget_due_empty, View.VISIBLE)
            views.setViewVisibility(R.id.widget_due_list_container, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_due_empty, View.GONE)
            views.setViewVisibility(R.id.widget_due_list_container, View.VISIBLE)

            val rowSpecs = listOf(
                DueRowIds(
                    container = R.id.widget_due_row_0,
                    title = R.id.widget_due_title_0,
                    badge = R.id.widget_due_badge_0
                ),
                DueRowIds(
                    container = R.id.widget_due_row_1,
                    title = R.id.widget_due_title_1,
                    badge = R.id.widget_due_badge_1
                ),
                DueRowIds(
                    container = R.id.widget_due_row_2,
                    title = R.id.widget_due_title_2,
                    badge = R.id.widget_due_badge_2
                )
            )
            val normalBadgeFg = ContextCompat.getColor(context, R.color.widget_tertiary_muted)
            val urgentBadgeFg = ContextCompat.getColor(context, R.color.widget_error_text)

            rowSpecs.forEachIndexed { idx, spec ->
                val item = data.items.getOrNull(idx)
                if (item == null) {
                    views.setViewVisibility(spec.container, View.GONE)
                } else {
                    views.setViewVisibility(spec.container, View.VISIBLE)
                    val line = "${item.subject} · ${item.text}"
                    views.setTextViewText(spec.title, line)
                    views.setTextViewText(spec.badge, item.dueLabel)
                    views.setInt(
                        spec.badge,
                        "setBackgroundResource",
                        if (item.isUrgent) R.drawable.widget_pill_error else R.drawable.widget_pill_tertiary
                    )
                    views.setTextColor(
                        spec.badge,
                        if (item.isUrgent) urgentBadgeFg else normalBadgeFg
                    )
                    views.setOnClickPendingIntent(
                        spec.container,
                        createOpenAssignmentCardIntent(
                            context = context,
                            assignmentId = item.assignmentId,
                            requestCode = REQUEST_OPEN_ASSIGNMENT_ROW_BASE + idx
                        )
                    )
                }
            }
        }

        val iconTint = ContextCompat.getColor(context, R.color.widget_tertiary_on_bg)
        views.setInt(R.id.widget_due_refresh_icon, "setColorFilter", iconTint)
        views.setTextViewText(
            R.id.widget_due_updated,
            formatUpdatedStatus(updatedAtMillis, isUpdating, use24Hour)
        )
        return views
    }

    fun buildExamCountdownRemoteViews(
        context: Context,
        data: ExamCountdownWidgetData,
        updatedAtMillis: Long,
        isUpdating: Boolean,
        use24Hour: Boolean = TimeFormatHelper.resolveUse24Hour(context)
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_exam_countdown)
        views.setOnClickPendingIntent(
            R.id.widget_exam_root,
            createOpenAssessmentsIntent(context)
        )
        views.setOnClickPendingIntent(
            R.id.widget_exam_refresh_btn,
            createManualRefreshIntent(context, REQUEST_REFRESH_BASE + 3)
        )

        if (!data.hasAssessment) {
            views.setViewVisibility(R.id.widget_exam_empty, View.VISIBLE)
            views.setViewVisibility(R.id.widget_exam_content, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_exam_empty, View.GONE)
            views.setViewVisibility(R.id.widget_exam_content, View.VISIBLE)
            views.setTextViewText(R.id.widget_exam_days_left, data.daysNumberOrWord)
            views.setTextViewText(R.id.widget_exam_title, data.title)
            views.setTextViewText(R.id.widget_exam_datetime, data.dateTimeLine)
        }

        val iconTint = ContextCompat.getColor(context, R.color.widget_secondary_on_bg)
        views.setInt(R.id.widget_exam_refresh_icon, "setColorFilter", iconTint)
        views.setTextViewText(
            R.id.widget_exam_updated,
            formatUpdatedStatus(updatedAtMillis, isUpdating, use24Hour)
        )
        return views
    }

    internal fun segmentedProgressBitmap(
        totalSegments: Int,
        doneSegments: Int,
        activeSegmentIndex: Int?,
        doneColor: Int,
        activeColor: Int,
        trackColor: Int,
        widthPx: Int = 240,
        heightPx: Int = 10
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val count = totalSegments.coerceIn(1, 24)
        val gap = if (count <= 1) 0f else 4f
        val totalGap = gap * (count - 1)
        val segWidth = ((widthPx - totalGap) / count).coerceAtLeast(3f)
        val radius = heightPx / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        for (i in 0 until count) {
            val left = i * (segWidth + gap)
            val right = (left + segWidth).coerceAtMost(widthPx.toFloat())
            paint.color = when {
                i < doneSegments -> doneColor
                activeSegmentIndex != null && i == activeSegmentIndex -> activeColor
                else -> trackColor
            }
            canvas.drawRoundRect(
                RectF(left, 0f, right, heightPx.toFloat()),
                radius,
                radius,
                paint
            )
        }
        return bitmap
    }

    private fun createOpenTodayIntent(context: Context, today: LocalDate): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ClassTrackAlarmReceiver.ACTION_OPEN_DAY_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                ClassTrackAlarmReceiver.EXTRA_TARGET_DATE,
                today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            )
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN_TODAY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenAssignmentsIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ClassTrackAlarmReceiver.ACTION_OPEN_DAY_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                ClassTrackAlarmReceiver.EXTRA_TARGET_NAV_TAB,
                ClassTrackAlarmReceiver.NAV_TAB_ASSIGNMENTS
            )
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN_ASSIGNMENTS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenAssignmentCardIntent(
        context: Context,
        assignmentId: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ClassTrackAlarmReceiver.ACTION_OPEN_DAY_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                ClassTrackAlarmReceiver.EXTRA_TARGET_NAV_TAB,
                ClassTrackAlarmReceiver.NAV_TAB_ASSIGNMENTS
            )
            putExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_ASSIGNMENT_ID, assignmentId)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenAssessmentsIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ClassTrackAlarmReceiver.ACTION_OPEN_DAY_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                ClassTrackAlarmReceiver.EXTRA_TARGET_PLANNER_TAB,
                ClassTrackAlarmReceiver.PLANNER_TAB_ASSESSMENTS
            )
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN_ASSESSMENTS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createManualRefreshIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = WidgetRefreshReceiver.ACTION_WIDGET_MANUAL_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private data class DueRowIds(
        val container: Int,
        val title: Int,
        val badge: Int
    )
}

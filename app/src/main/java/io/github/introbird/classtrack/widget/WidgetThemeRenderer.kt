package io.github.introbird.classtrack.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import io.github.introbird.classtrack.MainActivity
import io.github.introbird.classtrack.R
import io.github.introbird.classtrack.domain.common.AssessmentUrgency
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import io.github.introbird.classtrack.notifications.ClassTrackAlarmReceiver
import io.github.introbird.classtrack.ui.theme.AppThemeId
import io.github.introbird.classtrack.ui.theme.AppThemeSpec
import io.github.introbird.classtrack.ui.theme.AppThemes
import io.github.introbird.classtrack.ui.theme.AppearanceMode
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
        val activeTheme = resolveActiveWidgetTheme(context)
        views.setOnClickPendingIntent(
            R.id.widget_exam_root,
            createOpenAssessmentsIntent(context, data.eventId)
        )
        views.setOnClickPendingIntent(
            R.id.widget_exam_refresh_btn,
            createManualRefreshIntent(context, REQUEST_REFRESH_BASE + 3)
        )

        views.setInt(R.id.widget_exam_root, "setBackgroundColor", activeTheme.surfaceBg.toArgb())
        views.setTextColor(R.id.widget_exam_header_pill, activeTheme.textSecondary.toArgb())
        views.setTextColor(R.id.widget_exam_empty, activeTheme.textPrimary.toArgb())
        views.setTextColor(R.id.widget_exam_title, activeTheme.textPrimary.toArgb())
        views.setTextColor(R.id.widget_exam_datetime, activeTheme.textSecondary.toArgb())
        views.setTextColor(R.id.widget_exam_updated, activeTheme.textSecondary.toArgb())

        if (!data.hasAssessment) {
            views.setViewVisibility(R.id.widget_exam_empty, View.VISIBLE)
            views.setViewVisibility(R.id.widget_exam_content, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_exam_empty, View.GONE)
            views.setViewVisibility(R.id.widget_exam_content, View.VISIBLE)

            val badgeColors = activeTheme.assessmentBadgeColors(data.urgency)
            val badgeFg = badgeColors.foregroundColor.toArgb()
            val circleBitmap = circularBadgeBitmap(
                sizePx = (64f * context.resources.displayMetrics.density).toInt().coerceAtLeast(64),
                fillColor = badgeColors.backgroundColor.toArgb(),
                borderColor = badgeColors.borderColor.toArgb(),
                borderWidthPx = (1f * context.resources.displayMetrics.density).coerceAtLeast(1f)
            )
            views.setImageViewBitmap(R.id.widget_exam_badge_bg, circleBitmap)

            val raw = data.daysNumberOrWord.trim()
            val (primaryText, secondaryText) = when {
                raw.equals("Now", ignoreCase = true) -> "Now" to null
                raw.equals("Today", ignoreCase = true) -> "Today" to null
                raw.equals("Tomorrow", ignoreCase = true) -> "1" to "day"
                raw.endsWith(" days", ignoreCase = true) -> raw.removeSuffix(" days").trim() to "days"
                raw.endsWith(" day", ignoreCase = true) -> raw.removeSuffix(" day").trim() to "day"
                else -> raw to data.daysUnitLabel
            }

            views.setTextViewText(R.id.widget_exam_days_left, primaryText)
            views.setTextColor(R.id.widget_exam_days_left, badgeFg)
            if (!secondaryText.isNullOrBlank()) {
                views.setViewVisibility(R.id.widget_exam_days_unit, View.VISIBLE)
                views.setTextViewText(R.id.widget_exam_days_unit, secondaryText)
                views.setTextColor(R.id.widget_exam_days_unit, badgeFg)
            } else {
                views.setViewVisibility(R.id.widget_exam_days_unit, View.GONE)
            }

            views.setTextViewText(R.id.widget_exam_title, data.title)
            views.setTextViewText(R.id.widget_exam_datetime, data.dateTimeLine)
        }

        val iconTint = activeTheme.textPrimary.toArgb()
        views.setInt(R.id.widget_exam_refresh_icon, "setColorFilter", iconTint)
        views.setTextViewText(
            R.id.widget_exam_updated,
            formatUpdatedStatus(updatedAtMillis, isUpdating, use24Hour)
        )
        return views
    }

    private fun resolveActiveWidgetTheme(context: Context): AppThemeSpec {
        val prefs = context.applicationContext.getSharedPreferences("classtrack_settings", Context.MODE_PRIVATE)
        val appearanceMode = AppearanceMode.fromPrefValue(prefs.getString("appearance_mode", null))
        val lightThemeId = AppThemeId.fromPrefValue(
            prefs.getString("light_theme_id", null),
            AppThemeId.CLASSIC_LIGHT
        )
        val darkThemeId = AppThemeId.fromPrefValue(
            prefs.getString("dark_theme_id", null),
            AppThemeId.CLASSIC_DARK
        )
        val nightMask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isSystemDark = nightMask == Configuration.UI_MODE_NIGHT_YES
        return AppThemes.resolveActiveTheme(
            appearanceMode = appearanceMode,
            lightThemeId = lightThemeId,
            darkThemeId = darkThemeId,
            isSystemDark = isSystemDark
        )
    }

    internal fun circularBadgeBitmap(
        sizePx: Int,
        fillColor: Int,
        borderColor: Int,
        borderWidthPx: Float
    ): Bitmap {
        val safeSize = sizePx.coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val halfStroke = borderWidthPx / 2f
        val radius = (safeSize / 2f) - halfStroke - 0.5f
        val cx = safeSize / 2f
        val cy = safeSize / 2f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = borderWidthPx
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawCircle(cx, cy, radius, strokePaint)
        return bitmap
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

    private fun createOpenAssessmentsIntent(
        context: Context,
        eventId: String? = null
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ClassTrackAlarmReceiver.ACTION_OPEN_DAY_FROM_NOTIFICATION
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                ClassTrackAlarmReceiver.EXTRA_TARGET_PLANNER_TAB,
                ClassTrackAlarmReceiver.PLANNER_TAB_ASSESSMENTS
            )
            if (!eventId.isNullOrBlank()) {
                putExtra(ClassTrackAlarmReceiver.EXTRA_TARGET_EVENT_ID, eventId)
            }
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

package io.github.introbird.classtrack.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.introbird.classtrack.data.db.AppDatabase
import io.github.introbird.classtrack.data.model.AcademicHoliday
import io.github.introbird.classtrack.data.model.TimetableEvent
import io.github.introbird.classtrack.domain.feed.CompositeScheduleEngine
import io.github.introbird.classtrack.domain.feed.FeedConfig
import io.github.introbird.classtrack.domain.timetable.TimeFormatHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

object WidgetScheduler {

    private const val PREFS_WIDGETS = "classtrack_widget_prefs"
    private const val KEY_LAST_WIDGET_UPDATED_AT = "last_widget_updated_at"
    private const val KEY_LAST_WIDGET_MANUAL_REFRESH_AT = "last_widget_manual_refresh_at"
    private const val BOUNDARY_REQUEST_CODE = 9201
    const val MANUAL_REFRESH_THROTTLE_MS = 30_000L

    fun isManualRefreshThrottled(
        nowMillis: Long,
        lastRefreshMillis: Long,
        throttleMs: Long = MANUAL_REFRESH_THROTTLE_MS
    ): Boolean {
        if (lastRefreshMillis <= 0L) return false
        val elapsed = nowMillis - lastRefreshMillis
        return elapsed in 0L until throttleMs
    }

    fun canTriggerManualRefresh(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WIDGETS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_WIDGET_MANUAL_REFRESH_AT, 0L)
        return !isManualRefreshThrottled(nowMillis, last)
    }

    fun recordManualRefreshAttempt(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.applicationContext
            .getSharedPreferences(PREFS_WIDGETS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_WIDGET_MANUAL_REFRESH_AT, nowMillis)
            .apply()
    }

    fun getLastWidgetUpdatedAt(context: Context): Long {
        return context.applicationContext
            .getSharedPreferences(PREFS_WIDGETS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_WIDGET_UPDATED_AT, 0L)
    }

    private fun saveWidgetUpdatedAt(context: Context, timestampMillis: Long) {
        context.applicationContext
            .getSharedPreferences(PREFS_WIDGETS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_WIDGET_UPDATED_AT, timestampMillis)
            .apply()
    }

    fun triggerRefreshAsync(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            refreshAllWidgets(appContext)
        }
    }

    suspend fun refreshAllWidgets(
        context: Context,
        todayIdsOverride: IntArray? = null,
        dueSoonIdsOverride: IntArray? = null,
        examIdsOverride: IntArray? = null,
        isUpdating: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val todayIds = todayIdsOverride ?: manager.getAppWidgetIds(
            ComponentName(appContext, TodayWidgetProvider::class.java)
        )
        val dueSoonIds = dueSoonIdsOverride ?: manager.getAppWidgetIds(
            ComponentName(appContext, DueSoonWidgetProvider::class.java)
        )
        val examIds = examIdsOverride ?: manager.getAppWidgetIds(
            ComponentName(appContext, ExamCountdownWidgetProvider::class.java)
        )

        if (todayIds.isEmpty() && dueSoonIds.isEmpty() && examIds.isEmpty()) {
            cancelBoundaryAlarm(appContext)
            return@withContext
        }

        val db = AppDatabase.getInstance(appContext)
        val rawEvents = db.timetableEventDao().getAllEvents().first()
        val changes = db.timetableChangeDao().getAllChangesList()
        val batchCode = appContext
            .getSharedPreferences(FeedConfig.PREFS_NAME, Context.MODE_PRIVATE)
            .getString("batch", "")
            ?.takeIf { it.isNotBlank() }
        val events = CompositeScheduleEngine
            .compose(rawEvents, changes, batchCode)
            .events
        val holidays = db.academicHolidayDao().getAllHolidays().first()
        val assignments = db.assignmentDao().getAllAssignments().first()

        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val use24Hour = TimeFormatHelper.resolveUse24Hour(appContext)
        val updatedAtMillis = if (isUpdating) {
            getLastWidgetUpdatedAt(appContext)
        } else {
            System.currentTimeMillis().also { saveWidgetUpdatedAt(appContext, it) }
        }

        if (todayIds.isNotEmpty()) {
            val todayData = WidgetContentSelector.selectTodayWidget(
                events = events,
                holidays = holidays,
                nowDateTime = now,
                use24Hour = use24Hour
            )
            val todayViews = WidgetThemeRenderer.buildTodayRemoteViews(
                context = appContext,
                data = todayData,
                today = today,
                updatedAtMillis = updatedAtMillis,
                isUpdating = isUpdating,
                use24Hour = use24Hour
            )
            todayIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, todayViews)
            }
        }

        if (dueSoonIds.isNotEmpty()) {
            val dueData = WidgetContentSelector.selectDueSoonWidget(
                assignments = assignments,
                today = today
            )
            val dueViews = WidgetThemeRenderer.buildDueSoonRemoteViews(
                context = appContext,
                data = dueData,
                updatedAtMillis = updatedAtMillis,
                isUpdating = isUpdating,
                use24Hour = use24Hour
            )
            dueSoonIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, dueViews)
            }
        }

        if (examIds.isNotEmpty()) {
            val examData = WidgetContentSelector.selectExamCountdownWidget(
                events = events,
                today = today,
                use24Hour = use24Hour
            )
            val examViews = WidgetThemeRenderer.buildExamCountdownRemoteViews(
                context = appContext,
                data = examData,
                updatedAtMillis = updatedAtMillis,
                isUpdating = isUpdating,
                use24Hour = use24Hour
            )
            examIds.forEach { widgetId ->
                manager.updateAppWidget(widgetId, examViews)
            }
        }

        if (!isUpdating) {
            scheduleNextBoundaryAlarm(
                context = appContext,
                events = events,
                holidays = holidays,
                nowDateTime = now
            )
        }
    }

    fun scheduleNextBoundaryAlarm(
        context: Context,
        events: List<TimetableEvent>,
        holidays: List<AcademicHoliday>,
        nowDateTime: ZonedDateTime = ZonedDateTime.now()
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = WidgetContentSelector.nextBoundaryMillis(
            events = events,
            holidays = holidays,
            nowDateTime = nowDateTime
        )
        val pendingIntent = buildBoundaryPendingIntent(appContext) ?: return
        alarmManager.cancel(pendingIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.set(AlarmManager.RTC, triggerAtMillis, pendingIntent)
        }
    }

    fun cancelBoundaryAlarmIfUnused(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val todayIds = manager.getAppWidgetIds(
            ComponentName(appContext, TodayWidgetProvider::class.java)
        )
        val dueSoonIds = manager.getAppWidgetIds(
            ComponentName(appContext, DueSoonWidgetProvider::class.java)
        )
        val examIds = manager.getAppWidgetIds(
            ComponentName(appContext, ExamCountdownWidgetProvider::class.java)
        )
        if (todayIds.isEmpty() && dueSoonIds.isEmpty() && examIds.isEmpty()) {
            cancelBoundaryAlarm(appContext)
        }
    }

    private fun cancelBoundaryAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildBoundaryPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildBoundaryPendingIntent(
        context: Context,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = WidgetRefreshReceiver.ACTION_WIDGET_BOUNDARY_REFRESH
        }
        return PendingIntent.getBroadcast(context, BOUNDARY_REQUEST_CODE, intent, flags)
    }
}

package io.github.introbird.classtrack.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.introbird.classtrack.domain.feed.FeedSyncOrchestrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_WIDGET_BOUNDARY_REFRESH -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        WidgetScheduler.refreshAllWidgets(appContext, isUpdating = false)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            ACTION_WIDGET_MANUAL_REFRESH -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val now = System.currentTimeMillis()
                        if (WidgetScheduler.canTriggerManualRefresh(appContext, now)) {
                            WidgetScheduler.recordManualRefreshAttempt(appContext, now)
                            WidgetScheduler.refreshAllWidgets(appContext, isUpdating = true)
                            withTimeoutOrNull(MANUAL_REFRESH_TIMEOUT_MS) {
                                runCatching {
                                    FeedSyncOrchestrator(appContext).runScheduledSync()
                                }
                            }
                        }
                        WidgetScheduler.refreshAllWidgets(appContext, isUpdating = false)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_BOUNDARY_REFRESH = "io.github.introbird.classtrack.widget.ACTION_BOUNDARY_REFRESH"
        const val ACTION_WIDGET_MANUAL_REFRESH = "io.github.introbird.classtrack.widget.ACTION_MANUAL_REFRESH"
        private const val MANUAL_REFRESH_TIMEOUT_MS = 8_500L
    }
}

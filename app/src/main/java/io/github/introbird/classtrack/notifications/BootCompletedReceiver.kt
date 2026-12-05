package io.github.introbird.classtrack.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.introbird.classtrack.widget.WidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleFromStorage(context.applicationContext)
                FeedSyncScheduler.scheduleNextSync(context.applicationContext)
                WidgetScheduler.refreshAllWidgets(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

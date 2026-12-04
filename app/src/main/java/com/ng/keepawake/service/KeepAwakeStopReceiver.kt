package com.ng.keepawake.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CancellationException
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.widget.KeepAwakeWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Stops an existing session without attempting to start a background service. */
class KeepAwakeStopReceiver : BroadcastReceiver() {
    companion object { const val EXTRA_SCHEDULED_ONLY = "scheduled_only" }
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val repository = (appContext as NgKeepAwakeApp).repository
                if (intent?.getBooleanExtra(EXTRA_SCHEDULED_ONLY, false) == true && !repository.isScheduledSession()) return@launch
                repository.setEndAt(0L)
                repository.setState(KeepAwakeState.Off)
                appContext.stopService(Intent(appContext, KeepAwakeService::class.java))
                try {
                    appContext.getSystemService(NotificationManager::class.java)
                        .cancel(KeepAwakeNotification.NOTIFICATION_ID)
                } catch (_: RuntimeException) { }
                try { KeepAwakeTileService.requestRefresh(appContext) } catch (_: RuntimeException) { }
                try { KeepAwakeWidgetUpdater.update(appContext) } catch (_: Exception) { }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("KeepAwakeStop", "Unable to complete stop request", error)
            } finally {
                pending.finish()
                scope.cancel()
            }
        }
    }
}

package com.ng.keepawake.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val appContext = context.applicationContext
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val repository = (appContext as NgKeepAwakeApp).repository
                repository.setEndAt(0L)
                repository.setState(KeepAwakeState.Off)
                appContext.stopService(Intent(appContext, KeepAwakeService::class.java))
                appContext.getSystemService(NotificationManager::class.java)
                    .cancel(KeepAwakeNotification.NOTIFICATION_ID)
                KeepAwakeTileService.requestRefresh(appContext)
                KeepAwakeWidgetUpdater.update(appContext)
            } finally {
                pending.finish()
                scope.cancel()
            }
        }
    }
}

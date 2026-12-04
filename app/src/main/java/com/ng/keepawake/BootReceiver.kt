package com.ng.keepawake

import android.Manifest
import android.content.pm.PackageManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ng.keepawake.data.KeepAwakeState
import com.ng.keepawake.schedule.ScheduleManager
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")) return
        val pending = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val repo = (context.applicationContext as NgKeepAwakeApp).repository
                repo.restore()
                val enabled = repo.isEnabled()
                val scheduledSession = repo.isScheduledSession()
                if (intent?.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED) && enabled && !scheduledSession) {
                    try {
                        ContextCompat.startForegroundService(
                            context, Intent(context, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_START)
                        )
                    } catch (_: RuntimeException) {
                        repo.setState(com.ng.keepawake.data.KeepAwakeState.Error)
                        repo.setEndAt(0L)
                        showResumeNotification(context)
                    }
                }
                ScheduleManager.applyAndSchedule(context)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("BootReceiver", "Unable to restore app or schedule state", error)
            } finally {
                pending.finish()
                scope.cancel()
            }
        }
    }

    companion object {
        fun showResumeNotification(context: Context) {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = "ng_keep_awake_resume"
            manager.createNotificationChannel(NotificationChannel(channel, context.getString(R.string.notification_channel), NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                context, 77, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            manager.notify(4102, NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_screen_sun)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.resume_after_boot))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build())
        }
    }
}

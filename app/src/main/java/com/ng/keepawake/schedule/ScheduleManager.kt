package com.ng.keepawake.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.data.ScheduleConfig
import kotlinx.coroutines.runBlocking

object ScheduleManager {
    const val ACTION_RECHECK = "com.ng.keepawake.action.SCHEDULE_RECHECK"
    private const val REQUEST_CODE = 7101

    fun applyAndSchedule(context: Context) {
        val repository = (context.applicationContext as NgKeepAwakeApp).repository
        val config = runBlocking { repository.getSchedule() }
        if (!config.enabled) { cancel(context); return }
        val active = ScheduleCalculator.isActive(System.currentTimeMillis(), config)
        if (active) runBlocking { repository.setEndAt(0L) }
        val serviceIntent = Intent(context, com.ng.keepawake.service.KeepAwakeService::class.java)
            .setAction(if (active) com.ng.keepawake.service.KeepAwakeIntents.ACTION_START else com.ng.keepawake.service.KeepAwakeIntents.ACTION_STOP)
        try {
            if (active) androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
            else context.startService(serviceIntent)
        } catch (_: RuntimeException) {
            if (active) com.ng.keepawake.BootReceiver.showResumeNotification(context)
        }
        scheduleNext(context, config)
    }

    fun scheduleNext(context: Context, config: ScheduleConfig) {
        val event = ScheduleCalculator.nextEvent(System.currentTimeMillis(), config) ?: run { cancel(context); return }
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, REQUEST_CODE, Intent(context, ScheduleReceiver::class.java).setAction(ACTION_RECHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= 31 && alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.atMillis, pending)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.atMillis, pending)
        }
    }

    fun cancel(context: Context) {
        val pending = PendingIntent.getBroadcast(
            context, REQUEST_CODE, Intent(context, ScheduleReceiver::class.java).setAction(ACTION_RECHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java).cancel(pending)
    }
}

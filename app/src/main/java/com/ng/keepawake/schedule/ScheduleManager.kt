package com.ng.keepawake.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.data.ScheduleConfig
import com.ng.keepawake.schedule.ScheduleSessionDecision
import com.ng.keepawake.schedule.ScheduleSessionPolicy

object ScheduleManager {
    const val ACTION_RECHECK = "com.ng.keepawake.action.SCHEDULE_RECHECK"
    private const val REQUEST_CODE = 7101

    suspend fun applyAndSchedule(context: Context) {
        val repository = (context.applicationContext as NgKeepAwakeApp).repository
        val config = repository.getSchedule()
        if (!config.enabled) {
            cancel(context)
            if (repository.isScheduledSession()) {
                context.sendBroadcast(
                    Intent(context, com.ng.keepawake.service.KeepAwakeStopReceiver::class.java)
                        .putExtra(com.ng.keepawake.service.KeepAwakeStopReceiver.EXTRA_SCHEDULED_ONLY, true)
                )
            }
            return
        }
        val active = ScheduleCalculator.isActive(System.currentTimeMillis(), config)
        when (ScheduleSessionPolicy.decide(active, repository.isEnabled(), repository.isScheduledSession())) {
            ScheduleSessionDecision.KEEP_MANUAL -> {
                // A scheduled window must not take ownership of, reset, or replace
                // a manually-started session and its timer.
                scheduleNext(context, config)
                return
            }
            ScheduleSessionDecision.START_SCHEDULED -> {
                repository.setScheduledSession(true)
                repository.setEndAt(0L)
            }
            ScheduleSessionDecision.STOP_SCHEDULED -> {
                context.sendBroadcast(
                    Intent(context, com.ng.keepawake.service.KeepAwakeStopReceiver::class.java)
                        .putExtra(com.ng.keepawake.service.KeepAwakeStopReceiver.EXTRA_SCHEDULED_ONLY, true)
                )
                scheduleNext(context, config)
                return
            }
            ScheduleSessionDecision.NO_CHANGE -> {
                scheduleNext(context, config)
                return
            }
        }
        if (active && !Settings.canDrawOverlays(context)) {
            repository.setState(com.ng.keepawake.data.KeepAwakeState.Error)
            repository.setEndAt(0L)
            com.ng.keepawake.BootReceiver.showResumeNotification(context)
            scheduleNext(context, config)
            return
        }
        if (active) {
            repository.setState(com.ng.keepawake.data.KeepAwakeState.On)
            val serviceIntent = Intent(context, com.ng.keepawake.service.KeepAwakeService::class.java)
                .setAction(com.ng.keepawake.service.KeepAwakeIntents.ACTION_START)
            try {
                androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
            } catch (_: RuntimeException) {
                repository.setState(com.ng.keepawake.data.KeepAwakeState.Error)
                repository.setEndAt(0L)
                com.ng.keepawake.BootReceiver.showResumeNotification(context)
            }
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
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.atMillis, pending)
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.atMillis, pending)
            }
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

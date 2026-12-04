package com.ng.keepawake.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.ng.keepawake.MainActivity
import com.ng.keepawake.R

object KeepAwakeNotification {
    const val CHANNEL_ID = "ng_keep_awake_status"
    const val NOTIFICATION_ID = 4101

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
        )
    }

    fun build(context: Context, limited: Boolean, paused: Boolean = false, endAtMillis: Long = 0L): Notification {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            context, 1, Intent(context, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val remaining = if (endAtMillis > System.currentTimeMillis()) {
            ((endAtMillis - System.currentTimeMillis() + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        } else 0
        val content = when {
            remaining > 0 && paused -> context.getString(R.string.notification_paused_remaining, remaining)
            remaining > 0 && limited -> context.getString(R.string.notification_limited_remaining, remaining)
            remaining > 0 -> context.getString(R.string.notification_remaining, remaining)
            paused -> context.getString(R.string.notification_paused)
            limited -> context.getString(R.string.notification_limited)
            else -> context.getString(R.string.notification_active)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_screen_sun)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(content)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, context.getString(R.string.action_turn_off), stop)
            .build()
    }
}

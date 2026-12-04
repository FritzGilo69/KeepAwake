package com.ng.keepawake.widget

import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.padding
import androidx.glance.Button
import androidx.glance.text.Text
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.R
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService

class NgKeepAwakeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
        val repository = (context.applicationContext as NgKeepAwakeApp).repository
        repository.restore()
        val serviceRunning = KeepAwakeService.isRunning(context)
        val active = repository.isEnabled() && serviceRunning
        val status = when {
            repository.isEnabled() && !serviceRunning -> R.string.status_error
            else -> when (repository.state.value) {
            com.ng.keepawake.data.KeepAwakeState.On -> R.string.status_on
            com.ng.keepawake.data.KeepAwakeState.Limited -> R.string.status_limited
            com.ng.keepawake.data.KeepAwakeState.Paused -> R.string.status_paused
            com.ng.keepawake.data.KeepAwakeState.Error -> R.string.status_error
            com.ng.keepawake.data.KeepAwakeState.Off -> R.string.status_off
            }
        }
        provideContent {
            GlanceTheme {
                Column(modifier = GlanceModifier.fillMaxWidth().padding(12.dp)) {
                    Text(context.getString(R.string.app_name))
                    Text(context.getString(status))
                    Button(
                        text = context.getString(if (active) R.string.action_turn_off else R.string.widget_turn_on),
                        onClick = actionRunCallback<ToggleKeepAwakeAction>()
                    )
                }
            }
        }
    }
}

class ToggleKeepAwakeAction : ActionCallback {
    override suspend fun onAction(context: android.content.Context, glanceId: GlanceId, parameters: ActionParameters) {
        val repo = (context.applicationContext as NgKeepAwakeApp).repository
        repo.restore()
        val active = repo.isEnabled() && KeepAwakeService.isRunning(context)
        if (active) {
            context.sendBroadcast(Intent(context, com.ng.keepawake.service.KeepAwakeStopReceiver::class.java))
        } else if (android.provider.Settings.canDrawOverlays(context)) {
            repo.setEndAt(0L)
            repo.setScheduledSession(false)
            repo.setState(com.ng.keepawake.data.KeepAwakeState.On)
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, KeepAwakeService::class.java).setAction(KeepAwakeIntents.ACTION_START)
                )
            } catch (_: RuntimeException) {
                repo.setState(com.ng.keepawake.data.KeepAwakeState.Error)
                repo.setEndAt(0L)
            }
        } else {
            context.startActivity(Intent(context, com.ng.keepawake.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }
}

class NgKeepAwakeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NgKeepAwakeWidget()
}

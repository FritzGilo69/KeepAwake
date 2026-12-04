package com.ng.keepawake.widget

import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionRunCallback
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.padding
import androidx.glance.material3.Button
import androidx.glance.text.Text
import androidx.glance.unit.ColorProvider
import androidx.glance.color.ColorProvider
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.currentState
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.layout.fillMaxWidth
import androidx.glance.unit.dp
import com.ng.keepawake.NgKeepAwakeApp
import com.ng.keepawake.R
import com.ng.keepawake.service.KeepAwakeIntents
import com.ng.keepawake.service.KeepAwakeService

class NgKeepAwakeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: android.content.Context, id: GlanceId) {
        val active = (context.applicationContext as NgKeepAwakeApp).repository.isEnabled()
        provideContent {
            GlanceTheme {
                Column(modifier = GlanceModifier.fillMaxWidth().padding(12.dp)) {
                    Text(context.getString(R.string.app_name))
                    Text(context.getString(if (active) R.string.status_on else R.string.status_off))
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
        val active = repo.isEnabled()
        val intent = Intent(context, KeepAwakeService::class.java)
            .setAction(if (active) KeepAwakeIntents.ACTION_STOP else KeepAwakeIntents.ACTION_START)
        if (active) context.startService(intent) else ContextCompat.startForegroundService(context, intent)
    }
}

class NgKeepAwakeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NgKeepAwakeWidget()
}

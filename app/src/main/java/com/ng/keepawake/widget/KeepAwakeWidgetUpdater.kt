package com.ng.keepawake.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager

object KeepAwakeWidgetUpdater {
    suspend fun update(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        manager.getGlanceIds(NgKeepAwakeWidget::class.java).forEach { NgKeepAwakeWidget().update(context, it) }
    }
}

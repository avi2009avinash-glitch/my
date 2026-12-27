package com.avinash.mydevice

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class DeviceWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = refresh(c)

    companion object {
        fun refresh(c: Context) {
            val lines = Bt.paired(c).filter { Bt.connected(c, it) }.map {
                val level = Bt.battery(it)
                Bt.name(c, it) + if (level >= 0) "  $level%" else ""
            }
            val views = RemoteViews(c.packageName, R.layout.widget)
            views.setTextViewText(
                R.id.widgetText,
                "My Device\n" + if (lines.isEmpty()) "No device connected" else lines.joinToString("\n")
            )
            views.setOnClickPendingIntent(
                R.id.widgetText,
                PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            )
            AppWidgetManager.getInstance(c)
                .updateAppWidget(ComponentName(c, DeviceWidget::class.java), views)
        }
    }
}

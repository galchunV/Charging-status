package com.voltgrid.chargemonitor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class VoltGridWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAllWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        updateAllWidgets(context)
    }

    companion object {
        fun updateAllWidgets(
            context: Context,
            manager: AppWidgetManager = AppWidgetManager.getInstance(context),
            widgetIds: IntArray = manager.getAppWidgetIds(
                ComponentName(context, VoltGridWidgetProvider::class.java)
            )
        ) {
            if (widgetIds.isEmpty()) return
            val snap = BatteryTelemetry.readSnapshot(context)

            val launchIntent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val statusEn = when {
                snap.levelPct >= snap.targetLimitPct && snap.isCharging -> "Limit Reached"
                snap.isCharging -> "Charging"
                else -> "Standby"
            }

            val etaEn = when {
                snap.levelPct >= 100 -> "Full"
                snap.isCharging -> BatteryTelemetry.formatDurationEn(snap.etaSeconds)
                else -> "--"
            }

            val batteryLine = if (snap.gainedPct > 0) {
                "Battery: ${snap.levelPct}% (+${snap.gainedPct}%)"
            } else {
                "Battery: ${snap.levelPct}%"
            }

            for (appWidgetId in widgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_voltgrid)
                views.setTextViewText(R.id.widget_status, statusEn)
                views.setTextViewText(R.id.widget_watts, String.format("%.1f W", snap.watts))
                views.setTextViewText(R.id.widget_eta, etaEn)
                views.setProgressBar(R.id.widget_progress, 100, snap.levelPct, false)
                views.setTextViewText(R.id.widget_battery, batteryLine)
                views.setTextViewText(R.id.widget_limit, "Limit: ${snap.targetLimitPct}%")
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}

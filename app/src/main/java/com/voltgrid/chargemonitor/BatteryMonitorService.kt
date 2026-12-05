package com.voltgrid.chargemonitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat

class BatteryMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var limitNotified = false

    private val ticker = object : Runnable {
        override fun run() {
            val snap = BatteryTelemetry.readSnapshot(this@BatteryMonitorService)
            VoltGridWidgetProvider.updateAllWidgets(this@BatteryMonitorService)
            updateOngoingNotification(snap)

            if (snap.isCharging && snap.levelPct >= snap.targetLimitPct) {
                if (!limitNotified) {
                    limitNotified = true
                    sendLimitReachedAlert(snap.levelPct, snap.targetLimitPct)
                }
            } else if (snap.levelPct < snap.targetLimitPct) {
                limitNotified = false
            }

            handler.postDelayed(this, 3000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createChannels()
        startForeground(NOTIF_ID, buildOngoingNotification(BatteryTelemetry.readSnapshot(this)))
        handler.post(ticker)
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "VoltGrid Live Monitor",
                NotificationManager.IMPORTANCE_LOW
            )
            val alert = NotificationChannel(
                CHANNEL_ALERT,
                "VoltGrid Charge Limit Alert",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(ongoing)
            nm.createNotificationChannel(alert)
        }
    }

    private fun buildOngoingNotification(snap: BatterySnapshot): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val eta = if (snap.isCharging) BatteryTelemetry.formatDurationEn(snap.etaSeconds) else "--"
        val title = String.format("%.1f W · %d%% (Limit %d%%)", snap.watts, snap.levelPct, snap.targetLimitPct)
        val text = if (snap.isCharging) "Time to 100%: $eta · +${snap.gainedPct}% gained" else "Standby"

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun updateOngoingNotification(snap: BatterySnapshot) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildOngoingNotification(snap))
    }

    private fun sendLimitReachedAlert(levelPct: Int, limitPct: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Charge Limit ${limitPct}% Reached")
            .setContentText("Battery is at ${levelPct}%. Unplug charger to preserve battery health.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(ALERT_NOTIF_ID, notif)
    }

    companion object {
        private const val CHANNEL_ONGOING = "voltgrid_ongoing"
        private const val CHANNEL_ALERT = "voltgrid_limit_alert"
        private const val NOTIF_ID = 1001
        private const val ALERT_NOTIF_ID = 1002
        var isRunning = false
    }
}

package com.voltgrid.chargemonitor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvLevel: TextView
    private lateinit var tvWatts: TextView
    private lateinit var tvGained: TextView
    private lateinit var tvEta: TextView
    private lateinit var tvElectrical: TextView
    private lateinit var tvLimitValue: TextView
    private lateinit var progressBattery: ProgressBar
    private lateinit var seekLimit: SeekBar
    private lateinit var btnToggleService: Button

    private val handler = Handler(Looper.getMainLooper())
    private val refreshRunnable = object : Runnable {
        override fun run() {
            renderTelemetry()
            handler.postDelayed(this, 1500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tv_status)
        tvLevel = findViewById(R.id.tv_level)
        tvWatts = findViewById(R.id.tv_watts)
        tvGained = findViewById(R.id.tv_gained)
        tvEta = findViewById(R.id.tv_eta)
        tvElectrical = findViewById(R.id.tv_electrical)
        tvLimitValue = findViewById(R.id.tv_limit_value)
        progressBattery = findViewById(R.id.progress_battery)
        seekLimit = findViewById(R.id.seek_limit)
        btnToggleService = findViewById(R.id.btn_toggle_service)

        val initialLimit = BatteryTelemetry.getTargetLimit(this)
        seekLimit.progress = initialLimit - 50
        tvLimitValue.text = "${initialLimit}%"

        seekLimit.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val pct = 50 + progress
                tvLimitValue.text = "${pct}%"
                BatteryTelemetry.setTargetLimit(this@MainActivity, pct)
                VoltGridWidgetProvider.updateAllWidgets(this@MainActivity)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        findViewById<Button>(R.id.btn_limit_80).setOnClickListener { setLimit(80) }
        findViewById<Button>(R.id.btn_limit_90).setOnClickListener { setLimit(90) }
        findViewById<Button>(R.id.btn_limit_100).setOnClickListener { setLimit(100) }

        findViewById<Button>(R.id.btn_reset_session).setOnClickListener {
            val snap = BatteryTelemetry.readSnapshot(this)
            BatteryTelemetry.resetSessionStart(this, snap.levelPct)
            renderTelemetry()
        }

        btnToggleService.setOnClickListener {
            if (BatteryMonitorService.isRunning) {
                stopService(Intent(this, BatteryMonitorService::class.java))
            } else {
                requestNotificationPermissionIfNeeded()
                ContextCompat.startForegroundService(
                    this,
                    Intent(this, BatteryMonitorService::class.java)
                )
            }
            handler.postDelayed({ updateServiceButtonLabel() }, 200L)
        }

        requestNotificationPermissionIfNeeded()
        updateServiceButtonLabel()
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshRunnable)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshRunnable)
        super.onPause()
    }

    private fun setLimit(pct: Int) {
        seekLimit.progress = pct - 50
        tvLimitValue.text = "${pct}%"
        BatteryTelemetry.setTargetLimit(this, pct)
        VoltGridWidgetProvider.updateAllWidgets(this)
        renderTelemetry()
    }

    private fun renderTelemetry() {
        val snap = BatteryTelemetry.readSnapshot(this)
        VoltGridWidgetProvider.updateAllWidgets(this)

        tvLevel.text = "${snap.levelPct}%"
        progressBattery.progress = snap.levelPct
        tvWatts.text = String.format("%.1f W", snap.watts)
        tvGained.text = "+${snap.gainedPct}%"
        tvEta.text = if (snap.levelPct >= 100) {
            "Full"
        } else if (snap.isCharging) {
            BatteryTelemetry.formatDurationEn(snap.etaSeconds)
        } else {
            "—"
        }

        tvElectrical.text = String.format(
            "%.2f V · %.2f A · %.1f °C",
            snap.volts,
            snap.amps,
            snap.tempC
        )

        tvStatus.text = when {
            snap.isCharging && snap.levelPct >= snap.targetLimitPct ->
                "▲ Лимит ${snap.targetLimitPct}% достигнут — отключите кабель"
            snap.isCharging -> "● Идёт зарядка (BatteryManager)"
            else -> "○ Кабель не подключён"
        }
    }

    private fun updateServiceButtonLabel() {
        btnToggleService.text = if (BatteryMonitorService.isRunning) {
            "Остановить сервис"
        } else {
            "Фоновый мониторинг"
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }
}

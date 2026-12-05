package com.voltgrid.chargemonitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class BatterySnapshot(
    val levelPct: Int,
    val isCharging: Boolean,
    val watts: Double,
    val volts: Double,
    val amps: Double,
    val tempC: Double,
    val etaSeconds: Long?,
    val gainedPct: Int,
    val targetLimitPct: Int
)

object BatteryTelemetry {
    private const val PREFS_NAME = "voltgrid_prefs"
    private const val KEY_LIMIT = "target_limit_pct"
    private const val KEY_START_PCT = "session_start_pct"
    private const val KEY_WAS_CHARGING = "was_charging"

    fun getTargetLimit(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_LIMIT, 80).coerceIn(50, 100)
    }

    fun setTargetLimit(context: Context, limitPct: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LIMIT, limitPct.coerceIn(50, 100))
            .apply()
    }

    fun resetSessionStart(context: Context, currentPct: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_START_PCT, currentPct)
            .apply()
    }

    fun readSnapshot(context: Context): BatterySnapshot {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else 0

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val rawVoltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val volts = if (rawVoltageMv > 100) rawVoltageMv / 1000.0 else rawVoltageMv.toDouble()

        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = rawTemp / 10.0

        // Read instantaneous current via BatteryManager; fallback to average current if 0
        var rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (rawCurrent == 0 || rawCurrent == Int.MIN_VALUE) {
            rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        }

        val absCurrent = if (rawCurrent == Int.MIN_VALUE) 0 else abs(rawCurrent)
        // Standard Android API uses microamperes (uA), though some OEM kernels report mA (< 15000)
        val amps = when {
            absCurrent == 0 -> 0.0
            absCurrent < 15_000 -> absCurrent / 1_000.0
            else -> absCurrent / 1_000_000.0
        }

        val watts = if (isCharging && volts > 0.0) volts * amps else 0.0

        var etaSeconds: Long? = null
        if (isCharging && levelPct < 100) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val ms = bm.computeChargeTimeRemaining()
                if (ms > 0) {
                    etaSeconds = ms / 1000L
                }
            }
            // Fallback calculation if OS returns -1 right after cable plug-in
            if (etaSeconds == null && watts > 1.0) {
                val chargeCounterUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
                val fullMah = if (chargeCounterUah > 100_000 && levelPct > 5) {
                    (chargeCounterUah / 1000.0) / (levelPct / 100.0)
                } else {
                    4800.0
                }
                val remainingWh = (fullMah / 1000.0) * 3.87 * ((100 - levelPct) / 100.0)
                etaSeconds = ((remainingWh / (watts * 0.88)) * 3600.0).toLong()
            }
        }

        // Track session start % automatically when charging starts
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wasCharging = prefs.getBoolean(KEY_WAS_CHARGING, false)
        var startPct = prefs.getInt(KEY_START_PCT, levelPct)

        if (!wasCharging && isCharging) {
            startPct = levelPct
            prefs.edit()
                .putInt(KEY_START_PCT, levelPct)
                .putBoolean(KEY_WAS_CHARGING, true)
                .apply()
        } else if (wasCharging != isCharging) {
            prefs.edit().putBoolean(KEY_WAS_CHARGING, isCharging).apply()
        }

        if (levelPct < startPct) {
            startPct = levelPct
            prefs.edit().putInt(KEY_START_PCT, levelPct).apply()
        }

        return BatterySnapshot(
            levelPct = levelPct,
            isCharging = isCharging,
            watts = watts,
            volts = volts,
            amps = amps,
            tempC = tempC,
            etaSeconds = etaSeconds,
            gainedPct = max(0, levelPct - startPct),
            targetLimitPct = getTargetLimit(context)
        )
    }

    fun formatDurationEn(seconds: Long?): String {
        if (seconds == null || seconds <= 0) return "--"
        if (seconds < 60) return "< 1m"
        val hrs = seconds / 3600
        val mins = ((seconds % 3600) / 60)
        return if (hrs > 0) String.format("%dh %02dm", hrs, mins) else String.format("%dm", mins)
    }
}

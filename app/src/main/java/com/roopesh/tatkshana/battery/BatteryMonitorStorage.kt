package com.roopesh.tatkshana.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

data class BatteryMonitorConfig(
    val enabled: Boolean = false,
    val minPercent: Int = 15,
    val skippedForCurrentDischarge: Boolean = false,
    val skippedAtLevel: Int = -1,
    val lastAlertedLevel: Int = -1
)

object BatteryMonitorStorage {
    private const val PREFS_NAME = "tatkshana_battery_monitor_prefs"
    private const val KEY_ENABLED = "battery_monitor_enabled"
    private const val KEY_MIN_PERCENT = "battery_monitor_min_percent"
    private const val KEY_SKIPPED_DISCHARGE = "battery_monitor_skipped_discharge"
    private const val KEY_SKIPPED_AT_LEVEL = "battery_monitor_skipped_at_level"
    private const val KEY_LAST_ALERTED_LEVEL = "battery_monitor_last_alerted_level"

    fun loadConfig(context: Context): BatteryMonitorConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return BatteryMonitorConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            minPercent = prefs.getInt(KEY_MIN_PERCENT, 15).coerceIn(0, 100),
            skippedForCurrentDischarge = prefs.getBoolean(KEY_SKIPPED_DISCHARGE, false),
            skippedAtLevel = prefs.getInt(KEY_SKIPPED_AT_LEVEL, -1),
            lastAlertedLevel = prefs.getInt(KEY_LAST_ALERTED_LEVEL, -1)
        )
    }

    fun saveConfig(context: Context, config: BatteryMonitorConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_MIN_PERCENT, config.minPercent.coerceIn(0, 100))
            .putBoolean(KEY_SKIPPED_DISCHARGE, config.skippedForCurrentDischarge)
            .putInt(KEY_SKIPPED_AT_LEVEL, config.skippedAtLevel)
            .putInt(KEY_LAST_ALERTED_LEVEL, config.lastAlertedLevel)
            .apply()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val current = loadConfig(context)
        saveConfig(
            context,
            current.copy(
                enabled = enabled,
                skippedForCurrentDischarge = false,
                skippedAtLevel = -1,
                lastAlertedLevel = -1
            )
        )
    }

    fun setMinPercent(context: Context, minPercent: Int) {
        val current = loadConfig(context)
        saveConfig(
            context,
            current.copy(
                minPercent = minPercent.coerceIn(0, 100),
                skippedForCurrentDischarge = false,
                skippedAtLevel = -1,
                lastAlertedLevel = -1
            )
        )
    }

    fun markSkippedForNow(context: Context, currentBatteryPct: Int) {
        val current = loadConfig(context)
        saveConfig(
            context,
            current.copy(
                skippedForCurrentDischarge = false,
                skippedAtLevel = currentBatteryPct.coerceIn(0, 100)
            )
        )
    }

    fun clearSkipForLevel(context: Context) {
        val current = loadConfig(context)
        if (current.skippedAtLevel != -1 || current.skippedForCurrentDischarge) {
            saveConfig(
                context,
                current.copy(
                    skippedForCurrentDischarge = false,
                    skippedAtLevel = -1
                )
            )
        }
    }

    fun recordAlertedLevel(context: Context, level: Int) {
        val current = loadConfig(context)
        saveConfig(context, current.copy(lastAlertedLevel = level))
    }

    fun resetCycleState(context: Context) {
        val current = loadConfig(context)
        if (
            current.skippedForCurrentDischarge ||
            current.skippedAtLevel != -1 ||
            current.lastAlertedLevel != -1
        ) {
            saveConfig(
                context,
                current.copy(
                    skippedForCurrentDischarge = false,
                    skippedAtLevel = -1,
                    lastAlertedLevel = -1
                )
            )
        }
    }

    fun readCurrentBatteryStatus(context: Context): Pair<Int, Boolean> {
        val stickyIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = stickyIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = stickyIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100

        val status = stickyIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = stickyIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0

        return pct to isCharging
    }
}
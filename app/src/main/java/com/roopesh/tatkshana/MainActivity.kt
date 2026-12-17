package com.roopesh.tatkshana

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private val TatkshanaDarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF06131C),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF1F1602),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A2234),
    onSurfaceVariant = Color(0xFF94A3B8)
)

private val TatkshanaLightScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFD97706),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569)
)

object AlarmLifecycleController {
    const val ACTION_TASKS_UPDATED = "com.roopesh.tatkshana.ACTION_TASKS_UPDATED"
    const val ACTION_MUTE_SOUND_KEEP_VIBRATION = "com.roopesh.tatkshana.ACTION_MUTE_SOUND_KEEP_VIBRATION"
    const val EXTRA_TASK_ID = "TASK_ID"

    fun launchRingingPopup(context: Context, taskId: String, leadLabel: String? = null) {
        val ringIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra("TASK_ID", taskId)
            if (!leadLabel.isNullOrBlank()) {
                putExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL, leadLabel)
            }
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    taskId.hashCode(),
                    ringIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val options = ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode =
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
                pendingIntent.send(options.toBundle())
            } else {
                context.startActivity(ringIntent)
            }
        } catch (_: Exception) {
            try {
                context.startActivity(ringIntent)
            } catch (_: Exception) {
            }
        }
    }

    fun onAlarmDismissed(context: Context, taskId: String): List<ReminderTask> {
        val current = TaskStorage.loadTasks(context)
        val updated = current.map { item ->
            if (item.id != taskId) {
                item
            } else {
                val nextTrigger = AlarmScheduler.computeNextTriggerMillis(item)
                val pastEnd = item.endDateMillis > 0L && (nextTrigger == null || nextTrigger > item.endDateMillis)
                if (item.scheduleType == ScheduleType.ONE_TIME || nextTrigger == null || pastEnd) {
                    item.copy(isEnabled = false)
                } else {
                    item.copy(triggerTimeMillis = nextTrigger, isEnabled = true)
                }
            }
        }
        TaskStorage.saveTasks(context, updated)
        AlarmScheduler.cancelTask(context, taskId)
        updated.firstOrNull { it.id == taskId && it.isEnabled }?.let { activeRecurring ->
            AlarmScheduler.scheduleTask(context, activeRecurring)
        }
        context.sendBroadcast(Intent(ACTION_TASKS_UPDATED).setPackage(context.packageName))
        return updated
    }

    fun completeFromPopupSilence(context: Context, taskId: String): List<ReminderTask> {
        AlarmScheduler.cancelTask(context, taskId)
        val current = TaskStorage.loadTasks(context)
        val updated = current.map { item ->
            if (item.id != taskId) {
                item
            } else {
                val nextTime = if (item.scheduleType == ScheduleType.ONE_TIME) {
                    null
                } else {
                    val candidate = AlarmScheduler.computeNextTriggerMillis(
                        item,
                        System.currentTimeMillis() + 5_000L
                    )
                    if (candidate != null && item.endDateMillis > 0L && candidate > item.endDateMillis) {
                        null
                    } else {
                        candidate
                    }
                }
                item.copy(
                    isEnabled = nextTime != null,
                    triggerTimeMillis = nextTime ?: item.triggerTimeMillis
                )
            }
        }
        TaskStorage.saveTasks(context, updated)
        updated.firstOrNull { it.id == taskId && it.isEnabled }?.let { activeNext ->
            AlarmScheduler.scheduleTask(context, activeNext, activeNext.triggerTimeMillis)
        }
        context.sendBroadcast(Intent(ACTION_TASKS_UPDATED).setPackage(context.packageName))
        return updated
    }

    fun muteSoundKeepVibration(context: Context, taskId: String? = null) {
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = "MUTE_SOUND_KEEP_VIBRATION"
            if (taskId != null) putExtra(EXTRA_TASK_ID, taskId)
        }
        try {
            context.startService(serviceIntent)
        } catch (_: Exception) {
        }
    }

    fun setRingingUiVisible(context: Context, visible: Boolean, taskId: String? = null) {
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = if (visible) "HIDE_POPUP_FOR_RINGING_UI" else "SHOW_POPUP_IF_NEEDED"
            if (taskId != null) putExtra(EXTRA_TASK_ID, taskId)
        }
        try {
            context.startService(serviceIntent)
        } catch (_: Exception) {
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialMode = ThemeStorage.loadThemeMode(this)
        setContent {
            TatkshanaTheme(themeMode = initialMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TatkshanaApp()
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            AlarmLifecycleController.muteSoundKeepVibration(this)
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun TatkshanaTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        AppThemeMode.LIGHT -> TatkshanaLightScheme
        AppThemeMode.DARK, AppThemeMode.COLORFUL -> TatkshanaDarkScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
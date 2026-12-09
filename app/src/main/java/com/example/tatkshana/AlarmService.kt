package com.roopesh.tatkshana

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var activePriority: PriorityLevel = PriorityLevel.NORMAL
    private var activeTaskId: String? = null
    private var soundSilencedManually: Boolean = false
    private var isRingingUiVisible: Boolean = false

    private var windowManager: WindowManager? = null
    private var topOverlayView: View? = null

    private val timeoutHandler = Handler(Looper.getMainLooper())

    private val stopSoundAfter30sRunnable = Runnable {
        if (isNormalOrMedium(activePriority) && !soundSilencedManually) {
            silenceAlarmSound()
        }
    }

    private val autoExpireNormalMediumAfter1mRunnable = Runnable {
        if (isNormalOrMedium(activePriority)) {
            val taskId = activeTaskId
            removeTopOverlayBanner()
            stopAlarmPlayback()
            if (!taskId.isNullOrBlank()) {
                try {
                    AlarmLifecycleController.completeFromPopupSilence(this, taskId)
                } catch (_: Exception) {
                }
            }
            AlarmRingingActivity.closeRingingScreen()
            clearRingingState()
            stopSelf()
        }
    }

    private val stopHighCriticalVibrationAfter7mRunnable = Runnable {
        if (!isNormalOrMedium(activePriority)) {
            stopVibration()
        }
    }

    private fun clearRingingState() {
        isRinging = false
        currentRingingTaskId = null
        activeTaskId = null
    }

    private fun removeTopOverlayBanner() {
        val viewToRemove = topOverlayView
        topOverlayView = null
        if (viewToRemove == null) return

        val runRemoval = {
            try {
                windowManager?.removeViewImmediate(viewToRemove)
            } catch (_: Exception) {
                try {
                    windowManager?.removeView(viewToRemove)
                } catch (_: Exception) {
                }
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runRemoval()
        } else {
            timeoutHandler.post { runRemoval() }
        }
    }

    private fun showTopOverlayBanner(task: ReminderTask) {
        if (!Settings.canDrawOverlays(this) || isRingingUiVisible) return

        timeoutHandler.post {
            if (isRingingUiVisible || !Settings.canDrawOverlays(this)) {
                removeTopOverlayBanner()
                return@post
            }

            removeTopOverlayBanner()

            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm

            val density = resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()

            try {
                val cardBackground = GradientDrawable().apply {
                    setColor(Color.parseColor("#141C2B"))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(2), Color.parseColor("#38BDF8"))
                }

                val root = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBackground
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    elevation = dp(14).toFloat()
                }

                val badgeText = TextView(this@AlarmService).apply {
                    text = "TATKSHANA ALARM • ${task.priority.label.uppercase()}"
                    setTextColor(Color.parseColor("#38BDF8"))
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                }

                val titleText = TextView(this@AlarmService).apply {
                    text = task.title
                    setTextColor(Color.parseColor("#F8FAFC"))
                    textSize = 16f
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                    setPadding(0, dp(2), 0, dp(8))
                }

                val buttonRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }

                val stopBtn = Button(this@AlarmService).apply {
                    text = if (isNormalOrMedium(task.priority)) "Turn Off" else "Open & Stop"
                    textSize = 12f
                    setTextColor(Color.parseColor("#052E16"))
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#22C55E"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    setOnClickListener {
                        removeTopOverlayBanner()
                        try {
                            if (isNormalOrMedium(task.priority)) {
                                stopAlarmPlayback()
                                AlarmLifecycleController.onAlarmDismissed(this@AlarmService, task.id)
                                AlarmRingingActivity.closeRingingScreen()
                                clearRingingState()
                                stopSelf()
                            } else {
                                isRingingUiVisible = true
                                AlarmLifecycleController.launchRingingPopup(this@AlarmService, task.id)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }

                val snoozeBtn = Button(this@AlarmService).apply {
                    text = "Snooze ${task.snoozeMinutes}m"
                    textSize = 12f
                    setTextColor(Color.parseColor("#F8FAFC"))
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#283548"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    setOnClickListener {
                        removeTopOverlayBanner()
                        try {
                            stopAlarmPlayback()
                            AlarmScheduler.snoozeTask(this@AlarmService, task, task.snoozeMinutes)
                            AlarmRingingActivity.closeRingingScreen()
                            clearRingingState()
                            stopSelf()
                        } catch (_: Exception) {
                        }
                    }
                }

                val expandBtn = Button(this@AlarmService).apply {
                    text = "Full Screen"
                    textSize = 12f
                    setTextColor(Color.parseColor("#06131C"))
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#38BDF8"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    setOnClickListener {
                        removeTopOverlayBanner()
                        try {
                            isRingingUiVisible = true
                            AlarmLifecycleController.launchRingingPopup(this@AlarmService, task.id)
                        } catch (_: Exception) {
                        }
                    }
                }

                val spacer1 = View(this@AlarmService).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(6), 1)
                }
                val spacer2 = View(this@AlarmService).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(6), 1)
                }

                buttonRow.addView(stopBtn)
                buttonRow.addView(spacer1)
                buttonRow.addView(snoozeBtn)
                buttonRow.addView(spacer2)
                buttonRow.addView(expandBtn)

                root.addView(badgeText)
                root.addView(titleText)
                root.addView(buttonRow)

                val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val layoutParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = 0
                    y = dp(32)
                }

                wm.addView(root, layoutParams)
                topOverlayView = root
            } catch (_: Exception) {
                topOverlayView = null
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP_ALARM_ONLY" -> {
                removeTopOverlayBanner()
                stopAlarmPlayback()
                clearRingingState()
                stopSelf()
                return START_NOT_STICKY
            }

            "STOP_ALARM" -> {
                val taskId = intent.getStringExtra("TASK_ID")
                    ?: intent.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
                    ?: activeTaskId
                removeTopOverlayBanner()
                stopAlarmPlayback()
                if (!taskId.isNullOrBlank()) {
                    try {
                        AlarmLifecycleController.onAlarmDismissed(this, taskId)
                    } catch (_: Exception) {
                    }
                }
                AlarmRingingActivity.closeRingingScreen()
                clearRingingState()
                stopSelf()
                return START_NOT_STICKY
            }

            "HIDE_POPUP_FOR_RINGING_UI" -> {
                isRingingUiVisible = true
                removeTopOverlayBanner()
                return START_STICKY
            }

            "SHOW_POPUP_IF_NEEDED" -> {
                isRingingUiVisible = false
                activeTaskId?.let { id ->
                    TaskStorage.getTaskById(this, id)?.let { showTopOverlayBanner(it) }
                }
                return START_STICKY
            }

            "SILENCE_FROM_POPUP" -> {
                val taskId = intent.getStringExtra("TASK_ID") ?: activeTaskId
                val task = taskId?.let { TaskStorage.getTaskById(this, it) }
                val priority = task?.priority ?: activePriority

                removeTopOverlayBanner()

                if (isNormalOrMedium(priority)) {
                    stopAlarmPlayback()
                    if (!taskId.isNullOrBlank()) {
                        try {
                            AlarmLifecycleController.completeFromPopupSilence(this, taskId)
                        } catch (_: Exception) {
                        }
                    }
                    AlarmRingingActivity.closeRingingScreen()
                    clearRingingState()
                    try {
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                            )
                        }
                        startActivity(mainIntent)
                    } catch (_: Exception) {
                    }
                    stopSelf()
                    return START_NOT_STICKY
                } else {
                    soundSilencedManually = true
                    silenceAlarmSound()
                    ensureVibrationRunning()
                    scheduleHighCritical7mVibrationCap()
                    if (!taskId.isNullOrBlank()) {
                        AlarmLifecycleController.launchRingingPopup(this, taskId)
                    }
                    return START_STICKY
                }
            }

            "MUTE_SOUND_KEEP_VIBRATION",
            AlarmLifecycleController.ACTION_MUTE_SOUND_KEEP_VIBRATION -> {
                soundSilencedManually = true
                silenceAlarmSound()

                if (isNormalOrMedium(activePriority)) {
                    ensureVibrationRunning()
                } else {
                    ensureVibrationRunning()
                    scheduleHighCritical7mVibrationCap()
                }

                return START_STICKY
            }
        }

        val taskId = intent?.getStringExtra("TASK_ID")
            ?: intent?.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
            ?: return START_NOT_STICKY

        val task = TaskStorage.getTaskById(this, taskId)
            ?: return START_NOT_STICKY

        isRinging = true
        currentRingingTaskId = taskId
        activeTaskId = taskId
        activePriority = task.priority

        createNotificationChannel()

        val fullScreenIntent = Intent(
            this,
            AlarmRingingActivity::class.java
        ).apply {
            putExtra("TASK_ID", taskId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            taskId.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePageIntent = Intent(
            this,
            AlarmRingingActivity::class.java
        ).apply {
            putExtra("TASK_ID", taskId)
            putExtra("FOCUS_SNOOZE", true)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }

        val snoozePagePendingIntent = PendingIntent.getActivity(
            this,
            taskId.hashCode() + 2,
            snoozePageIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silenceIntent = Intent(
            this,
            AlarmService::class.java
        ).apply {
            action = "SILENCE_FROM_POPUP"
            putExtra("TASK_ID", taskId)
        }

        val silencePendingIntent = PendingIntent.getService(
            this,
            taskId.hashCode() + 1,
            silenceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silenceActionLabel = if (isNormalOrMedium(task.priority)) {
            "Turn Off"
        } else {
            "Silence & Open"
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Tatkshana • ${task.priority.label}")
            .setContentText("${task.title} — Tap to open alarm & stop")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(
                android.R.drawable.ic_lock_idle_alarm,
                "Snooze",
                snoozePagePendingIntent
            )
            .addAction(
                android.R.drawable.ic_lock_silent_mode,
                silenceActionLabel,
                silencePendingIntent
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1001,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(1001, notification)
        }

        startAlarmPlayback(task)

        if (!isRingingUiVisible && Settings.canDrawOverlays(this)) {
            showTopOverlayBanner(task)
        }

        return START_STICKY
    }

    private fun isNormalOrMedium(priority: PriorityLevel): Boolean {
        return priority == PriorityLevel.NORMAL ||
                priority == PriorityLevel.MEDIUM
    }

    private fun clearTimers() {
        timeoutHandler.removeCallbacks(stopSoundAfter30sRunnable)
        timeoutHandler.removeCallbacks(autoExpireNormalMediumAfter1mRunnable)
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)
    }

    private fun scheduleHighCritical7mVibrationCap() {
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)
        timeoutHandler.postDelayed(
            stopHighCriticalVibrationAfter7mRunnable,
            SEVEN_MINUTES_MILLIS
        )
    }

    private fun startAlarmPlayback(task: ReminderTask) {
        stopAlarmPlayback()

        activePriority = task.priority
        activeTaskId = task.id
        soundSilencedManually = false

        val defaultUri = RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_ALARM
        ) ?: RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_RINGTONE
        ) ?: RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_NOTIFICATION
        )

        val bundledUri = BundledRingtones.resolveUri(
            this,
            task.bundledResName
        )

        val targetUri: Uri = when (task.ringtoneSource) {
            "STORAGE" -> {
                if (!task.audioUri.isNullOrBlank()) {
                    Uri.parse(task.audioUri)
                } else {
                    bundledUri ?: defaultUri
                }
            }

            "BUNDLED" -> bundledUri ?: defaultUri

            else -> defaultUri
        }

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )

                setDataSource(this@AlarmService, targetUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )

                    setDataSource(this@AlarmService, defaultUri)
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (_: Exception) {
            }
        }

        ensureVibrationRunning()

        if (isNormalOrMedium(activePriority)) {
            timeoutHandler.postDelayed(
                stopSoundAfter30sRunnable,
                THIRTY_SECONDS_MILLIS
            )
            timeoutHandler.postDelayed(
                autoExpireNormalMediumAfter1mRunnable,
                ONE_MINUTE_MILLIS
            )
        }
    }

    private fun ensureVibrationRunning() {
        if (vibrator == null) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(
                    Context.VIBRATOR_MANAGER_SERVICE
                ) as VibratorManager

                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
        }

        val pattern = longArrayOf(0, 700, 500)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(pattern, 0)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun silenceAlarmSound() {
        timeoutHandler.removeCallbacks(stopSoundAfter30sRunnable)

        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }

        mediaPlayer = null
    }

    private fun stopVibration() {
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }

        vibrator = null
    }

    private fun stopAlarmPlayback() {
        clearTimers()
        silenceAlarmSound()
        stopVibration()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tatkshana Priority Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen priority alarms"
                setSound(null, null)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val manager = getSystemService(
                NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isRingingUiVisible = false
        removeTopOverlayBanner()
        clearRingingState()
        stopAlarmPlayback()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "tatkshana_alarm_channel_v2"
        private const val THIRTY_SECONDS_MILLIS = 30_000L
        private const val ONE_MINUTE_MILLIS = 60_000L
        private const val SEVEN_MINUTES_MILLIS = 7 * 60_000L

        @Volatile
        var isRinging: Boolean = false
            private set

        @Volatile
        var currentRingingTaskId: String? = null
            private set
    }
}
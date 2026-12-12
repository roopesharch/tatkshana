package com.roopesh.tatkshana

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioAttributes
import android.media.AudioManager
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
import androidx.core.content.ContextCompat

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var activePriority: PriorityLevel = PriorityLevel.ALARM
    private var activeTaskId: String? = null
    private var activeLeadLabel: String? = null
    private var soundSilencedManually: Boolean = false
    private var isRingingUiVisible: Boolean = false
    private var isScreenOffReceiverRegistered: Boolean = false
    private var isVolumeObserverRegistered: Boolean = false

    private var lastAlarmVolume: Int = Int.MIN_VALUE
    private var lastMusicVolume: Int = Int.MIN_VALUE
    private var lastRingVolume: Int = Int.MIN_VALUE

    private var windowManager: WindowManager? = null
    private var topOverlayView: View? = null

    private val timeoutHandler = Handler(Looper.getMainLooper())

    private val volumeContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            if (!isRinging || mediaPlayer == null || soundSilencedManually) return
            if (activePriority == PriorityLevel.CRITICAL) return

            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val currentAlarm = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val currentMusic = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val currentRing = audioManager.getStreamVolume(AudioManager.STREAM_RING)

            if (currentAlarm != lastAlarmVolume ||
                currentMusic != lastMusicVolume ||
                currentRing != lastRingVolume
            ) {
                lastAlarmVolume = currentAlarm
                lastMusicVolume = currentMusic
                lastRingVolume = currentRing

                handleMuteSoundKeepVibration()
            }
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (activePriority == PriorityLevel.CRITICAL) return
                handleMuteSoundKeepVibration()
            }
        }
    }

    private val stopSoundAfter30sRunnable = Runnable {
        if ((activePriority == PriorityLevel.ALARM || activePriority == PriorityLevel.REMINDER) && !soundSilencedManually) {
            silenceAlarmSound()
        }
    }

    private val autoExpireAlarmOrReminderAfter1mRunnable = Runnable {
        if (activePriority == PriorityLevel.ALARM || activePriority == PriorityLevel.REMINDER) {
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

    private val autoExpireCriticalAfter5mRunnable = Runnable {
        if (activePriority == PriorityLevel.CRITICAL) {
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
        if (activePriority == PriorityLevel.HIGH || activePriority == PriorityLevel.CRITICAL) {
            stopVibration()
        }
    }

    private fun handleMuteSoundKeepVibration() {
        if (activePriority == PriorityLevel.CRITICAL) return
        soundSilencedManually = true
        silenceAlarmSound()
        ensureVibrationRunning()
        if (activePriority == PriorityLevel.HIGH) {
            scheduleHighCritical7mVibrationCap()
        }
    }

    private fun turnOffAlarmCompletely(taskId: String?) {
        isMediaCaptureActive = false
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
    }

    private fun turnOffFutureRemindersForEvent(taskId: String?) {
        if (!taskId.isNullOrBlank()) {
            TaskStorage.disableFutureReminders(this, taskId)
            sendBroadcast(Intent(AlarmLifecycleController.ACTION_TASKS_UPDATED).setPackage(packageName))
        }
        isMediaCaptureActive = false
        removeTopOverlayBanner()
        stopAlarmPlayback()
        AlarmRingingActivity.closeRingingScreen()
        clearRingingState()
        stopSelf()
    }

    private fun snapshotVolumes() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        lastAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        lastMusicVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        lastRingVolume = audioManager.getStreamVolume(AudioManager.STREAM_RING)
    }

    private fun registerVolumeObserver() {
        if (isVolumeObserverRegistered) return
        try {
            snapshotVolumes()
            contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeContentObserver
            )
            isVolumeObserverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun unregisterVolumeObserver() {
        if (!isVolumeObserverRegistered) return
        try {
            contentResolver.unregisterContentObserver(volumeContentObserver)
        } catch (_: Exception) {
        }
        isVolumeObserverRegistered = false
    }

    private fun registerScreenOffReceiver() {
        if (isScreenOffReceiverRegistered) return
        try {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isScreenOffReceiverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun unregisterScreenOffReceiver() {
        if (!isScreenOffReceiverRegistered) return
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: Exception) {
        }
        isScreenOffReceiverRegistered = false
    }

    private fun clearRingingState() {
        isRinging = false
        isMediaCaptureActive = false
        currentRingingTaskId = null
        activeTaskId = null
        activeLeadLabel = null
    }

    private fun priorityHexColor(priority: PriorityLevel): String {
        return when (priority) {
            PriorityLevel.ALARM -> "#34D399"
            PriorityLevel.REMINDER -> "#60A5FA"
            PriorityLevel.HIGH -> "#FBBF24"
            PriorityLevel.CRITICAL -> "#F87171"
        }
    }

    private fun openFullRingingPage(taskId: String) {
        AlarmLifecycleController.launchRingingPopup(this, taskId, activeLeadLabel)
    }

    private fun removeTopOverlayBanner() {
        val viewToRemove = topOverlayView
        topOverlayView = null
        if (viewToRemove == null) return

        val runRemoval = {
            try {
                viewToRemove.visibility = View.GONE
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
        if (!Settings.canDrawOverlays(this) || isRingingUiVisible || isMediaCaptureActive || !isRinging) {
            removeTopOverlayBanner()
            return
        }

        timeoutHandler.post {
            if (isRingingUiVisible || isMediaCaptureActive || !isRinging || !Settings.canDrawOverlays(this)) {
                removeTopOverlayBanner()
                return@post
            }

            removeTopOverlayBanner()

            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm

            val density = resources.displayMetrics.density
            fun dp(value: Int): Int = (value * density).toInt()
            val accentColor = Color.parseColor(priorityHexColor(task.priority))

            try {
                val cardSurface = GradientDrawable().apply {
                    setColor(Color.parseColor("#111827"))
                    cornerRadius = dp(22).toFloat()
                    setStroke(dp(1), Color.parseColor("#2A3950"))
                }

                val leftAccentBar = GradientDrawable().apply {
                    setColor(accentColor)
                    cornerRadius = dp(22).toFloat()
                }

                val cardDrawable = LayerDrawable(arrayOf(leftAccentBar, cardSurface)).apply {
                    setLayerInset(1, dp(5), 0, 0, 0)
                }

                val pillDrawable = GradientDrawable().apply {
                    setColor(Color.parseColor("#182234"))
                    cornerRadius = dp(999).toFloat()
                    setStroke(dp(1), accentColor)
                }

                val silentBtnDrawable = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E293B"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), Color.parseColor("#334155"))
                }

                val snoozeBtnDrawable = GradientDrawable().apply {
                    setColor(Color.parseColor("#38BDF8"))
                    cornerRadius = dp(12).toFloat()
                }

                val root = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardDrawable
                    setPadding(dp(18), dp(14), dp(16), dp(14))
                    elevation = dp(18).toFloat()
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        openFullRingingPage(task.id)
                    }
                }

                val headerRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val badgeTextStr = if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
                    "REMINDER • ${activeLeadLabel!!.uppercase()}"
                } else {
                    "${task.priority.label.uppercase()} ALARM"
                }

                val badgeText = TextView(this@AlarmService).apply {
                    text = badgeTextStr
                    background = pillDrawable
                    setTextColor(accentColor)
                    textSize = 10f
                    setTypeface(typeface, Typeface.BOLD)
                    letterSpacing = 0.08f
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                val openCueText = TextView(this@AlarmService).apply {
                    text = "Tap to open ›"
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(10), 0, 0, 0)
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                headerRow.addView(badgeText)
                headerRow.addView(openCueText)

                val titleText = TextView(this@AlarmService).apply {
                    text = task.title
                    setTextColor(Color.parseColor("#F8FAFC"))
                    textSize = 18f
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                    setPadding(0, dp(8), 0, dp(4))
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                root.addView(headerRow)
                root.addView(titleText)

                if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
                    val reminderSubText = TextView(this@AlarmService).apply {
                        text = "Reminder: ${task.title} (${activeLeadLabel})"
                        setTextColor(Color.parseColor("#CBD5E1"))
                        textSize = 12f
                        maxLines = 2
                        setPadding(0, 0, 0, dp(10))
                        setOnClickListener { openFullRingingPage(task.id) }
                    }
                    root.addView(reminderSubText)
                } else {
                    val spacer = View(this@AlarmService).apply {
                        layoutParams = LinearLayout.LayoutParams(1, dp(8))
                    }
                    root.addView(spacer)
                }

                val buttonRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }

                if (task.priority == PriorityLevel.REMINDER) {
                    val stopFutureBtn = Button(this@AlarmService).apply {
                        text = "Stop Future Reminders"
                        textSize = 11f
                        isAllCaps = false
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FCA5A5"))
                        background = silentBtnDrawable
                        backgroundTintList = null
                        minimumHeight = 0
                        minHeight = 0
                        setPadding(dp(12), dp(7), dp(12), dp(7))
                        setOnClickListener {
                            turnOffFutureRemindersForEvent(task.id)
                        }
                    }
                    buttonRow.addView(stopFutureBtn)

                    val spacer = View(this@AlarmService).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(8), 1)
                    }
                    buttonRow.addView(spacer)
                } else if (task.priority != PriorityLevel.CRITICAL) {
                    val silentBtn = Button(this@AlarmService).apply {
                        text = "Silent"
                        textSize = 12f
                        isAllCaps = false
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(Color.parseColor("#E2E8F0"))
                        background = silentBtnDrawable
                        backgroundTintList = null
                        minimumHeight = 0
                        minHeight = 0
                        setPadding(dp(14), dp(7), dp(14), dp(7))
                        setOnClickListener {
                            try {
                                when (task.priority) {
                                    PriorityLevel.ALARM -> {
                                        turnOffAlarmCompletely(task.id)
                                    }

                                    PriorityLevel.HIGH -> {
                                        handleMuteSoundKeepVibration()
                                        openFullRingingPage(task.id)
                                    }

                                    PriorityLevel.REMINDER,
                                    PriorityLevel.CRITICAL -> Unit
                                }
                            } catch (_: Exception) {
                            }
                        }
                    }
                    buttonRow.addView(silentBtn)

                    val spacer = View(this@AlarmService).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(10), 1)
                    }
                    buttonRow.addView(spacer)
                }

                val snoozeBtn = Button(this@AlarmService).apply {
                    text = "Snooze ${task.snoozeMinutes}m"
                    textSize = 12f
                    isAllCaps = false
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#06131C"))
                    background = snoozeBtnDrawable
                    backgroundTintList = null
                    minimumHeight = 0
                    minHeight = 0
                    setPadding(dp(14), dp(7), dp(14), dp(7))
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

                buttonRow.addView(snoozeBtn)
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
                    y = dp(28)
                }

                if (isMediaCaptureActive || isRingingUiVisible || !isRinging) {
                    return@post
                }

                wm.addView(root, layoutParams)
                topOverlayView = root
            } catch (_: Exception) {
                topOverlayView = null
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerScreenOffReceiver()
        registerVolumeObserver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        registerScreenOffReceiver()
        registerVolumeObserver()

        when (intent?.action) {
            "STOP_ALARM_ONLY" -> {
                isMediaCaptureActive = false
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
                turnOffAlarmCompletely(taskId)
                return START_NOT_STICKY
            }

            "DISABLE_FUTURE_REMINDERS" -> {
                val taskId = intent.getStringExtra("TASK_ID")
                    ?: intent.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
                    ?: activeTaskId
                turnOffFutureRemindersForEvent(taskId)
                return START_NOT_STICKY
            }

            "HIDE_POPUP_FOR_RINGING_UI" -> {
                isRingingUiVisible = true
                isMediaCaptureActive = true
                removeTopOverlayBanner()
                return START_STICKY
            }

            "SHOW_POPUP_IF_NEEDED" -> {
                isMediaCaptureActive = false
                isRingingUiVisible = false
                val targetTaskId = intent.getStringExtra("TASK_ID") ?: activeTaskId
                if (isRinging && !targetTaskId.isNullOrBlank()) {
                    TaskStorage.getTaskById(this, targetTaskId)?.let { showTopOverlayBanner(it) }
                }
                return START_STICKY
            }

            "SILENCE_FROM_POPUP" -> {
                val taskId = intent.getStringExtra("TASK_ID") ?: activeTaskId
                val task = taskId?.let { TaskStorage.getTaskById(this, it) }
                val priority = task?.priority ?: activePriority

                if (priority == PriorityLevel.CRITICAL) {
                    if (!taskId.isNullOrBlank()) {
                        openFullRingingPage(taskId)
                    }
                    return START_STICKY
                }

                if (priority == PriorityLevel.ALARM || priority == PriorityLevel.REMINDER) {
                    turnOffAlarmCompletely(taskId)
                    return START_NOT_STICKY
                }

                removeTopOverlayBanner()
                handleMuteSoundKeepVibration()
                if (!taskId.isNullOrBlank()) {
                    openFullRingingPage(taskId)
                }
                return START_STICKY
            }

            "MUTE_SOUND_KEEP_VIBRATION",
            AlarmLifecycleController.ACTION_MUTE_SOUND_KEEP_VIBRATION -> {
                if (activePriority != PriorityLevel.CRITICAL) {
                    handleMuteSoundKeepVibration()
                }
                return START_STICKY
            }
        }

        val taskId = intent?.getStringExtra("TASK_ID")
            ?: intent?.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
            ?: return START_NOT_STICKY

        val task = TaskStorage.getTaskById(this, taskId)
            ?: return START_NOT_STICKY

        val isReminderLead = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, false) ?: false
        if (task.priority == PriorityLevel.REMINDER && isReminderLead && task.futureRemindersDisabled) {
            stopSelf()
            return START_NOT_STICKY
        }

        isRinging = true
        isMediaCaptureActive = false
        currentRingingTaskId = taskId
        activeTaskId = taskId
        activePriority = task.priority
        activeLeadLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL)

        createNotificationChannel()

        val fullScreenIntent = Intent(
            this,
            AlarmRingingActivity::class.java
        ).apply {
            putExtra("TASK_ID", taskId)
            if (!activeLeadLabel.isNullOrBlank()) {
                putExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL, activeLeadLabel)
            }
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

        val stopFutureIntent = Intent(
            this,
            AlarmService::class.java
        ).apply {
            action = "DISABLE_FUTURE_REMINDERS"
            putExtra("TASK_ID", taskId)
        }

        val stopFuturePendingIntent = PendingIntent.getService(
            this,
            taskId.hashCode() + 3,
            stopFutureIntent,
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

        val notifTitle = if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
            "Tatkshana • Reminder ($activeLeadLabel)"
        } else {
            "Tatkshana • ${task.priority.label}"
        }

        val notifText = if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
            "${task.title} — ${activeLeadLabel} event"
        } else {
            "${task.title} — Tap to open alarm & stop"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(notifTitle)
            .setContentText(notifText)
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

        if (task.priority == PriorityLevel.REMINDER) {
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Turn Off Future Reminders",
                stopFuturePendingIntent
            )
        } else if (task.priority != PriorityLevel.CRITICAL) {
            val silenceActionLabel = if (task.priority == PriorityLevel.ALARM) {
                "Turn Off"
            } else {
                "Silent & Open"
            }
            builder.addAction(
                android.R.drawable.ic_lock_silent_mode,
                silenceActionLabel,
                silencePendingIntent
            )
        }

        val notification = builder.build()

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

        if (!isRingingUiVisible && !isMediaCaptureActive && Settings.canDrawOverlays(this)) {
            showTopOverlayBanner(task)
        }

        return START_STICKY
    }

    private fun clearTimers() {
        timeoutHandler.removeCallbacks(stopSoundAfter30sRunnable)
        timeoutHandler.removeCallbacks(autoExpireAlarmOrReminderAfter1mRunnable)
        timeoutHandler.removeCallbacks(autoExpireCriticalAfter5mRunnable)
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)
    }

    private fun scheduleHighCritical7mVibrationCap() {
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)
        timeoutHandler.postDelayed(
            stopHighCriticalVibrationAfter7mRunnable,
            SEVEN_MINUTES_MILLIS
        )
    }

    private fun buildAlarmAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    private fun startAlarmPlayback(task: ReminderTask) {
        stopAlarmPlayback()

        activePriority = task.priority
        activeTaskId = task.id
        soundSilencedManually = false
        snapshotVolumes()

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
                setAudioAttributes(buildAlarmAudioAttributes())
                setDataSource(this@AlarmService, targetUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(buildAlarmAudioAttributes())
                    setDataSource(this@AlarmService, defaultUri)
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (_: Exception) {
            }
        }

        ensureVibrationRunning()

        when (activePriority) {
            PriorityLevel.ALARM, PriorityLevel.REMINDER -> {
                timeoutHandler.postDelayed(
                    stopSoundAfter30sRunnable,
                    THIRTY_SECONDS_MILLIS
                )
                timeoutHandler.postDelayed(
                    autoExpireAlarmOrReminderAfter1mRunnable,
                    ONE_MINUTE_MILLIS
                )
            }

            PriorityLevel.HIGH -> Unit

            PriorityLevel.CRITICAL -> {
                timeoutHandler.postDelayed(
                    autoExpireCriticalAfter5mRunnable,
                    FIVE_MINUTES_MILLIS
                )
            }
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
        unregisterVolumeObserver()
        unregisterScreenOffReceiver()
        isRingingUiVisible = false
        isMediaCaptureActive = false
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
        private const val FIVE_MINUTES_MILLIS = 5 * 60_000L
        private const val SEVEN_MINUTES_MILLIS = 7 * 60_000L

        @Volatile
        var isRinging: Boolean = false
            private set

        @Volatile
        var currentRingingTaskId: String? = null
            private set

        @Volatile
        var isMediaCaptureActive: Boolean = false
    }
}
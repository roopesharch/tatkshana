package com.roopesh.tatkshana

import android.animation.ValueAnimator
import android.app.AlarmManager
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
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class AlarmService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var activePriority: PriorityLevel = PriorityLevel.ALARM
    private var activeTaskId: String? = null
    private var activeLeadLabel: String? = null
    private var soundSilencedManually: Boolean = false
    private var pausedForCapture: Boolean = false
    private var isRingingUiVisible: Boolean = false
    private var isScreenOffReceiverRegistered: Boolean = false
    private var isVolumeObserverRegistered: Boolean = false

    private var lastRandomChaseUri: Uri? = null
    private var randomChaseDefaultUri: Uri? = null
    private var isRandomChaseActive: Boolean = false

    private var lastAlarmVolume: Int = Int.MIN_VALUE
    private var lastMusicVolume: Int = Int.MIN_VALUE
    private var lastRingVolume: Int = Int.MIN_VALUE

    private var windowManager: WindowManager? = null
    private var topOverlayView: View? = null
    private var overlayGlowAnimator: ValueAnimator? = null

    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val randomChaseHopRunnable = object : Runnable {
        override fun run() {
            if (!isRandomChaseActive || !isRinging || soundSilencedManually || pausedForCapture) return
            val fallback = randomChaseDefaultUri ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return
            playNextRandomChaseTrack(fallback)
        }
    }

    private val volumeContentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            super.onChange(selfChange, uri)
            if (!isRinging || mediaPlayer == null || soundSilencedManually || pausedForCapture) return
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
        pausedForCapture = false
        silenceAlarmSound()
        ensureVibrationRunning()
        if (activePriority == PriorityLevel.HIGH) {
            scheduleHighCritical7mVibrationCap()
        }
    }

    private fun pauseSoundForCapture() {
        if (!isRinging || soundSilencedManually) return
        pausedForCapture = true
        timeoutHandler.removeCallbacks(randomChaseHopRunnable)
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.pause()
                }
            }
        } catch (_: Exception) {
        }
        ensureVibrationRunning()
    }

    private fun resumeSoundAfterCapture(taskId: String?) {
        if (!isRinging || soundSilencedManually) {
            pausedForCapture = false
            return
        }
        pausedForCapture = false
        if (isRandomChaseActive) {
            val fallback = randomChaseDefaultUri ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (fallback != null) {
                playNextRandomChaseTrack(fallback)
                return
            }
        }
        val player = mediaPlayer
        if (player != null) {
            try {
                player.start()
                snapshotVolumes()
                return
            } catch (_: Exception) {
            }
        }
        val resolvedTask = (taskId ?: activeTaskId)?.let { TaskStorage.getTaskById(this, it) } ?: return
        startAlarmPlayback(resolvedTask)
    }

    private fun turnOffAlarmCompletely(taskId: String?) {
        isMediaCaptureActive = false
        pausedForCapture = false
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
        pausedForCapture = false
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

    private fun cancelActiveRingingNotification() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(ACTIVE_RINGING_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    private fun clearRingingState() {
        isRinging = false
        isMediaCaptureActive = false
        pausedForCapture = false
        isRandomChaseActive = false
        lastRandomChaseUri = null
        randomChaseDefaultUri = null
        currentRingingTaskId = null
        activeTaskId = null
        activeLeadLabel = null
        cancelActiveRingingNotification()
    }

    private data class OverlayThemeColors(
        val isLight: Boolean,
        val cardBg: Int,
        val elevatedBg: Int,
        val border: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val primary: Int,
        val secondary: Int,
        val onPrimary: Int,
        val danger: Int,
        val alarmAccent: Int,
        val reminderAccent: Int,
        val highAccent: Int,
        val criticalAccent: Int
    ) {
        fun accentFor(priority: PriorityLevel): Int = when (priority) {
            PriorityLevel.ALARM -> alarmAccent
            PriorityLevel.REMINDER -> reminderAccent
            PriorityLevel.HIGH -> highAccent
            PriorityLevel.CRITICAL -> criticalAccent
        }
    }

    private fun resolveOverlayTheme(themeMode: AppThemeMode): OverlayThemeColors {
        val modeName = themeMode.name.uppercase(Locale.ROOT)
        val isLight = modeName.contains("LIGHT")
        return if (isLight) {
            OverlayThemeColors(
                isLight = true,
                cardBg = Color.parseColor("#FFFFFF"),
                elevatedBg = Color.parseColor("#F8FAFC"),
                border = Color.parseColor("#CBD5E1"),
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#475569"),
                primary = Color.parseColor("#0284C7"),
                secondary = Color.parseColor("#2563EB"),
                onPrimary = Color.parseColor("#FFFFFF"),
                danger = Color.parseColor("#DC2626"),
                alarmAccent = Color.parseColor("#059669"),
                reminderAccent = Color.parseColor("#2563EB"),
                highAccent = Color.parseColor("#D97706"),
                criticalAccent = Color.parseColor("#DC2626")
            )
        } else {
            OverlayThemeColors(
                isLight = false,
                cardBg = Color.parseColor("#121B2C"),
                elevatedBg = Color.parseColor("#172236"),
                border = Color.parseColor("#26354C"),
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#94A3B8"),
                primary = Color.parseColor("#38BDF8"),
                secondary = Color.parseColor("#60A5FA"),
                onPrimary = Color.parseColor("#06131C"),
                danger = Color.parseColor("#F87171"),
                alarmAccent = Color.parseColor("#34D399"),
                reminderAccent = Color.parseColor("#60A5FA"),
                highAccent = Color.parseColor("#FBBF24"),
                criticalAccent = Color.parseColor("#F87171")
            )
        }
    }

    private fun openFullRingingPage(taskId: String) {
        AlarmLifecycleController.launchRingingPopup(this, taskId, activeLeadLabel)
    }

    private fun removeTopOverlayBanner() {
        overlayGlowAnimator?.cancel()
        overlayGlowAnimator = null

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

            val themeMode = ThemeStorage.loadThemeMode(this)
            val theme = resolveOverlayTheme(themeMode)
            val accentColor = theme.accentFor(task.priority)
            val nowClock = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())

            try {
                val auraDrawable = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        Color.argb(if (theme.isLight) 45 else 92, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        Color.argb(if (theme.isLight) 25 else 54, Color.red(theme.primary), Color.green(theme.primary), Color.blue(theme.primary)),
                        Color.argb(if (theme.isLight) 45 else 92, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                    )
                ).apply {
                    cornerRadius = dp(30).toFloat()
                }

                val surfaceTop = if (theme.isLight) {
                    Color.argb(248, Color.red(theme.cardBg), Color.green(theme.cardBg), Color.blue(theme.cardBg))
                } else {
                    Color.argb(252, Color.red(theme.elevatedBg), Color.green(theme.elevatedBg), Color.blue(theme.elevatedBg))
                }
                val surfaceBottom = Color.argb(252, Color.red(theme.cardBg), Color.green(theme.cardBg), Color.blue(theme.cardBg))

                val cardGradient = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(surfaceTop, surfaceBottom)
                ).apply {
                    cornerRadius = dp(25).toFloat()
                    setStroke(dp(1), Color.argb(175, Color.red(theme.border), Color.green(theme.border), Color.blue(theme.border)))
                }

                val topHighlight = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(
                        Color.argb(0, 255, 255, 255),
                        Color.argb(if (theme.isLight) 120 else 72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                        Color.argb(0, 255, 255, 255)
                    )
                ).apply {
                    cornerRadius = dp(24).toFloat()
                }

                val leftAccentRail = GradientDrawable().apply {
                    setColor(accentColor)
                    cornerRadius = dp(25).toFloat()
                }

                val cardDrawable = LayerDrawable(arrayOf(leftAccentRail, cardGradient, topHighlight)).apply {
                    setLayerInset(1, dp(5), 0, 0, 0)
                    setLayerInset(2, dp(18), dp(1), dp(18), dp(24))
                }

                val pillDrawable = GradientDrawable().apply {
                    setColor(Color.argb(36, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                    cornerRadius = dp(999).toFloat()
                    setStroke(dp(1), Color.argb(135, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                }

                val dotDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentColor)
                }

                val secondaryBtnDrawable = GradientDrawable().apply {
                    setColor(theme.elevatedBg)
                    cornerRadius = dp(13).toFloat()
                    setStroke(dp(1), theme.border)
                }

                val primaryActionDrawable = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(theme.primary, theme.secondary)
                ).apply {
                    cornerRadius = dp(13).toFloat()
                }

                val outerContainer = FrameLayout(this@AlarmService).apply {
                    setPadding(dp(12), dp(6), dp(12), dp(8))
                }

                val auraLayer = View(this@AlarmService).apply {
                    background = auraDrawable
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    ).apply {
                        setMargins(dp(2), dp(2), dp(2), 0)
                    }
                }

                val root = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardDrawable
                    setPadding(dp(18), dp(14), dp(16), dp(15))
                    elevation = dp(24).toFloat()
                    isClickable = true
                    isFocusable = true
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    )
                    setOnClickListener {
                        openFullRingingPage(task.id)
                    }
                }

                val headerRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }

                val badgeRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = pillDrawable
                    setPadding(dp(9), dp(4), dp(10), dp(4))
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                val statusDot = View(this@AlarmService).apply {
                    background = dotDrawable
                    layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                        rightMargin = dp(6)
                    }
                }

                val badgeTextStr = if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
                    "REMINDER • ${activeLeadLabel!!.uppercase()}"
                } else {
                    "${task.priority.label.uppercase()} • TATKSHANA"
                }

                val badgeText = TextView(this@AlarmService).apply {
                    text = badgeTextStr
                    setTextColor(accentColor)
                    textSize = 10f
                    setTypeface(typeface, Typeface.BOLD)
                    letterSpacing = 0.08f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

                badgeRow.addView(statusDot)
                badgeRow.addView(badgeText)

                val headerSpacer = View(this@AlarmService).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                }

                val clockText = TextView(this@AlarmService).apply {
                    text = nowClock
                    setTextColor(theme.textSecondary)
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(dp(8), 0, dp(6), 0)
                }

                val openCueText = TextView(this@AlarmService).apply {
                    text = "Open ›"
                    setTextColor(theme.primary)
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                headerRow.addView(badgeRow)
                headerRow.addView(headerSpacer)
                headerRow.addView(clockText)
                headerRow.addView(openCueText)

                val titleText = TextView(this@AlarmService).apply {
                    text = task.title
                    setTextColor(theme.textPrimary)
                    textSize = 19f
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(8), 0, dp(3))
                    setOnClickListener { openFullRingingPage(task.id) }
                }

                root.addView(headerRow)
                root.addView(titleText)

                val subtitleStr = when {
                    task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank() ->
                        "Upcoming event • ${activeLeadLabel}"
                    task.priority == PriorityLevel.CRITICAL ->
                        "Proof required to dismiss • Tap to open"
                    task.priority == PriorityLevel.HIGH ->
                        "Challenge required to dismiss"
                    else ->
                        task.audioFileName.takeIf { it.isNotBlank() } ?: "Tap card to open controls"
                }

                val subtitleText = TextView(this@AlarmService).apply {
                    text = subtitleStr
                    setTextColor(theme.textSecondary)
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, 0, 0, dp(11))
                    setOnClickListener { openFullRingingPage(task.id) }
                }
                root.addView(subtitleText)

                val buttonRow = LinearLayout(this@AlarmService).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }

                if (task.priority == PriorityLevel.REMINDER) {
                    val stopFutureBtn = Button(this@AlarmService).apply {
                        text = "Stop Future Reminders"
                        textSize = 11f
                        isAllCaps = false
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(theme.danger)
                        background = secondaryBtnDrawable
                        backgroundTintList = null
                        minimumHeight = 0
                        minHeight = 0
                        setPadding(dp(11), dp(8), dp(11), dp(8))
                        setOnClickListener {
                            turnOffFutureRemindersForEvent(task.id)
                        }
                    }
                    buttonRow.addView(stopFutureBtn)

                    val spacer = View(this@AlarmService).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(8), 1)
                    }
                    buttonRow.addView(spacer)

                    val dismissReminderBtn = Button(this@AlarmService).apply {
                        text = "Dismiss"
                        textSize = 12f
                        isAllCaps = false
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(theme.onPrimary)
                        background = primaryActionDrawable
                        backgroundTintList = null
                        minimumHeight = 0
                        minHeight = 0
                        setPadding(dp(15), dp(8), dp(15), dp(8))
                        setOnClickListener {
                            turnOffAlarmCompletely(task.id)
                        }
                    }
                    buttonRow.addView(dismissReminderBtn)
                } else {
                    if (task.priority != PriorityLevel.CRITICAL) {
                        val silentBtn = Button(this@AlarmService).apply {
                            text = if (task.priority == PriorityLevel.ALARM) "Turn Off" else "Silent"
                            textSize = 12f
                            isAllCaps = false
                            setTypeface(typeface, Typeface.BOLD)
                            setTextColor(theme.textPrimary)
                            background = secondaryBtnDrawable
                            backgroundTintList = null
                            minimumHeight = 0
                            minHeight = 0
                            setPadding(dp(15), dp(8), dp(15), dp(8))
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
                            layoutParams = LinearLayout.LayoutParams(dp(9), 1)
                        }
                        buttonRow.addView(spacer)
                    }

                    val snoozeBtn = Button(this@AlarmService).apply {
                        text = "Snooze ${task.snoozeMinutes}m"
                        textSize = 12f
                        isAllCaps = false
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(theme.onPrimary)
                        background = primaryActionDrawable
                        backgroundTintList = null
                        minimumHeight = 0
                        minHeight = 0
                        setPadding(dp(14), dp(8), dp(14), dp(8))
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
                }

                root.addView(buttonRow)

                outerContainer.addView(auraLayer)
                outerContainer.addView(root)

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
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = 0
                    y = dp(24)
                }

                if (isMediaCaptureActive || isRingingUiVisible || !isRinging) {
                    return@post
                }

                wm.addView(outerContainer, layoutParams)
                topOverlayView = outerContainer

                overlayGlowAnimator = ValueAnimator.ofFloat(0.45f, 1f).apply {
                    duration = 1100L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    addUpdateListener { animator ->
                        val alphaFactor = animator.animatedValue as Float
                        auraLayer.alpha = alphaFactor
                        statusDot.scaleX = 0.9f + (alphaFactor * 0.25f)
                        statusDot.scaleY = 0.9f + (alphaFactor * 0.25f)
                    }
                    start()
                }
            } catch (_: Exception) {
                topOverlayView = null
            }
        }
    }

    private fun buildActiveRingingNotification(task: ReminderTask): Notification {
        val fullScreenIntent = Intent(
            this,
            AlarmRingingActivity::class.java
        ).apply {
            putExtra("TASK_ID", task.id)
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
            task.id.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePageIntent = Intent(
            this,
            AlarmRingingActivity::class.java
        ).apply {
            putExtra("TASK_ID", task.id)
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
            task.id.hashCode() + 2,
            snoozePageIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopFutureIntent = Intent(
            this,
            AlarmService::class.java
        ).apply {
            action = "DISABLE_FUTURE_REMINDERS"
            putExtra("TASK_ID", task.id)
        }

        val stopFuturePendingIntent = PendingIntent.getService(
            this,
            task.id.hashCode() + 3,
            stopFutureIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silenceIntent = Intent(
            this,
            AlarmService::class.java
        ).apply {
            action = "SILENCE_FROM_POPUP"
            putExtra("TASK_ID", task.id)
        }

        val silencePendingIntent = PendingIntent.getService(
            this,
            task.id.hashCode() + 1,
            silenceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notifTitle = if (task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank()) {
            "Tatkshana • Reminder ($activeLeadLabel)"
        } else {
            "Tatkshana • ${task.priority.label} Ringing"
        }

        val notifText = when {
            task.priority == PriorityLevel.CRITICAL ->
                "${task.title} — Tap to open proof & dismiss"
            task.priority == PriorityLevel.HIGH ->
                "${task.title} — Tap to open challenge & dismiss"
            task.priority == PriorityLevel.REMINDER && !activeLeadLabel.isNullOrBlank() ->
                "${task.title} — Tap to open or dismiss"
            else ->
                "${task.title} — Tap to open ringing screen & dismiss"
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
                android.R.drawable.ic_menu_view,
                "Open Screen",
                fullScreenPendingIntent
            )
            .addAction(
                android.R.drawable.ic_lock_idle_alarm,
                "Snooze ${task.snoozeMinutes}m",
                snoozePagePendingIntent
            )

        if (task.priority == PriorityLevel.REMINDER) {
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Turn Off",
                silencePendingIntent
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop Future",
                stopFuturePendingIntent
            )
        } else if (task.priority == PriorityLevel.ALARM) {
            builder.addAction(
                android.R.drawable.ic_lock_silent_mode,
                "Turn Off",
                silencePendingIntent
            )
        } else if (task.priority == PriorityLevel.HIGH) {
            builder.addAction(
                android.R.drawable.ic_lock_silent_mode,
                "Silent & Open",
                silencePendingIntent
            )
        }

        return builder.build()
    }

    override fun onCreate() {
        super.onCreate()
        registerScreenOffReceiver()
        registerVolumeObserver()
        createReminderHistoryChannel()
        scheduleNextMorningReminderDigest()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        registerScreenOffReceiver()
        registerVolumeObserver()
        createReminderHistoryChannel()
        scheduleNextMorningReminderDigest()

        when (intent?.action) {
            ACTION_MORNING_REMINDER_DIGEST -> {
                postMorningReminderDigestNotification()
                scheduleNextMorningReminderDigest()
                if (!isRinging) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            "STOP_ALARM_ONLY" -> {
                isMediaCaptureActive = false
                pausedForCapture = false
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
                timeoutHandler.removeCallbacks(stopSoundAfter30sRunnable)
                removeTopOverlayBanner()
                pauseSoundForCapture()
                activeTaskId?.let { id ->
                    TaskStorage.getTaskById(this, id)?.let { task ->
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        manager?.notify(ACTIVE_RINGING_NOTIFICATION_ID, buildActiveRingingNotification(task))
                    }
                }
                return START_STICKY
            }

            "SHOW_POPUP_IF_NEEDED" -> {
                isMediaCaptureActive = false
                val targetTaskId = intent.getStringExtra("TASK_ID") ?: activeTaskId
                resumeSoundAfterCapture(targetTaskId)
                if (isRinging && !targetTaskId.isNullOrBlank()) {
                    TaskStorage.getTaskById(this, targetTaskId)?.let { task ->
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        manager?.notify(ACTIVE_RINGING_NOTIFICATION_ID, buildActiveRingingNotification(task))
                        if (!isRingingUiVisible) {
                            showTopOverlayBanner(task)
                        }
                    }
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
        pausedForCapture = false
        currentRingingTaskId = taskId
        activeTaskId = taskId
        activePriority = task.priority
        activeLeadLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL)

        if (task.priority == PriorityLevel.REMINDER) {
            postReminderHistoryNotification(task, activeLeadLabel)
        }

        createNotificationChannel()
        val notification = buildActiveRingingNotification(task)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ACTIVE_RINGING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(ACTIVE_RINGING_NOTIFICATION_ID, notification)
        }

        startAlarmPlayback(task)

        if (!isRingingUiVisible && !isMediaCaptureActive && Settings.canDrawOverlays(this)) {
            showTopOverlayBanner(task)
        }

        return START_STICKY
    }

    private fun postReminderHistoryNotification(task: ReminderTask, leadLabel: String?) {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val nowFormatted = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val detailText = buildString {
                if (!leadLabel.isNullOrBlank()) append("$leadLabel • ")
                append("Rang at $nowFormatted")
                if (task.audioFileName.isNotBlank()) append(" • ${task.audioFileName}")
            }

            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                (task.id + nowFormatted).hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(this, REMINDER_HISTORY_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Reminder: ${task.title}")
                .setContentText(detailText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(detailText))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val notifId = (System.currentTimeMillis() % 900_000L).toInt() + 2000
            manager.notify(notifId, notification)
        } catch (_: Exception) {
        }
    }

    private fun scheduleNextMorningReminderDigest() {
        try {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (!after(now)) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }

            val intent = Intent(this, AlarmService::class.java).apply {
                action = ACTION_MORNING_REMINDER_DIGEST
            }
            val pendingIntent = PendingIntent.getService(
                this,
                MORNING_DIGEST_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                target.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        } catch (_: Exception) {
        }
    }

    private fun postMorningReminderDigestNotification() {
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val allTasks = TaskStorage.loadTasks(this)
            val activeReminders = allTasks.filter { task ->
                task.priority == PriorityLevel.REMINDER && !task.futureRemindersDisabled
            }

            if (activeReminders.isEmpty()) return

            val summaryLines = activeReminders.take(8).joinToString("\n") { task ->
                "• ${task.title}"
            }

            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                MORNING_DIGEST_REQUEST_CODE + 1,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(this, REMINDER_HISTORY_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Today's Reminders (${activeReminders.size})")
                .setContentText(activeReminders.joinToString(", ") { it.title })
                .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLines))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            manager.notify(MORNING_DIGEST_NOTIFICATION_ID, notification)
        } catch (_: Exception) {
        }
    }

    private fun clearTimers() {
        timeoutHandler.removeCallbacks(stopSoundAfter30sRunnable)
        timeoutHandler.removeCallbacks(autoExpireAlarmOrReminderAfter1mRunnable)
        timeoutHandler.removeCallbacks(autoExpireCriticalAfter5mRunnable)
        timeoutHandler.removeCallbacks(stopHighCriticalVibrationAfter7mRunnable)
        timeoutHandler.removeCallbacks(randomChaseHopRunnable)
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

    private fun buildRandomChasePool(defaultUri: Uri): List<Uri> {
        val bundled = BundledRingtones.getAvailableRingtones(this)
            .mapNotNull { BundledRingtones.resolveUri(this, it.rawResName) }
            .distinct()
        return if (bundled.isNotEmpty()) bundled else listOf(defaultUri)
    }

    private fun pickRandomChaseUri(pool: List<Uri>): Uri {
        if (pool.size <= 1) return pool.first()
        val candidates = pool.filter { it != lastRandomChaseUri }
        return (if (candidates.isNotEmpty()) candidates else pool).random()
    }

    private fun scheduleRandomChaseHop() {
        timeoutHandler.removeCallbacks(randomChaseHopRunnable)
        if (!isRandomChaseActive || !isRinging || soundSilencedManually || pausedForCapture) return
        val hopDelayMillis = Random.nextLong(
            RANDOM_CHASE_MIN_HOP_MILLIS,
            RANDOM_CHASE_MAX_HOP_MILLIS + 1L
        )
        timeoutHandler.postDelayed(randomChaseHopRunnable, hopDelayMillis)
    }

    private fun playNextRandomChaseTrack(defaultUri: Uri) {
        if (!isRinging || soundSilencedManually || pausedForCapture) return
        randomChaseDefaultUri = defaultUri
        val pool = buildRandomChasePool(defaultUri)
        val nextUri = pickRandomChaseUri(pool)
        lastRandomChaseUri = nextUri

        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(buildAlarmAudioAttributes())
                setDataSource(this@AlarmService, nextUri)
                isLooping = false
                setOnCompletionListener {
                    if (isRandomChaseActive && isRinging && !soundSilencedManually && !pausedForCapture) {
                        playNextRandomChaseTrack(defaultUri)
                    }
                }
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

        if (pool.size > 1) {
            scheduleRandomChaseHop()
        }
    }

    private fun startAlarmPlayback(task: ReminderTask) {
        stopAlarmPlayback()

        activePriority = task.priority
        activeTaskId = task.id
        soundSilencedManually = false
        pausedForCapture = false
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

        isRandomChaseActive = task.ringtoneSource.equals(RINGTONE_SOURCE_RANDOM_CHASE, ignoreCase = true)

        if (isRandomChaseActive) {
            playNextRandomChaseTrack(defaultUri)
        } else {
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
        timeoutHandler.removeCallbacks(randomChaseHopRunnable)
        isRandomChaseActive = false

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

    private fun createReminderHistoryChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                REMINDER_HISTORY_CHANNEL_ID,
                "Tatkshana Reminder Log",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Saved reminder details and 9:00 AM daily digest"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        unregisterVolumeObserver()
        unregisterScreenOffReceiver()
        isRingingUiVisible = false
        isMediaCaptureActive = false
        pausedForCapture = false
        removeTopOverlayBanner()
        clearRingingState()
        stopAlarmPlayback()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTIVE_RINGING_NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "tatkshana_alarm_channel_v2"
        const val REMINDER_HISTORY_CHANNEL_ID = "tatkshana_reminder_history_channel_v1"
        const val ACTION_MORNING_REMINDER_DIGEST = "com.roopesh.tatkshana.ACTION_MORNING_REMINDER_DIGEST"
        private const val MORNING_DIGEST_REQUEST_CODE = 4101
        private const val MORNING_DIGEST_NOTIFICATION_ID = 4102
        private const val RANDOM_CHASE_MIN_HOP_MILLIS = 5_000L
        private const val RANDOM_CHASE_MAX_HOP_MILLIS = 10_000L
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
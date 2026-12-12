package com.roopesh.tatkshana.battery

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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class BatteryMonitorService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var isReceiverRegistered = false

    private val handler = Handler(Looper.getMainLooper())

    private val stopAlertAfter20sRunnable = Runnable {
        Log.d(TAG, "20s alert timer finished -> stopping alert playback & overlay")
        stopAlertPlaybackAndOverlay()
        BatteryAlertActivity.closeAlertScreen()
        updatePersistentMonitorNotification()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                evaluateBatteryIntent(intent)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        createChannels()
        registerBatteryReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand action=$action")

        when (action) {
            ACTION_STOP_MONITOR -> {
                BatteryMonitorStorage.setEnabled(this, false)
                stopAlertPlaybackAndOverlay()
                BatteryAlertActivity.closeAlertScreen()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_SKIP_FOR_NOW -> {
                val (livePct, _) = BatteryMonitorStorage.readCurrentBatteryStatus(this)
                val skipPct = if (isAlertActive) currentAlertBatteryPct else livePct
                BatteryMonitorStorage.markSkippedForNow(this, skipPct)
                stopAlertPlaybackAndOverlay()
                BatteryAlertActivity.closeAlertScreen()
                updatePersistentMonitorNotification()
                return START_STICKY
            }

            ACTION_DISMISS_CURRENT_ALERT -> {
                stopAlertPlaybackAndOverlay()
                BatteryAlertActivity.closeAlertScreen()
                updatePersistentMonitorNotification()
                return START_STICKY
            }

            ACTION_TEST_ALERT -> {
                val cfg = BatteryMonitorStorage.loadConfig(this)
                val (livePct, _) = BatteryMonitorStorage.readCurrentBatteryStatus(this)
                startAsForeground(buildMonitorNotification(cfg))
                registerBatteryReceiver()
                triggerBatteryAlert(batteryPct = livePct, minPercent = cfg.minPercent)
                return START_STICKY
            }
        }

        val config = BatteryMonitorStorage.loadConfig(this)
        if (!config.enabled) {
            Log.d(TAG, "Battery monitor disabled -> stopping service")
            stopAlertPlaybackAndOverlay()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground(buildMonitorNotification(config))
        registerBatteryReceiver()

        val sticky = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) {
            evaluateBatteryIntent(sticky)
        }

        return START_STICKY
    }

    private fun registerBatteryReceiver() {
        if (isReceiverRegistered) return
        try {
            ContextCompat.registerReceiver(
                this,
                batteryReceiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED
            )
            isReceiverRegistered = true
            Log.d(TAG, "Registered ACTION_BATTERY_CHANGED receiver")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register battery receiver", e)
        }
    }

    private fun unregisterBatteryReceiver() {
        if (!isReceiverRegistered) return
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        isReceiverRegistered = false
    }

    private fun evaluateBatteryIntent(intent: Intent) {
        val config = BatteryMonitorStorage.loadConfig(this)
        if (!config.enabled) {
            stopAlertPlaybackAndOverlay()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (rawLevel < 0 || scale <= 0) return

        val batteryPct = ((rawLevel * 100f) / scale).toInt().coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL ||
                plugged != 0

        Log.d(
            TAG,
            "Battery event: pct=$batteryPct%, charging=$isCharging, min=${config.minPercent}%, " +
                    "lastAlerted=${config.lastAlertedLevel}, skippedAt=${config.skippedAtLevel}"
        )

        if (isCharging) {
            if (isAlertActive) {
                stopAlertPlaybackAndOverlay()
                BatteryAlertActivity.closeAlertScreen()
                updatePersistentMonitorNotification()
            }
            if (batteryPct > config.minPercent) {
                BatteryMonitorStorage.resetCycleState(this)
            }
            return
        }

        if (batteryPct > config.minPercent) {
            BatteryMonitorStorage.resetCycleState(this)
            return
        }

        if (config.skippedAtLevel >= 0) {
            if (batteryPct >= config.skippedAtLevel) {
                return
            }
            BatteryMonitorStorage.clearSkipForLevel(this)
        }

        val latestConfig = BatteryMonitorStorage.loadConfig(this)
        val shouldAlert = if (latestConfig.lastAlertedLevel < 0) {
            batteryPct <= latestConfig.minPercent
        } else {
            batteryPct <= (latestConfig.lastAlertedLevel - 5)
        }

        if (shouldAlert) {
            BatteryMonitorStorage.recordAlertedLevel(this, batteryPct)
            triggerBatteryAlert(batteryPct, latestConfig.minPercent)
        }
    }

    private fun triggerBatteryAlert(batteryPct: Int, minPercent: Int) {
        Log.d(TAG, "Triggering battery alert: pct=$batteryPct%, min=$minPercent%")
        stopAlertPlaybackAndOverlay()

        isAlertActive = true
        currentAlertBatteryPct = batteryPct
        currentAlertMinPct = minPercent

        startAsForeground(buildAlertNotification(batteryPct, minPercent))
        startAlertAudioAndVibration()

        handler.removeCallbacks(stopAlertAfter20sRunnable)
        handler.postDelayed(stopAlertAfter20sRunnable, TWENTY_SECONDS_MILLIS)

        if (Settings.canDrawOverlays(this)) {
            showTopOverlayBanner(batteryPct, minPercent)
        } else {
            Log.d(TAG, "Overlay permission not granted; launching BatteryAlertActivity")
        }

        try {
            val fullIntent = Intent(this, BatteryAlertActivity::class.java).apply {
                putExtra(EXTRA_BATTERY_PCT, batteryPct)
                putExtra(EXTRA_MIN_PCT, minPercent)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            startActivity(fullIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch BatteryAlertActivity", e)
        }
    }

    private fun startAlertAudioAndVibration() {
        val alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@BatteryMonitorService, alertUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start alert audio", e)
        }

        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 600, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopAlertPlaybackAndOverlay() {
        handler.removeCallbacks(stopAlertAfter20sRunnable)
        isAlertActive = false

        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        removeTopOverlayBanner()
    }

    private fun showTopOverlayBanner(batteryPct: Int, minPercent: Int) {
        handler.post {
            removeTopOverlayBanner()
            if (!isAlertActive || !Settings.canDrawOverlays(this)) return@post

            val wm = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            windowManager = wm

            val density = resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()
            val accentColor = Color.parseColor("#FBBF24")

            try {
                val cardSurface = GradientDrawable().apply {
                    setColor(Color.parseColor("#111827"))
                    cornerRadius = dp(20).toFloat()
                    setStroke(dp(1), Color.parseColor("#334155"))
                }
                val accentBar = GradientDrawable().apply {
                    setColor(accentColor)
                    cornerRadius = dp(20).toFloat()
                }
                val cardBg = LayerDrawable(arrayOf(accentBar, cardSurface)).apply {
                    setLayerInset(1, dp(5), 0, 0, 0)
                }

                val skipBtnBg = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E293B"))
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), Color.parseColor("#475569"))
                }
                val stopBtnBg = GradientDrawable().apply {
                    setColor(Color.parseColor("#EF4444"))
                    cornerRadius = dp(12).toFloat()
                }

                val root = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = cardBg
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    elevation = dp(18).toFloat()
                }

                val badge = TextView(this).apply {
                    text = "LOW BATTERY MONITOR • 20s ALERT"
                    setTextColor(accentColor)
                    textSize = 10f
                    setTypeface(typeface, Typeface.BOLD)
                    letterSpacing = 0.08f
                }

                val title = TextView(this).apply {
                    text = "Battery at $batteryPct% (Limit: $minPercent%)"
                    setTextColor(Color.parseColor("#F8FAFC"))
                    textSize = 17f
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(0, dp(4), 0, dp(2))
                }

                val subtitle = TextView(this).apply {
                    text = "Plug in charger or choose an action below."
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 12f
                    setPadding(0, 0, 0, dp(10))
                }

                val buttonRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }

                val skipBtn = Button(this).apply {
                    text = "Skip for Now"
                    textSize = 11f
                    isAllCaps = false
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E2E8F0"))
                    background = skipBtnBg
                    backgroundTintList = null
                    minimumHeight = 0
                    minHeight = 0
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setOnClickListener {
                        startService(
                            Intent(this@BatteryMonitorService, BatteryMonitorService::class.java).apply {
                                action = ACTION_SKIP_FOR_NOW
                            }
                        )
                    }
                }

                val spacer = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(8), 1)
                }

                val stopBtn = Button(this).apply {
                    text = "Stop Battery Monitor"
                    textSize = 11f
                    isAllCaps = false
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    background = stopBtnBg
                    backgroundTintList = null
                    minimumHeight = 0
                    minHeight = 0
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setOnClickListener {
                        startService(
                            Intent(this@BatteryMonitorService, BatteryMonitorService::class.java).apply {
                                action = ACTION_STOP_MONITOR
                            }
                        )
                    }
                }

                buttonRow.addView(skipBtn)
                buttonRow.addView(spacer)
                buttonRow.addView(stopBtn)

                root.addView(badge)
                root.addView(title)
                root.addView(subtitle)
                root.addView(buttonRow)

                val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(28)
                }

                wm.addView(root, params)
                overlayView = root
            } catch (e: Exception) {
                Log.e(TAG, "Failed to show overlay banner", e)
                overlayView = null
            }
        }
    }

    private fun removeTopOverlayBanner() {
        val view = overlayView
        overlayView = null
        if (view == null) return

        val removeTask = {
            try {
                view.visibility = View.GONE
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
                try {
                    windowManager?.removeView(view)
                } catch (_: Exception) {
                }
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            removeTask()
        } else {
            handler.post { removeTask() }
        }
    }

    private fun updatePersistentMonitorNotification() {
        val config = BatteryMonitorStorage.loadConfig(this)
        if (!config.enabled) return
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, buildMonitorNotification(config))
        } catch (_: Exception) {
        }
    }

    private fun startAsForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            Log.d(TAG, "startForeground succeeded")
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed, falling back to notify", e)
            try {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildMonitorNotification(config: BatteryMonitorConfig): Notification {
        val stopIntent = PendingIntent.getService(
            this,
            201,
            Intent(this, BatteryMonitorService::class.java).apply { action = ACTION_STOP_MONITOR },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, MONITOR_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setContentTitle("Tatkshana Battery Monitor Active")
            .setContentText("Alerts at ${config.minPercent}% and every 5% drop when unplugged")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Monitor", stopIntent)
            .build()
    }

    private fun buildAlertNotification(batteryPct: Int, minPercent: Int): Notification {
        val fullIntent = PendingIntent.getActivity(
            this,
            202,
            Intent(this, BatteryAlertActivity::class.java).apply {
                putExtra(EXTRA_BATTERY_PCT, batteryPct)
                putExtra(EXTRA_MIN_PCT, minPercent)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = PendingIntent.getService(
            this,
            203,
            Intent(this, BatteryMonitorService::class.java).apply { action = ACTION_SKIP_FOR_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            204,
            Intent(this, BatteryMonitorService::class.java).apply { action = ACTION_STOP_MONITOR },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
            .setContentTitle("Low Battery Alert • $batteryPct%")
            .setContentText("Battery dropped to $batteryPct% (Limit: $minPercent%)")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullIntent, true)
            .setContentIntent(fullIntent)
            .addAction(android.R.drawable.ic_media_next, "Skip for Now", skipIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Battery Monitor", stopIntent)
            .build()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val monitorChannel = NotificationChannel(
                MONITOR_CHANNEL_ID,
                "Tatkshana Battery Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background battery percentage monitoring"
                setSound(null, null)
            }

            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Tatkshana Low Battery Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "20-second low battery reminder pop-ups"
                setSound(null, null)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            manager.createNotificationChannel(monitorChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        unregisterBatteryReceiver()
        stopAlertPlaybackAndOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "BatteryMonitor"

        const val MONITOR_CHANNEL_ID = "tatkshana_battery_monitor_channel"
        const val ALERT_CHANNEL_ID = "tatkshana_battery_alert_channel"
        const val NOTIFICATION_ID = 2001

        const val ACTION_START_MONITOR = "com.roopesh.tatkshana.battery.ACTION_START_BATTERY_MONITOR"
        const val ACTION_STOP_MONITOR = "com.roopesh.tatkshana.battery.ACTION_STOP_BATTERY_MONITOR"
        const val ACTION_SKIP_FOR_NOW = "com.roopesh.tatkshana.battery.ACTION_SKIP_BATTERY_ALERT"
        const val ACTION_DISMISS_CURRENT_ALERT = "com.roopesh.tatkshana.battery.ACTION_DISMISS_BATTERY_ALERT"
        const val ACTION_TEST_ALERT = "com.roopesh.tatkshana.battery.ACTION_TEST_BATTERY_ALERT"

        const val EXTRA_BATTERY_PCT = "EXTRA_BATTERY_PCT"
        const val EXTRA_MIN_PCT = "EXTRA_MIN_PCT"

        private const val TWENTY_SECONDS_MILLIS = 20_000L

        @Volatile
        var isAlertActive: Boolean = false
            private set

        @Volatile
        var currentAlertBatteryPct: Int = 15
            private set

        @Volatile
        var currentAlertMinPct: Int = 15
            private set

        fun syncServiceState(context: Context) {
            val cfg = BatteryMonitorStorage.loadConfig(context)
            val serviceIntent = Intent(context, BatteryMonitorService::class.java)
            if (cfg.enabled) {
                serviceIntent.action = ACTION_START_MONITOR
                try {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start foreground service", e)
                    try {
                        context.startService(serviceIntent)
                    } catch (_: Exception) {
                    }
                }
            } else {
                context.stopService(serviceIntent)
            }
        }

        fun triggerTestAlert(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java).apply {
                action = ACTION_TEST_ALERT
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                try {
                    context.startService(intent)
                } catch (_: Exception) {
                }
            }
        }
    }
}
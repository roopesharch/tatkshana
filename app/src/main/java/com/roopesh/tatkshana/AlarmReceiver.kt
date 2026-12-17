package com.roopesh.tatkshana

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra("TASK_ID") ?: return
        val isNotificationOnly = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_NOTIFICATION_ONLY, false)
        val leadLabel = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL).orEmpty()

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Tatkshana::AlarmWakeLock"
        )
        wakeLock.acquire(15_000L)

        if (isNotificationOnly) {
            postAdvanceNotification(context, taskId, leadLabel)
            return
        }

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            putExtra("TASK_ID", taskId)
            putExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, false))
            putExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL, leadLabel)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    private fun postAdvanceNotification(context: Context, taskId: String, leadLabel: String) {
        val task = TaskStorage.getTaskById(context, taskId) ?: return
        if (!task.isEnabled || task.futureRemindersDisabled) return

        val channelId = "tatkshana_calendar_notices"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Calendar Event Notifications",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            taskId.hashCode() + 901,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (leadLabel.isNotBlank()) {
            "$leadLabel: ${task.title}"
        } else {
            task.title
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(task.title)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        nm.notify(taskId.hashCode() + 901, notification)
    }
}
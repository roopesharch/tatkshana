package com.roopesh.tatkshana.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.roopesh.tatkshana.AlarmReceiver
import com.roopesh.tatkshana.AlarmScheduler
import com.roopesh.tatkshana.PriorityLevel
import com.roopesh.tatkshana.ReminderTask
import com.roopesh.tatkshana.ScheduleType
import com.roopesh.tatkshana.calendar.SyncedCalendarEvent
import java.util.Calendar
import java.util.UUID

enum class ReminderLeadOption(
    val id: String,
    val title: String,
    val shortSummary: String
) {
    MORNING_9AM_30M_5M(
        id = "MORNING_9AM_30M_5M",
        title = "Morning 9 AM, then 30 mins before event and 5 mins before event",
        shortSummary = "9 AM + 30m & 5m before"
    ),
    ONE_HOUR_AND_5M(
        id = "ONE_HOUR_AND_5M",
        title = "1 hour before event and 5 mins before event",
        shortSummary = "1h & 5m before"
    ),
    TWENTY_FOUR_HOURS_BEFORE(
        id = "TWENTY_FOUR_HOURS_BEFORE",
        title = "24 hours before event",
        shortSummary = "24h before"
    ),
    ONE_WEEK_BEFORE(
        id = "ONE_WEEK_BEFORE",
        title = "1 week before event",
        shortSummary = "1 week before"
    ),
    ALL_OF_IT(
        id = "ALL_OF_IT",
        title = "All of it (Morning 9 AM, 1 week, 24h, 1h, 30m & 5m before)",
        shortSummary = "All reminder intervals"
    ),
    MEETING_AUTO_SCHEDULE(
        id = "MEETING_AUTO_SCHEDULE",
        title = "Meeting: Notify 24h before, remind 12h, 1h & 5m before",
        shortSummary = "24h notif + 12h, 1h & 5m before"
    ),
    EVENT_AUTO_SCHEDULE(
        id = "EVENT_AUTO_SCHEDULE",
        title = "Event: Notify 12h before, remind 1h & 5m before",
        shortSummary = "12h notif + 1h & 5m before"
    );

    companion object {
        fun fromId(raw: String?): ReminderLeadOption {
            return entries.firstOrNull { it.id == raw } ?: MORNING_9AM_30M_5M
        }
    }
}

data class ScheduledReminderTrigger(
    val slotIndex: Int,
    val triggerMillis: Long,
    val label: String,
    val notificationOnly: Boolean = false
)

object ReminderScheduleEngine {

    private const val FIVE_MINUTES_MILLIS = 5L * 60L * 1000L
    private const val THIRTY_MINUTES_MILLIS = 30L * 60L * 1000L
    private const val ONE_HOUR_MILLIS = 60L * 60L * 1000L
    private const val TWELVE_HOURS_MILLIS = 12L * 60L * 60L * 1000L
    private const val TWENTY_FOUR_HOURS_MILLIS = 24L * 60L * 60L * 1000L
    private const val ONE_WEEK_MILLIS = 7L * 24L * 60L * 60L * 1000L

    private const val MAX_SLOTS = 8

    fun defaultLeadOptionForEvent(event: SyncedCalendarEvent): ReminderLeadOption {
        return if (event.isMeetingItem) {
            ReminderLeadOption.MEETING_AUTO_SCHEDULE
        } else {
            ReminderLeadOption.EVENT_AUTO_SCHEDULE
        }
    }

    fun defaultLeadOptionForEvent(eventStartMillis: Long): ReminderLeadOption {
        val cal = Calendar.getInstance().apply {
            timeInMillis = eventStartMillis
        }
        val hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
        return if (hourOfDay in 0..8) {
            ReminderLeadOption.ONE_HOUR_AND_5M
        } else {
            ReminderLeadOption.MORNING_9AM_30M_5M
        }
    }

    fun buildReminderFromCalendarEvent(
        event: SyncedCalendarEvent,
        existingTasks: List<ReminderTask>
    ): ReminderTask {
        val leadOption = defaultLeadOptionForEvent(event)
        val existingMatch = existingTasks.firstOrNull { task ->
            task.priority == PriorityLevel.REMINDER &&
                    task.scheduleType == ScheduleType.ONE_TIME &&
                    task.title.equals(event.title, ignoreCase = true) &&
                    task.triggerTimeMillis == event.startMillis
        }

        val combinedNotes = buildList {
            if (event.itemKind.label.isNotBlank()) add("Type: ${event.itemKind.label}")
            if (event.meetingHint.isNotBlank()) add("Platform: ${event.meetingHint}")
            if (event.location.isNotBlank()) add("Location/Link: ${event.location}")
            if (event.description.isNotBlank()) add(event.description)
        }.joinToString("\n")

        return ReminderTask(
            id = existingMatch?.id ?: UUID.randomUUID().toString(),
            title = event.title.ifBlank { "Calendar Event" },
            notes = if (combinedNotes.isNotBlank()) combinedNotes else (existingMatch?.notes ?: ""),
            priority = PriorityLevel.REMINDER,
            scheduleType = ScheduleType.ONE_TIME,
            reminderLeadOptionId = leadOption.id,
            triggerTimeMillis = event.startMillis,
            ringtoneSource = existingMatch?.ringtoneSource ?: "BUNDLED",
            bundledResName = existingMatch?.bundledResName ?: "tatkshana_default",
            audioUri = existingMatch?.audioUri,
            audioFileName = existingMatch?.audioFileName ?: "Tatkshana Default Ringtone",
            snoozeMinutes = existingMatch?.snoozeMinutes ?: 5,
            todos = existingMatch?.todos ?: emptyList(),
            isEnabled = true,
            lastGrade = existingMatch?.lastGrade,
            futureRemindersDisabled = false
        )
    }

    fun computeTriggerSchedule(
        option: ReminderLeadOption,
        eventMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduledReminderTrigger> {
        // Never compute future reminder triggers for events that are already in the past
        if (eventMillis <= nowMillis) {
            return emptyList()
        }

        val rawCandidates = mutableListOf<ScheduledReminderTrigger>()

        fun addMorningNineAmBeforeEvent() {
            val morningCal = Calendar.getInstance().apply {
                timeInMillis = eventMillis
                set(Calendar.HOUR_OF_DAY, 9)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis >= eventMillis) {
                    add(Calendar.DAY_OF_YEAR, -1)
                }
            }
            rawCandidates.add(
                ScheduledReminderTrigger(
                    slotIndex = 0,
                    triggerMillis = morningCal.timeInMillis,
                    label = "Morning 9 AM",
                    notificationOnly = false
                )
            )
        }

        when (option) {
            ReminderLeadOption.MEETING_AUTO_SCHEDULE -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - TWENTY_FOUR_HOURS_MILLIS,
                        label = "24 hours before (Notification)",
                        notificationOnly = true
                    )
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - TWELVE_HOURS_MILLIS,
                        label = "12 hours before",
                        notificationOnly = false
                    )
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - ONE_HOUR_MILLIS,
                        label = "1 hour before",
                        notificationOnly = false
                    )
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - FIVE_MINUTES_MILLIS,
                        label = "5 mins before",
                        notificationOnly = false
                    )
                )
            }

            ReminderLeadOption.EVENT_AUTO_SCHEDULE -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - TWELVE_HOURS_MILLIS,
                        label = "12 hours before (Notification)",
                        notificationOnly = true
                    )
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - ONE_HOUR_MILLIS,
                        label = "1 hour before",
                        notificationOnly = false
                    )
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(
                        slotIndex = 0,
                        triggerMillis = eventMillis - FIVE_MINUTES_MILLIS,
                        label = "5 mins before",
                        notificationOnly = false
                    )
                )
            }

            ReminderLeadOption.MORNING_9AM_30M_5M -> {
                addMorningNineAmBeforeEvent()
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - THIRTY_MINUTES_MILLIS, "30 mins before", false)
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - FIVE_MINUTES_MILLIS, "5 mins before", false)
                )
            }

            ReminderLeadOption.ONE_HOUR_AND_5M -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - ONE_HOUR_MILLIS, "1 hour before", false)
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - FIVE_MINUTES_MILLIS, "5 mins before", false)
                )
            }

            ReminderLeadOption.TWENTY_FOUR_HOURS_BEFORE -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - TWENTY_FOUR_HOURS_MILLIS, "24 hours before", false)
                )
            }

            ReminderLeadOption.ONE_WEEK_BEFORE -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - ONE_WEEK_MILLIS, "1 week before", false)
                )
            }

            ReminderLeadOption.ALL_OF_IT -> {
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - ONE_WEEK_MILLIS, "1 week before", false)
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - TWENTY_FOUR_HOURS_MILLIS, "24 hours before", false)
                )
                addMorningNineAmBeforeEvent()
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - ONE_HOUR_MILLIS, "1 hour before", false)
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - THIRTY_MINUTES_MILLIS, "30 mins before", false)
                )
                rawCandidates.add(
                    ScheduledReminderTrigger(0, eventMillis - FIVE_MINUTES_MILLIS, "5 mins before", false)
                )
            }
        }

        val uniqueSorted = rawCandidates
            .filter { it.triggerMillis > nowMillis && it.triggerMillis <= eventMillis }
            .distinctBy { it.triggerMillis }
            .sortedBy { it.triggerMillis }

        return uniqueSorted.mapIndexed { idx, item ->
            item.copy(slotIndex = idx + 1)
        }
    }

    fun cancelAllReminderTriggers(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (slot in 1..MAX_SLOTS) {
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("TASK_ID", taskId)
                putExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, true)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                slotRequestCode(taskId, slot),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    fun scheduleReminderTriggers(
        context: Context,
        task: ReminderTask,
        eventMillis: Long,
        scheduleExact: (AlarmManager, Long, PendingIntent) -> Unit
    ) {
        cancelAllReminderTriggers(context, task.id)

        val now = System.currentTimeMillis()
        if (!task.isEnabled || task.futureRemindersDisabled || eventMillis <= now) {
            return
        }

        val option = ReminderLeadOption.fromId(task.reminderLeadOptionId)
        val triggers = computeTriggerSchedule(
            option = option,
            eventMillis = eventMillis,
            nowMillis = now
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        triggers.forEach { item ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("TASK_ID", task.id)
                putExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, true)
                putExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL, item.label)
                putExtra(AlarmScheduler.EXTRA_IS_NOTIFICATION_ONLY, item.notificationOnly)
            }
            val pi = PendingIntent.getBroadcast(
                context,
                slotRequestCode(task.id, item.slotIndex),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleExact(alarmManager, item.triggerMillis, pi)
        }

        if (triggers.isEmpty() && eventMillis > now) {
            val fallbackIntent = Intent(context, AlarmReceiver::class.java).apply {
                putExtra("TASK_ID", task.id)
                putExtra(AlarmScheduler.EXTRA_IS_REMINDER_LEAD, false)
                putExtra(AlarmScheduler.EXTRA_IS_NOTIFICATION_ONLY, false)
            }
            val fallbackPi = PendingIntent.getBroadcast(
                context,
                task.id.hashCode(),
                fallbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleExact(alarmManager, eventMillis, fallbackPi)
        }
    }

    private fun slotRequestCode(taskId: String, slot: Int): Int {
        return taskId.hashCode() * 37 + slot
    }
}
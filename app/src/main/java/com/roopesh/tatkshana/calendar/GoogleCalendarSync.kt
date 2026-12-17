package com.roopesh.tatkshana.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.roopesh.tatkshana.AlarmLifecycleController
import com.roopesh.tatkshana.AlarmScheduler
import com.roopesh.tatkshana.PriorityLevel
import com.roopesh.tatkshana.ScheduleType
import com.roopesh.tatkshana.TaskStorage
import com.roopesh.tatkshana.reminder.ReminderScheduleEngine
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

enum class CalendarSyncMode(val label: String) {
    ALL_ACCOUNTS("All Accounts"),
    CUSTOM_ACCOUNTS("Selected Accounts")
}

enum class SyncedItemKind(val label: String) {
    MEETING("Meeting"),
    CALL("Call"),
    EVENT("Event")
}

data class DeviceCalendarAccount(
    val calendarId: Long,
    val accountName: String,
    val accountType: String,
    val displayName: String,
    val color: Int,
    val syncEventsEnabled: Boolean = true,
    val visible: Boolean = true
) {
    val uniqueKey: String
        get() = "$calendarId|$accountName"
}

data class SyncedCalendarEvent(
    val id: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val accountName: String,
    val calendarName: String,
    val location: String = "",
    val description: String = "",
    val meetingHint: String = "",
    val itemKind: SyncedItemKind = SyncedItemKind.EVENT
) {
    val isMeetingItem: Boolean
        get() = itemKind == SyncedItemKind.MEETING || meetingHint.isNotBlank()

    val isBirthdayItem: Boolean
        get() {
            val combined = "$title $calendarName $description".lowercase()
            return combined.contains("birthday") ||
                    combined.contains("bday") ||
                    combined.contains("b-day")
        }
}

data class CalendarSyncConfig(
    val syncEnabled: Boolean = false,
    val syncMode: CalendarSyncMode = CalendarSyncMode.ALL_ACCOUNTS,
    val selectedAccountKeys: Set<String> = emptySet(),
    val ignoredEventIds: Set<String> = emptySet(),
    val optedInEventIds: Set<String> = emptySet(),
    val lastSyncedMillis: Long = 0L
)

object GoogleCalendarSync {
    private const val TAG = "TatkshanaCalSync"
    private const val PREFS_NAME = "tatkshana_gcal_sync_prefs"
    private const val KEY_SYNC_ENABLED = "sync_enabled"
    private const val KEY_SYNC_MODE = "sync_mode"
    private const val KEY_SELECTED_KEYS = "selected_account_keys"
    private const val KEY_IGNORED_EVENT_IDS = "ignored_event_ids"
    private const val KEY_OPTED_IN_EVENT_IDS = "opted_in_event_ids"
    private const val KEY_LAST_SYNCED = "last_synced_millis"
    private const val KEY_CACHED_EVENTS = "cached_events_json"

    fun hasCalendarPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun loadConfig(context: Context): CalendarSyncConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(KEY_SYNC_ENABLED, false)
        val modeName = prefs.getString(KEY_SYNC_MODE, CalendarSyncMode.ALL_ACCOUNTS.name)
            ?: CalendarSyncMode.ALL_ACCOUNTS.name
        val mode = try {
            CalendarSyncMode.valueOf(modeName)
        } catch (_: Exception) {
            CalendarSyncMode.ALL_ACCOUNTS
        }
        val selected = prefs.getStringSet(KEY_SELECTED_KEYS, emptySet())?.toSet() ?: emptySet()
        val ignored = prefs.getStringSet(KEY_IGNORED_EVENT_IDS, emptySet())?.toSet() ?: emptySet()
        val optedIn = prefs.getStringSet(KEY_OPTED_IN_EVENT_IDS, emptySet())?.toSet() ?: emptySet()
        val lastSynced = prefs.getLong(KEY_LAST_SYNCED, 0L)
        return CalendarSyncConfig(
            syncEnabled = enabled,
            syncMode = mode,
            selectedAccountKeys = selected,
            ignoredEventIds = ignored,
            optedInEventIds = optedIn,
            lastSyncedMillis = lastSynced
        )
    }

    fun saveConfig(context: Context, config: CalendarSyncConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_SYNC_ENABLED, config.syncEnabled)
            .putString(KEY_SYNC_MODE, config.syncMode.name)
            .putStringSet(KEY_SELECTED_KEYS, config.selectedAccountKeys)
            .putStringSet(KEY_IGNORED_EVENT_IDS, config.ignoredEventIds)
            .putStringSet(KEY_OPTED_IN_EVENT_IDS, config.optedInEventIds)
            .putLong(KEY_LAST_SYNCED, config.lastSyncedMillis)
            .apply()
    }

    private fun notifyTasksUpdated(context: Context) {
        context.sendBroadcast(
            Intent(AlarmLifecycleController.ACTION_TASKS_UPDATED).setPackage(context.packageName)
        )
    }

    /**
     * Non-meeting events (birthdays, trains, flights, general events) default to OFF
     * unless the user explicitly toggles the reminder ON.
     */
    fun isEventReminderEnabled(
        context: Context,
        event: SyncedCalendarEvent,
        config: CalendarSyncConfig = loadConfig(context)
    ): Boolean {
        if (event.id in config.ignoredEventIds) return false
        if (event.id in config.optedInEventIds) return true
        return event.isMeetingItem
    }

    fun isEventReminderIgnored(context: Context, eventId: String): Boolean {
        val cfg = loadConfig(context)
        val ev = loadCachedEvents(context).firstOrNull { it.id == eventId }
        return if (ev != null) {
            !isEventReminderEnabled(context, ev, cfg)
        } else {
            eventId in cfg.ignoredEventIds || eventId !in cfg.optedInEventIds
        }
    }

    fun setEventReminderActive(
        context: Context,
        eventId: String,
        enabled: Boolean,
        event: SyncedCalendarEvent? = null
    ): CalendarSyncConfig {
        val current = loadConfig(context)
        val nextIgnored = if (enabled) {
            current.ignoredEventIds - eventId
        } else {
            current.ignoredEventIds + eventId
        }
        val nextOptedIn = if (enabled) {
            current.optedInEventIds + eventId
        } else {
            current.optedInEventIds - eventId
        }
        val updated = current.copy(
            ignoredEventIds = nextIgnored,
            optedInEventIds = nextOptedIn
        )
        saveConfig(context, updated)

        val targetEvent = event ?: loadCachedEvents(context).firstOrNull { it.id == eventId }
        if (!enabled) {
            val existingTasks = TaskStorage.loadTasks(context)
            val matching = if (targetEvent != null) {
                existingTasks.filter { task ->
                    task.priority == PriorityLevel.REMINDER &&
                            task.scheduleType == ScheduleType.ONE_TIME &&
                            task.title.equals(targetEvent.title, ignoreCase = true) &&
                            task.triggerTimeMillis == targetEvent.startMillis
                }
            } else {
                emptyList()
            }
            if (matching.isNotEmpty()) {
                val removeIds = matching.map { it.id }.toSet()
                matching.forEach { AlarmScheduler.cancelTask(context, it.id) }
                TaskStorage.saveTasks(context, existingTasks.filterNot { it.id in removeIds })
                notifyTasksUpdated(context)
            }
        } else if (targetEvent != null && targetEvent.startMillis > System.currentTimeMillis()) {
            createAndScheduleReminderTask(context, targetEvent)
        }

        return updated
    }

    fun setEventReminderIgnored(
        context: Context,
        eventId: String,
        ignored: Boolean,
        event: SyncedCalendarEvent? = null
    ): CalendarSyncConfig {
        return setEventReminderActive(
            context = context,
            eventId = eventId,
            enabled = !ignored,
            event = event
        )
    }

    fun createAndScheduleReminderTask(context: Context, event: SyncedCalendarEvent) {
        if (event.startMillis <= System.currentTimeMillis()) return
        val existingTasks = TaskStorage.loadTasks(context)
        val builtTask = ReminderScheduleEngine.buildReminderFromCalendarEvent(
            event = event,
            existingTasks = existingTasks
        )
        val exists = existingTasks.any { it.id == builtTask.id }
        val updatedList = if (exists) {
            existingTasks.map { if (it.id == builtTask.id) builtTask else it }
        } else {
            listOf(builtTask) + existingTasks
        }
        TaskStorage.saveTasks(context, updatedList)
        AlarmScheduler.scheduleTask(context, builtTask)
        notifyTasksUpdated(context)
    }

    /**
     * Auto-schedules reminders ONLY for meetings (or events already toggled ON by the user).
     * Birthdays, trains, and non-meeting events are never auto-scheduled.
     */
    fun autoScheduleEventsIfEligible(context: Context, events: List<SyncedCalendarEvent>) {
        if (events.isEmpty()) return
        val now = System.currentTimeMillis()
        val cfg = loadConfig(context)
        val existingTasks = TaskStorage.loadTasks(context).toMutableList()
        var changed = false

        events.forEach { ev ->
            if (ev.startMillis <= now) return@forEach
            val shouldAutoSchedule = if (ev.isMeetingItem) {
                ev.id !in cfg.ignoredEventIds
            } else {
                ev.id in cfg.optedInEventIds && ev.id !in cfg.ignoredEventIds
            }
            if (!shouldAutoSchedule) return@forEach

            val builtTask = ReminderScheduleEngine.buildReminderFromCalendarEvent(
                event = ev,
                existingTasks = existingTasks
            )
            val alreadyPresent = existingTasks.any {
                it.id == builtTask.id || (
                        it.priority == PriorityLevel.REMINDER &&
                                it.scheduleType == ScheduleType.ONE_TIME &&
                                it.title.equals(builtTask.title, ignoreCase = true) &&
                                it.triggerTimeMillis == builtTask.triggerTimeMillis
                        )
            }
            if (!alreadyPresent) {
                existingTasks.add(0, builtTask)
                AlarmScheduler.scheduleTask(context, builtTask)
                changed = true
            }
        }

        if (changed) {
            TaskStorage.saveTasks(context, existingTasks)
            notifyTasksUpdated(context)
        }
    }

    fun loadCachedEvents(context: Context): List<SyncedCalendarEvent> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CACHED_EVENTS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val kindName = obj.optString("itemKind", SyncedItemKind.EVENT.name)
                    val kind = try {
                        SyncedItemKind.valueOf(kindName)
                    } catch (_: Exception) {
                        SyncedItemKind.EVENT
                    }
                    add(
                        SyncedCalendarEvent(
                            id = obj.optString("id", ""),
                            title = obj.optString("title", "Calendar Event"),
                            startMillis = obj.optLong("startMillis", 0L),
                            endMillis = obj.optLong("endMillis", 0L),
                            allDay = obj.optBoolean("allDay", false),
                            accountName = obj.optString("accountName", ""),
                            calendarName = obj.optString("calendarName", ""),
                            location = obj.optString("location", ""),
                            description = obj.optString("description", ""),
                            meetingHint = obj.optString("meetingHint", ""),
                            itemKind = kind
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCachedEvents(context: Context, events: List<SyncedCalendarEvent>) {
        val array = JSONArray()
        events.forEach { ev ->
            array.put(
                JSONObject().apply {
                    put("id", ev.id)
                    put("title", ev.title)
                    put("startMillis", ev.startMillis)
                    put("endMillis", ev.endMillis)
                    put("allDay", ev.allDay)
                    put("accountName", ev.accountName)
                    put("calendarName", ev.calendarName)
                    put("location", ev.location)
                    put("description", ev.description)
                    put("meetingHint", ev.meetingHint)
                    put("itemKind", ev.itemKind.name)
                }
            )
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CACHED_EVENTS, array.toString()).apply()
    }

    fun clearCachedEvents(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_CACHED_EVENTS).apply()
    }

    fun getDeviceAccounts(context: Context): List<DeviceCalendarAccount> {
        if (!hasCalendarPermission(context)) return emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.SYNC_EVENTS,
            CalendarContract.Calendars.VISIBLE
        )

        val result = mutableListOf<DeviceCalendarAccount>()
        try {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                null,
                null,
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
                val accNameIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
                val accTypeIdx = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
                val dispNameIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
                val colorIdx = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_COLOR)
                val syncIdx = cursor.getColumnIndex(CalendarContract.Calendars.SYNC_EVENTS)
                val visIdx = cursor.getColumnIndex(CalendarContract.Calendars.VISIBLE)

                while (cursor.moveToNext()) {
                    val calId = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val accName = if (accNameIdx >= 0) cursor.getString(accNameIdx).orEmpty() else ""
                    val accType = if (accTypeIdx >= 0) cursor.getString(accTypeIdx).orEmpty() else ""
                    val dispName = if (dispNameIdx >= 0) cursor.getString(dispNameIdx).orEmpty() else accName
                    val color = if (colorIdx >= 0 && !cursor.isNull(colorIdx)) {
                        cursor.getInt(colorIdx)
                    } else {
                        0xFF38BDF8.toInt()
                    }
                    val syncEnabled = if (syncIdx >= 0 && !cursor.isNull(syncIdx)) {
                        cursor.getInt(syncIdx) != 0
                    } else {
                        true
                    }
                    val visible = if (visIdx >= 0 && !cursor.isNull(visIdx)) {
                        cursor.getInt(visIdx) != 0
                    } else {
                        true
                    }

                    if (calId >= 0L) {
                        Log.d(
                            TAG,
                            "Cal id=$calId acc=$accName disp=$dispName syncEvents=$syncEnabled visible=$visible"
                        )
                        result.add(
                            DeviceCalendarAccount(
                                calendarId = calId,
                                accountName = accName.ifBlank { dispName },
                                accountType = accType,
                                displayName = dispName.ifBlank { accName },
                                color = color,
                                syncEventsEnabled = syncEnabled,
                                visible = visible
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query device calendars", e)
        }
        return result
    }

    private fun detectMeetingPlatform(text: String): String {
        val lower = text.lowercase()
        return when {
            lower.contains("meet.google.com") || lower.contains("google meet") -> "Google Meet"
            lower.contains("zoom.us") || lower.contains("zoom meeting") || lower.contains("zoom") -> "Zoom"
            lower.contains("teams.microsoft.com") || lower.contains("microsoft teams") || lower.contains("teams") -> "Teams"
            lower.contains("webex") -> "Webex"
            lower.contains("whereby") -> "Whereby"
            else -> ""
        }
    }

    private fun detectItemKind(
        title: String,
        location: String,
        description: String,
        meetingHint: String
    ): SyncedItemKind {
        if (meetingHint.isNotBlank()) return SyncedItemKind.MEETING
        val combined = "$title $location $description".lowercase()

        val nonMeetingKeywords = listOf(
            "birthday", "bday", "b-day", "anniversary",
            "train", "flight", "pnr", "station", "airport", "bus", "cab", "uber", "ola"
        )
        if (nonMeetingKeywords.any { combined.contains(it) }) {
            return SyncedItemKind.EVENT
        }

        val callKeywords = listOf(
            "call", "phone", "dial", "tel:", "sip:", "conference call",
            "1:1 call", "one-on-one call", "voice call", "audio call"
        )
        if (callKeywords.any { combined.contains(it) }) {
            return SyncedItemKind.CALL
        }

        val meetingKeywords = listOf(
            "meeting", "sync", "standup", "stand-up", "huddle", "interview",
            "demo", "catchup", "catch-up", "1:1", "one-on-one", "review",
            "https://", "http://"
        )
        if (meetingKeywords.any { combined.contains(it) }) {
            return SyncedItemKind.MEETING
        }

        return SyncedItemKind.EVENT
    }

    private fun parseDurationMillis(duration: String?): Long {
        if (duration.isNullOrBlank()) return 3_600_000L
        return try {
            var total = 0L
            val numBuf = StringBuilder()
            for (ch in duration) {
                if (ch.isDigit()) {
                    numBuf.append(ch)
                } else if (numBuf.isNotEmpty()) {
                    val value = numBuf.toString().toLong()
                    numBuf.clear()
                    when (ch) {
                        'W' -> total += value * 7L * 86_400_000L
                        'D' -> total += value * 86_400_000L
                        'H' -> total += value * 3_600_000L
                        'M' -> total += value * 60_000L
                        'S' -> total += value * 1_000L
                    }
                }
            }
            if (total > 0L) total else 3_600_000L
        } catch (_: Exception) {
            3_600_000L
        }
    }

    private fun normalizeStartMillis(rawStart: Long, allDay: Boolean): Long {
        if (!allDay || rawStart <= 0L) return rawStart
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = rawStart
        }
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun syncEventsNow(
        context: Context,
        config: CalendarSyncConfig = loadConfig(context)
    ): List<SyncedCalendarEvent> {
        if (!config.syncEnabled || !hasCalendarPermission(context)) {
            return emptyList()
        }

        val now = System.currentTimeMillis()
        val windowStart = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -90)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val windowEnd = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.YEAR, 5)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val accounts = getDeviceAccounts(context)
        val accountMap = accounts.associateBy { it.calendarId }

        val allowedCalendarIds: Set<Long>? = when (config.syncMode) {
            CalendarSyncMode.ALL_ACCOUNTS -> null
            CalendarSyncMode.CUSTOM_ACCOUNTS -> {
                if (config.selectedAccountKeys.isEmpty()) {
                    emptySet()
                } else {
                    val selectedAccounts = accounts.filter { it.uniqueKey in config.selectedAccountKeys }
                    val selectedEmails = selectedAccounts.map { it.accountName.lowercase() }.toSet()
                    accounts.filter {
                        it.uniqueKey in config.selectedAccountKeys ||
                                (selectedEmails.isNotEmpty() && it.accountName.lowercase() in selectedEmails)
                    }.map { it.calendarId }.toSet()
                }
            }
        }

        if (allowedCalendarIds != null && allowedCalendarIds.isEmpty()) {
            saveCachedEvents(context, emptyList())
            saveConfig(context, config.copy(lastSyncedMillis = System.currentTimeMillis()))
            return emptyList()
        }

        val collected = linkedMapOf<String, SyncedCalendarEvent>()

        val instancesUri = ContentUris.appendId(
            CalendarContract.Instances.CONTENT_URI.buildUpon(),
            windowStart
        ).appendPath(windowEnd.toString()).build()

        val instanceProjection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.STATUS
        )

        try {
            context.contentResolver.query(
                instancesUri,
                instanceProjection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val evIdIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
                val calIdIdx = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
                val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
                val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
                val locIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_LOCATION)
                val descIdx = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
                val statusIdx = cursor.getColumnIndex(CalendarContract.Instances.STATUS)

                while (cursor.moveToNext()) {
                    val calId = if (calIdIdx >= 0) cursor.getLong(calIdIdx) else -1L
                    if (allowedCalendarIds != null && calId !in allowedCalendarIds) {
                        continue
                    }

                    val status = if (statusIdx >= 0 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else 0
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue

                    val evId = if (evIdIdx >= 0) cursor.getLong(evIdIdx).toString() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    val allDay = if (allDayIdx >= 0) cursor.getInt(allDayIdx) != 0 else false
                    val rawStart = if (beginIdx >= 0) cursor.getLong(beginIdx) else 0L
                    val startMillis = normalizeStartMillis(rawStart, allDay)
                    val rawEnd = if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx) else startMillis
                    val normalizedEnd = if (allDay) normalizeStartMillis(rawEnd, true) else rawEnd
                    val endMillis = if (normalizedEnd >= startMillis) normalizedEnd else startMillis
                    val location = if (locIdx >= 0) cursor.getString(locIdx).orEmpty().trim() else ""
                    val description = if (descIdx >= 0) cursor.getString(descIdx).orEmpty().trim() else ""

                    val calInfo = accountMap[calId]
                    val accName = calInfo?.accountName.orEmpty()
                    val calName = calInfo?.displayName.orEmpty()

                    val meetingHint = detectMeetingPlatform("$title $location $description")
                    val kind = detectItemKind(title, location, description, meetingHint)
                    val uniqueId = "gcal_${calId}_${evId}_$startMillis"

                    collected[uniqueId] = SyncedCalendarEvent(
                        id = uniqueId,
                        title = title.ifBlank { "Untitled Event" },
                        startMillis = startMillis,
                        endMillis = endMillis,
                        allDay = allDay,
                        accountName = accName.ifBlank { calName },
                        calendarName = calName.ifBlank { accName },
                        location = location,
                        description = description,
                        meetingHint = meetingHint,
                        itemKind = kind
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Instances query error", e)
        }

        val eventProjection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.DURATION,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DELETED,
            CalendarContract.Events.STATUS
        )

        try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                eventProjection,
                null,
                null,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
                val calIdIdx = cursor.getColumnIndex(CalendarContract.Events.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val endIdx = cursor.getColumnIndex(CalendarContract.Events.DTEND)
                val durIdx = cursor.getColumnIndex(CalendarContract.Events.DURATION)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
                val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                val descIdx = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
                val delIdx = cursor.getColumnIndex(CalendarContract.Events.DELETED)
                val statusIdx = cursor.getColumnIndex(CalendarContract.Events.STATUS)

                while (cursor.moveToNext()) {
                    val calId = if (calIdIdx >= 0) cursor.getLong(calIdIdx) else -1L
                    if (allowedCalendarIds != null && calId !in allowedCalendarIds) {
                        continue
                    }

                    val deleted = if (delIdx >= 0 && !cursor.isNull(delIdx)) cursor.getInt(delIdx) != 0 else false
                    if (deleted) continue

                    val status = if (statusIdx >= 0 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else 0
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue

                    val evId = if (idIdx >= 0) cursor.getLong(idIdx).toString() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    val allDay = if (allDayIdx >= 0) cursor.getInt(allDayIdx) != 0 else false
                    val rawStart = if (startIdx >= 0) cursor.getLong(startIdx) else 0L
                    val startMillis = normalizeStartMillis(rawStart, allDay)
                    if (startMillis !in windowStart..windowEnd) continue

                    val rawEnd = if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx) else 0L
                    val durationStr = if (durIdx >= 0) cursor.getString(durIdx) else null
                    val endMillis = when {
                        rawEnd >= rawStart && rawEnd > 0L -> normalizeStartMillis(rawEnd, allDay)
                        !durationStr.isNullOrBlank() -> startMillis + parseDurationMillis(durationStr)
                        else -> startMillis
                    }
                    val location = if (locIdx >= 0) cursor.getString(locIdx).orEmpty().trim() else ""
                    val description = if (descIdx >= 0) cursor.getString(descIdx).orEmpty().trim() else ""

                    val calInfo = accountMap[calId]
                    val accName = calInfo?.accountName.orEmpty()
                    val calName = calInfo?.displayName.orEmpty()

                    val meetingHint = detectMeetingPlatform("$title $location $description")
                    val kind = detectItemKind(title, location, description, meetingHint)
                    val uniqueId = "gcal_${calId}_${evId}_$startMillis"

                    if (!collected.containsKey(uniqueId)) {
                        collected[uniqueId] = SyncedCalendarEvent(
                            id = uniqueId,
                            title = title.ifBlank { "Untitled Event" },
                            startMillis = startMillis,
                            endMillis = endMillis,
                            allDay = allDay,
                            accountName = accName.ifBlank { calName },
                            calendarName = calName.ifBlank { accName },
                            location = location,
                            description = description,
                            meetingHint = meetingHint,
                            itemKind = kind
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Events query error", e)
        }

        val sorted = collected.values.sortedBy { it.startMillis }
        saveCachedEvents(context, sorted)
        saveConfig(context, config.copy(lastSyncedMillis = System.currentTimeMillis()))

        autoScheduleEventsIfEligible(context, sorted)

        return sorted
    }
}
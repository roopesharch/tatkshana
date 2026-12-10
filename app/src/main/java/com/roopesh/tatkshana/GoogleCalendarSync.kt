package com.roopesh.tatkshana

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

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
    val color: Int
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
)

data class CalendarSyncConfig(
    val syncEnabled: Boolean = false,
    val syncMode: CalendarSyncMode = CalendarSyncMode.ALL_ACCOUNTS,
    val selectedAccountKeys: Set<String> = emptySet(),
    val lastSyncedMillis: Long = 0L
)

object GoogleCalendarSync {
    private const val PREFS_NAME = "tatkshana_gcal_sync_prefs"
    private const val KEY_SYNC_ENABLED = "sync_enabled"
    private const val KEY_SYNC_MODE = "sync_mode"
    private const val KEY_SELECTED_KEYS = "selected_account_keys"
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
        val lastSynced = prefs.getLong(KEY_LAST_SYNCED, 0L)
        return CalendarSyncConfig(
            syncEnabled = enabled,
            syncMode = mode,
            selectedAccountKeys = selected,
            lastSyncedMillis = lastSynced
        )
    }

    fun saveConfig(context: Context, config: CalendarSyncConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_SYNC_ENABLED, config.syncEnabled)
            .putString(KEY_SYNC_MODE, config.syncMode.name)
            .putStringSet(KEY_SELECTED_KEYS, config.selectedAccountKeys)
            .putLong(KEY_LAST_SYNCED, config.lastSyncedMillis)
            .apply()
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
            CalendarContract.Calendars.CALENDAR_COLOR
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

                    if (calId >= 0L) {
                        result.add(
                            DeviceCalendarAccount(
                                calendarId = calId,
                                accountName = accName.ifBlank { dispName },
                                accountType = accType,
                                displayName = dispName.ifBlank { accName },
                                color = color
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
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
            add(Calendar.DAY_OF_YEAR, 365)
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
                    accounts
                        .filter { it.uniqueKey in config.selectedAccountKeys }
                        .map { it.calendarId }
                        .toSet()
                }
            }
        }

        if (allowedCalendarIds != null && allowedCalendarIds.isEmpty()) {
            saveCachedEvents(context, emptyList())
            saveConfig(context, config.copy(lastSyncedMillis = System.currentTimeMillis()))
            return emptyList()
        }

        val collected = linkedMapOf<String, SyncedCalendarEvent>()

        // 1. Query CalendarContract.Instances so recurring meetings/calls/events are expanded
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
            CalendarContract.Instances.DESCRIPTION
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

                while (cursor.moveToNext()) {
                    val calId = if (calIdIdx >= 0) cursor.getLong(calIdIdx) else -1L
                    if (allowedCalendarIds != null && calId !in allowedCalendarIds) {
                        continue
                    }

                    val evId = if (evIdIdx >= 0) cursor.getLong(evIdIdx).toString() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    val startMillis = if (beginIdx >= 0) cursor.getLong(beginIdx) else 0L
                    val rawEnd = if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx) else startMillis
                    val endMillis = if (rawEnd >= startMillis) rawEnd else startMillis
                    val allDay = if (allDayIdx >= 0) cursor.getInt(allDayIdx) != 0 else false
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
        } catch (_: Exception) {
        }

        // 2. Also query CalendarContract.Events directly as a safeguard for any non-expanded events
        val eventProjection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION
        )

        val eventSelection = "${CalendarContract.Events.DTSTART} <= ? AND (IFNULL(${CalendarContract.Events.DTEND}, ${CalendarContract.Events.DTSTART}) >= ?)"
        val eventArgs = arrayOf(windowEnd.toString(), windowStart.toString())

        try {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                eventProjection,
                eventSelection,
                eventArgs,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CalendarContract.Events._ID)
                val calIdIdx = cursor.getColumnIndex(CalendarContract.Events.CALENDAR_ID)
                val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val endIdx = cursor.getColumnIndex(CalendarContract.Events.DTEND)
                val allDayIdx = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
                val locIdx = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                val descIdx = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)

                while (cursor.moveToNext()) {
                    val calId = if (calIdIdx >= 0) cursor.getLong(calIdIdx) else -1L
                    if (allowedCalendarIds != null && calId !in allowedCalendarIds) {
                        continue
                    }

                    val evId = if (idIdx >= 0) cursor.getLong(idIdx).toString() else ""
                    val title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().trim() else ""
                    val startMillis = if (startIdx >= 0) cursor.getLong(startIdx) else 0L
                    val rawEnd = if (endIdx >= 0 && !cursor.isNull(endIdx)) cursor.getLong(endIdx) else startMillis
                    val endMillis = if (rawEnd >= startMillis) rawEnd else startMillis
                    val allDay = if (allDayIdx >= 0) cursor.getInt(allDayIdx) != 0 else false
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
        } catch (_: Exception) {
        }

        val sorted = collected.values.sortedBy { it.startMillis }
        saveCachedEvents(context, sorted)
        saveConfig(context, config.copy(lastSyncedMillis = System.currentTimeMillis()))
        return sorted
    }
}
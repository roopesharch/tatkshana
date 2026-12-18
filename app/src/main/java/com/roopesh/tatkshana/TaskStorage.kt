package com.roopesh.tatkshana

import android.content.Context
import com.roopesh.tatkshana.reminder.ReminderLeadOption
import org.json.JSONArray
import org.json.JSONObject

object TaskStorage {
    private const val PREFS_NAME = "tatkshana_prefs"
    private const val KEY_TASKS = "saved_tasks_json"
    private const val KEY_INACTIVE_TIMESTAMPS = "inactive_since_millis_json"
    private const val SIX_MONTHS_MILLIS = 183L * 24L * 60L * 60L * 1000L

    private fun parsePriority(raw: String?): PriorityLevel {
        return when (raw?.uppercase()) {
            "ALARM", "NORMAL", "MEDIUM" -> PriorityLevel.ALARM
            "REMINDER" -> PriorityLevel.REMINDER
            "HIGH" -> PriorityLevel.HIGH
            "CRITICAL" -> PriorityLevel.CRITICAL
            else -> PriorityLevel.ALARM
        }
    }

    private fun loadInactiveMap(context: Context): MutableMap<String, Long> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_INACTIVE_TIMESTAMPS, null) ?: return mutableMapOf()
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L)
            }
            map
        } catch (_: Exception) {
            mutableMapOf()
        }
    }

    private fun saveInactiveMap(context: Context, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_INACTIVE_TIMESTAMPS, obj.toString()).apply()
    }

    fun loadTasks(context: Context): List<ReminderTask> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        val now = System.currentTimeMillis()
        val inactiveMap = loadInactiveMap(context)
        var inactiveMapChanged = false
        var tasksPruned = false

        return try {
            val array = JSONArray(raw)
            val list = mutableListOf<ReminderTask>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val taskId = obj.getString("id")
                val isEnabled = obj.optBoolean("isEnabled", true)

                if (!isEnabled) {
                    val existingInactiveSince = inactiveMap[taskId]
                    val inactiveSince = if (existingInactiveSince != null && existingInactiveSince > 0L) {
                        existingInactiveSince
                    } else {
                        inactiveMap[taskId] = now
                        inactiveMapChanged = true
                        now
                    }
                    if (now - inactiveSince >= SIX_MONTHS_MILLIS) {
                        inactiveMap.remove(taskId)
                        inactiveMapChanged = true
                        tasksPruned = true
                        HighAlertChallengeStorage.removeForTask(context, taskId)
                        CriticalProofModeStorage.removeForTask(context, taskId)
                        continue
                    }
                } else if (inactiveMap.containsKey(taskId)) {
                    inactiveMap.remove(taskId)
                    inactiveMapChanged = true
                }

                val todosArray = obj.optJSONArray("todos") ?: JSONArray()
                val todos = mutableListOf<TodoItem>()
                for (j in 0 until todosArray.length()) {
                    val tObj = todosArray.getJSONObject(j)
                    todos.add(
                        TodoItem(
                            id = tObj.getString("id"),
                            text = tObj.getString("text"),
                            isDone = tObj.optBoolean("isDone", false)
                        )
                    )
                }

                val daysArray = obj.optJSONArray("recurringDays") ?: JSONArray()
                val days = mutableListOf<String>()
                for (k in 0 until daysArray.length()) {
                    days.add(daysArray.getString(k))
                }

                val parsedPriority = parsePriority(obj.optString("priority", "ALARM"))
                val triggerMillis = obj.optLong("triggerTimeMillis", now + 60_000L)
                val leadOptionId = if (obj.has("reminderLeadOptionId") && !obj.isNull("reminderLeadOptionId")) {
                    ReminderLeadOption.fromId(obj.optString("reminderLeadOptionId")).id
                } else {
                    ReminderLeadOption.MORNING_9AM_30M_5M.id
                }

                list.add(
                    ReminderTask(
                        id = taskId,
                        title = obj.getString("title"),
                        notes = obj.optString("notes", ""),
                        priority = parsedPriority,
                        scheduleType = ScheduleType.valueOf(obj.optString("scheduleType", "ONE_TIME")),
                        reminderLeadOptionId = leadOptionId,
                        triggerTimeMillis = triggerMillis,
                        dateText = obj.optString("dateText", ""),
                        timeText = obj.optString("timeText", ""),
                        intervalHours = obj.optInt("intervalHours", 1),
                        durationDays = obj.optInt("durationDays", 30),
                        endDateMillis = obj.optLong("endDateMillis", now + 30L * 86_400_000L),
                        activeStartHour = obj.optInt("activeStartHour", 8),
                        activeEndHour = obj.optInt("activeEndHour", 22),
                        recurringDays = days,
                        hourOfDay = obj.optInt("hourOfDay", 9),
                        minuteOfHour = obj.optInt("minuteOfHour", 0),
                        ringtoneSource = obj.optString("ringtoneSource", "BUNDLED"),
                        bundledResName = obj.optString("bundledResName", "tatkshana_default"),
                        audioUri = if (obj.isNull("audioUri")) null else obj.optString("audioUri", null),
                        audioFileName = obj.optString("audioFileName", "Tatkshana Default Ringtone"),
                        snoozeMinutes = obj.optInt("snoozeMinutes", 5),
                        todos = todos,
                        isEnabled = isEnabled,
                        lastGrade = if (obj.isNull("lastGrade")) null else obj.optString("lastGrade", null),
                        futureRemindersDisabled = obj.optBoolean("futureRemindersDisabled", false)
                    )
                )
            }

            if (inactiveMapChanged) {
                saveInactiveMap(context, inactiveMap)
            }
            if (tasksPruned) {
                saveTasksInternal(context, list)
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveTasksInternal(context: Context, tasks: List<ReminderTask>) {
        val array = JSONArray()
        for (task in tasks) {
            val obj = JSONObject().apply {
                put("id", task.id)
                put("title", task.title)
                put("notes", task.notes)
                put("priority", task.priority.name)
                put("scheduleType", task.scheduleType.name)
                put("reminderLeadOptionId", task.reminderLeadOptionId)
                put("triggerTimeMillis", task.triggerTimeMillis)
                put("dateText", task.dateText)
                put("timeText", task.timeText)
                put("intervalHours", task.intervalHours)
                put("durationDays", task.durationDays)
                put("endDateMillis", task.endDateMillis)
                put("activeStartHour", task.activeStartHour)
                put("activeEndHour", task.activeEndHour)
                put("hourOfDay", task.hourOfDay)
                put("minuteOfHour", task.minuteOfHour)
                put("ringtoneSource", task.ringtoneSource)
                put("bundledResName", task.bundledResName)
                put("audioUri", task.audioUri ?: JSONObject.NULL)
                put("audioFileName", task.audioFileName)
                put("snoozeMinutes", task.snoozeMinutes)
                put("isEnabled", task.isEnabled)
                put("lastGrade", task.lastGrade ?: JSONObject.NULL)
                put("futureRemindersDisabled", task.futureRemindersDisabled)

                val daysArray = JSONArray()
                task.recurringDays.forEach { daysArray.put(it) }
                put("recurringDays", daysArray)

                val todosArray = JSONArray()
                task.todos.forEach { todo ->
                    todosArray.put(
                        JSONObject().apply {
                            put("id", todo.id)
                            put("text", todo.text)
                            put("isDone", todo.isDone)
                        }
                    )
                }
                put("todos", todosArray)
            }
            array.put(obj)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TASKS, array.toString()).apply()
    }

    fun saveTasks(context: Context, tasks: List<ReminderTask>) {
        val now = System.currentTimeMillis()
        val activeIds = tasks.map { it.id }.toSet()
        val inactiveMap = loadInactiveMap(context)

        val iterator = inactiveMap.keys.iterator()
        while (iterator.hasNext()) {
            val id = iterator.next()
            if (id !in activeIds) {
                iterator.remove()
            }
        }

        tasks.forEach { task ->
            if (!task.isEnabled) {
                if (inactiveMap[task.id] == null || (inactiveMap[task.id] ?: 0L) <= 0L) {
                    inactiveMap[task.id] = now
                }
            } else {
                inactiveMap.remove(task.id)
            }
        }

        HighAlertChallengeStorage.retainTaskIds(context, activeIds)
        CriticalProofModeStorage.retainTaskIds(context, activeIds)
        saveInactiveMap(context, inactiveMap)
        saveTasksInternal(context, tasks)
    }

    fun getTaskById(context: Context, id: String): ReminderTask? {
        return loadTasks(context).firstOrNull { it.id == id }
    }

    fun updateTask(context: Context, updated: ReminderTask) {
        val current = loadTasks(context).toMutableList()
        val idx = current.indexOfFirst { it.id == updated.id }
        if (idx != -1) {
            current[idx] = updated
            saveTasks(context, current)
        }
    }

    fun disableFutureReminders(context: Context, taskId: String): ReminderTask? {
        val current = getTaskById(context, taskId) ?: return null
        val updated = current.copy(futureRemindersDisabled = true)
        updateTask(context, updated)
        AlarmScheduler.cancelFutureReminderLeadAlarms(context, taskId)
        return updated
    }
}

package com.roopesh.tatkshana.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.roopesh.tatkshana.PriorityLevel
import com.roopesh.tatkshana.ReminderTask
import com.roopesh.tatkshana.ScheduleType
import com.roopesh.tatkshana.TatkshanaBrandBadge
import com.roopesh.tatkshana.reminder.ReminderScheduleEngine
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class MonthDaySlot(
    val dayOfMonth: Int?,
    val dayKey: Long?
)

private enum class CalendarEventFilter(val label: String) {
    ALL("All"),
    REMINDERS("Reminders"),
    MEETINGS_CALLS("Meetings & Calls"),
    EVENTS("Events")
}

private sealed interface CalendarDayItem {
    val id: String
    val accentColor: Color
    val title: String
    val timeText: String
    val subtitleText: String

    data class ReminderItem(
        val task: ReminderTask,
        override val accentColor: Color,
        override val timeText: String
    ) : CalendarDayItem {
        override val id: String = "task_${task.id}"
        override val title: String = task.title
        override val subtitleText: String = task.priority.label
    }

    data class ExternalEventItem(
        val event: SyncedCalendarEvent,
        val reminderEnabled: Boolean,
        override val timeText: String
    ) : CalendarDayItem {
        override val id: String = event.id
        override val accentColor: Color = if (!reminderEnabled) {
            Color(0xFF64748B)
        } else {
            when (event.itemKind) {
                SyncedItemKind.MEETING -> Color(0xFFA78BFA)
                SyncedItemKind.CALL -> Color(0xFF22D3EE)
                SyncedItemKind.EVENT -> Color(0xFFC084FC)
            }
        }
        override val title: String = event.title
        override val subtitleText: String = buildString {
            if (event.isBirthdayItem) {
                append("Birthday")
            } else {
                append(event.itemKind.label)
            }
            if (event.meetingHint.isNotBlank()) {
                append(" • ${event.meetingHint}")
            }
            if (event.accountName.isNotBlank()) {
                append(" • ${event.accountName}")
            }
            append(if (reminderEnabled) " • Reminder On" else " • Reminder Off")
        }
    }
}

private fun calendarDayKey(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long =
    year.toLong() * 10_000L + (monthZeroBased + 1).toLong() * 100L + dayOfMonth.toLong()

private fun formatDayKeyReadable(dayKey: Long): String {
    val year = (dayKey / 10_000L).toInt()
    val month = ((dayKey % 10_000L) / 100L).toInt() - 1
    val day = (dayKey % 100L).toInt()
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
    }
    return SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault()).format(cal.time)
}

private fun priorityDotColor(priority: PriorityLevel): Color = when (priority) {
    PriorityLevel.ALARM -> Color(0xFF34D399)
    PriorityLevel.REMINDER -> Color(0xFF60A5FA)
    PriorityLevel.HIGH -> Color(0xFFFBBF24)
    PriorityLevel.CRITICAL -> Color(0xFFF87171)
}

private fun weekdayCodeForCalendar(dayOfWeek: Int): String = when (dayOfWeek) {
    Calendar.MONDAY -> "Mon"
    Calendar.TUESDAY -> "Tue"
    Calendar.WEDNESDAY -> "Wed"
    Calendar.THURSDAY -> "Thu"
    Calendar.FRIDAY -> "Fri"
    Calendar.SATURDAY -> "Sat"
    Calendar.SUNDAY -> "Sun"
    else -> "Mon"
}

private fun taskMatchesDayKey(task: ReminderTask, dayKey: Long): Boolean {
    val targetYear = (dayKey / 10_000L).toInt()
    val targetMonth = ((dayKey % 10_000L) / 100L).toInt() - 1
    val targetDay = (dayKey % 100L).toInt()

    val dayStart = Calendar.getInstance().apply {
        set(Calendar.YEAR, targetYear)
        set(Calendar.MONTH, targetMonth.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, 31))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val dayEnd = (dayStart.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }

    val triggerCal = Calendar.getInstance().apply {
        timeInMillis = task.triggerTimeMillis
    }
    val triggerDayKey = calendarDayKey(
        triggerCal.get(Calendar.YEAR),
        triggerCal.get(Calendar.MONTH),
        triggerCal.get(Calendar.DAY_OF_MONTH)
    )

    return when (task.scheduleType) {
        ScheduleType.ONE_TIME -> triggerDayKey == dayKey

        ScheduleType.RECURRING_DAYS -> {
            if (dayEnd.timeInMillis < dayStart.timeInMillis) return false
            if (task.endDateMillis > 0L && dayStart.timeInMillis > task.endDateMillis) return false
            val code = weekdayCodeForCalendar(dayStart.get(Calendar.DAY_OF_WEEK))
            val allowedDays = if (task.recurringDays.isEmpty()) {
                setOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            } else {
                task.recurringDays.toSet()
            }
            code in allowedDays
        }

        ScheduleType.HOURLY_RANGE -> {
            val effectiveEnd = if (task.endDateMillis > 0L) task.endDateMillis else Long.MAX_VALUE
            val overlapsSpan = dayEnd.timeInMillis >= task.triggerTimeMillis && dayStart.timeInMillis <= effectiveEnd
            if (!overlapsSpan) return false
            if (task.recurringDays.isEmpty()) return true
            val code = weekdayCodeForCalendar(dayStart.get(Calendar.DAY_OF_WEEK))
            code in task.recurringDays.toSet()
        }
    }
}

private fun eventMatchesDayKey(event: SyncedCalendarEvent, dayKey: Long): Boolean {
    val targetYear = (dayKey / 10_000L).toInt()
    val targetMonth = ((dayKey % 10_000L) / 100L).toInt() - 1
    val targetDay = (dayKey % 100L).toInt()

    val dayStart = Calendar.getInstance().apply {
        set(Calendar.YEAR, targetYear)
        set(Calendar.MONTH, targetMonth.coerceIn(0, 11))
        set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, 31))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val dayEnd = (dayStart.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }

    val startCal = Calendar.getInstance().apply { timeInMillis = event.startMillis }
    val startDayKey = calendarDayKey(
        startCal.get(Calendar.YEAR),
        startCal.get(Calendar.MONTH),
        startCal.get(Calendar.DAY_OF_MONTH)
    )
    if (startDayKey == dayKey) return true

    val effectiveEnd = if (event.endMillis > event.startMillis) event.endMillis - 1L else event.startMillis
    return event.startMillis <= dayEnd.timeInMillis && effectiveEnd >= dayStart.timeInMillis
}

private fun eventDisplayTime(event: SyncedCalendarEvent): String {
    if (event.allDay) return "All Day"
    val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val startStr = timeFmt.format(Date(event.startMillis))
    val endStr = if (event.endMillis > event.startMillis) {
        " – ${timeFmt.format(Date(event.endMillis))}"
    } else {
        ""
    }
    return "$startStr$endStr"
}

private fun taskDisplayTimeForDay(task: ReminderTask, dayKey: Long): String {
    val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return when (task.scheduleType) {
        ScheduleType.HOURLY_RANGE -> {
            val startFmt = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, task.activeStartHour.coerceIn(0, 23))
                set(Calendar.MINUTE, 0)
            }
            val endFmt = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, task.activeEndHour.coerceIn(0, 23))
                set(Calendar.MINUTE, 0)
            }
            "Every ${task.intervalHours.coerceAtLeast(1)}h (${timeFmt.format(startFmt.time)} – ${timeFmt.format(endFmt.time)})"
        }
        else -> {
            val triggerCal = Calendar.getInstance().apply {
                timeInMillis = task.triggerTimeMillis
            }
            val triggerDayKey = calendarDayKey(
                triggerCal.get(Calendar.YEAR),
                triggerCal.get(Calendar.MONTH),
                triggerCal.get(Calendar.DAY_OF_MONTH)
            )
            if (task.scheduleType == ScheduleType.RECURRING_DAYS && triggerDayKey != dayKey) {
                val displayCal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, task.hourOfDay.coerceIn(0, 23))
                    set(Calendar.MINUTE, task.minuteOfHour.coerceIn(0, 59))
                }
                timeFmt.format(displayCal.time)
            } else {
                timeFmt.format(Date(task.triggerTimeMillis))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmCalendarScreen(
    tasks: List<ReminderTask>,
    onBack: () -> Unit,
    onEditTask: (ReminderTask) -> Unit,
    onCreateForDate: (Long) -> Unit,
    onSetReminderForEvent: (SyncedCalendarEvent) -> Unit = {},
    onOpenCalendarSyncSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)
    val todayDay = todayCal.get(Calendar.DAY_OF_MONTH)
    val todayKey = remember { calendarDayKey(todayYear, todayMonth, todayDay) }

    var displayYear by remember { mutableIntStateOf(todayYear) }
    var displayMonth by remember { mutableIntStateOf(todayMonth) }
    var eventFilter by remember { mutableStateOf(CalendarEventFilter.ALL) }
    var upcomingScope by remember { mutableStateOf(UpcomingRangeScope.THIS_MONTH) }
    var showUpcomingEventsView by remember { mutableStateOf(false) }
    var showMonthYearPicker by remember { mutableStateOf(false) }
    var selectedDayKeyForPopup by remember { mutableStateOf<Long?>(null) }
    var syncConfigState by remember {
        mutableStateOf(GoogleCalendarSync.loadConfig(context))
    }

    var syncedEvents by remember {
        mutableStateOf(GoogleCalendarSync.loadCachedEvents(context))
    }

    fun refreshSyncState() {
        val cfg = GoogleCalendarSync.loadConfig(context)
        syncConfigState = cfg
        syncedEvents = if (cfg.syncEnabled) {
            GoogleCalendarSync.syncEventsNow(context, cfg)
        } else {
            GoogleCalendarSync.loadCachedEvents(context)
        }
        syncConfigState = GoogleCalendarSync.loadConfig(context)
    }

    LaunchedEffect(context) {
        refreshSyncState()
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSyncState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val matchesEventFilter: (SyncedCalendarEvent) -> Boolean = remember(eventFilter) {
        { ev ->
            when (eventFilter) {
                CalendarEventFilter.ALL -> true
                CalendarEventFilter.REMINDERS -> true
                CalendarEventFilter.MEETINGS_CALLS -> ev.isMeetingItem
                CalendarEventFilter.EVENTS -> !ev.isMeetingItem
            }
        }
    }

    val monthTitle = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    val daySlots = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDow = cal.get(Calendar.DAY_OF_WEEK)
        val leadingBlanks = (firstDow + 5) % 7
        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        buildList {
            repeat(leadingBlanks) {
                add(MonthDaySlot(dayOfMonth = null, dayKey = null))
            }
            for (d in 1..totalDays) {
                add(MonthDaySlot(dayOfMonth = d, dayKey = calendarDayKey(displayYear, displayMonth, d)))
            }
        }
    }

    val itemsByDayKey = remember(tasks, syncedEvents, syncConfigState, eventFilter, daySlots) {
        val map = mutableMapOf<Long, List<CalendarDayItem>>()
        daySlots.forEach { slot ->
            val key = slot.dayKey
            if (key != null) {
                val dayItems = buildList {
                    if (eventFilter == CalendarEventFilter.ALL || eventFilter == CalendarEventFilter.REMINDERS) {
                        tasks.filter { taskMatchesDayKey(it, key) }.forEach { task ->
                            add(
                                CalendarDayItem.ReminderItem(
                                    task = task,
                                    accentColor = priorityDotColor(task.priority),
                                    timeText = taskDisplayTimeForDay(task, key)
                                )
                            )
                        }
                    }
                    syncedEvents.filter { ev ->
                        val matchesFilter = when (eventFilter) {
                            CalendarEventFilter.ALL -> true
                            CalendarEventFilter.REMINDERS -> false
                            CalendarEventFilter.MEETINGS_CALLS -> ev.isMeetingItem
                            CalendarEventFilter.EVENTS -> !ev.isMeetingItem
                        }
                        matchesFilter && eventMatchesDayKey(ev, key)
                    }.forEach { ev ->
                        add(
                            CalendarDayItem.ExternalEventItem(
                                event = ev,
                                reminderEnabled = GoogleCalendarSync.isEventReminderEnabled(context, ev, syncConfigState),
                                timeText = eventDisplayTime(ev)
                            )
                        )
                    }
                }
                if (dayItems.isNotEmpty()) {
                    map[key] = dayItems
                }
            }
        }
        map
    }

    val monthEventCount = remember(itemsByDayKey) {
        itemsByDayKey.values.sumOf { it.size }
    }

    val weekLabels = remember { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF111827),
                    titleContentColor = Color(0xFFF8FAFC)
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TatkshanaBrandBadge(sizeDp = 30)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (showUpcomingEventsView) "Upcoming Events" else "Alarm Calendar",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (showUpcomingEventsView) {
                                    "${upcomingScope.label} • Tap event to expand & toggle reminder"
                                } else {
                                    "Tap month to pick year • Tap day for items"
                                },
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (showUpcomingEventsView) {
                                showUpcomingEventsView = false
                            } else {
                                onBack()
                            }
                        }
                    ) {
                        Text(
                            text = "←",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8)
                        )
                    }
                },
                actions = {
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        onClick = { showUpcomingEventsView = !showUpcomingEventsView }
                    ) {
                        Text(
                            text = if (showUpcomingEventsView) "Calendar" else "Upcoming",
                            color = if (showUpcomingEventsView) Color(0xFF38BDF8) else Color(0xFFA78BFA),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    TextButton(
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        onClick = {
                            val cfg = GoogleCalendarSync.loadConfig(context)
                            if (!cfg.syncEnabled || !GoogleCalendarSync.hasCalendarPermission(context)) {
                                onOpenCalendarSyncSettings()
                            } else {
                                refreshSyncState()
                            }
                        }
                    ) {
                        Text(
                            text = "Sync",
                            color = Color(0xFF34D399),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0B0F17), Color(0xFF101827))
                    )
                )
                .padding(paddingValues)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161F31)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF28354D), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!showUpcomingEventsView) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (displayMonth == 0) {
                                        displayMonth = 11
                                        displayYear -= 1
                                    } else {
                                        displayMonth -= 1
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("◀", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showMonthYearPicker = true }
                                    .padding(horizontal = 4.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "$monthTitle ▾",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$monthEventCount item(s) • Month/Year picker",
                                    fontSize = 10.sp,
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (displayMonth == 11) {
                                        displayMonth = 0
                                        displayYear += 1
                                    } else {
                                        displayMonth += 1
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("▶", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(CalendarEventFilter.entries) { filter ->
                            val isSelected = eventFilter == filter
                            val chipAccent = when (filter) {
                                CalendarEventFilter.MEETINGS_CALLS -> Color(0xFFA78BFA)
                                CalendarEventFilter.EVENTS -> Color(0xFFC084FC)
                                else -> Color(0xFF38BDF8)
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { eventFilter = filter },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = chipAccent
                                ),
                                label = {
                                    Text(
                                        text = filter.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (showUpcomingEventsView) {
                UpcomingEventsScreen(
                    events = syncedEvents,
                    syncConfig = syncConfigState,
                    upcomingScope = upcomingScope,
                    onUpcomingScopeChange = { upcomingScope = it },
                    isEventFiltered = matchesEventFilter,
                    onSyncConfigChanged = { syncConfigState = it },
                    onSetReminderForEvent = onSetReminderForEvent,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    weekLabels.forEach { label ->
                        val isWeekend = label == "Sat" || label == "Sun"
                        Text(
                            text = label,
                            color = if (isWeekend) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF141C2B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .border(1.dp, Color(0xFF28354D), RoundedCornerShape(18.dp))
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(daySlots) { slot ->
                            val dayNum = slot.dayOfMonth
                            val dayKey = slot.dayKey
                            if (dayNum == null || dayKey == null) {
                                Box(modifier = Modifier.aspectRatio(0.88f))
                            } else {
                                val dayItems = itemsByDayKey[dayKey].orEmpty()
                                val isToday = dayKey == todayKey
                                val isSelected = dayKey == selectedDayKeyForPopup
                                val hasItems = dayItems.isNotEmpty()

                                val borderColor = when {
                                    isSelected -> Color(0xFFFBBF24)
                                    isToday -> Color(0xFF38BDF8)
                                    hasItems -> Color(0xFF38BDF8).copy(alpha = 0.45f)
                                    else -> Color(0xFF233046)
                                }

                                val bgColor = when {
                                    isToday -> Color(0xFF17293E)
                                    hasItems -> Color(0xFF192336)
                                    else -> Color(0xFF0F1623)
                                }

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .aspectRatio(0.88f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bgColor)
                                        .border(
                                            width = if (isToday || isSelected) 1.5.dp else 1.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            selectedDayKeyForPopup = dayKey
                                        }
                                        .padding(vertical = 6.dp, horizontal = 2.dp)
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (isToday || hasItems) FontWeight.ExtraBold else FontWeight.Medium,
                                        color = when {
                                            isToday -> Color(0xFF38BDF8)
                                            hasItems -> Color(0xFFF8FAFC)
                                            else -> Color(0xFF94A3B8)
                                        }
                                    )

                                    if (hasItems) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                dayItems.take(3).forEach { dayItem ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(dayItem.accentColor)
                                                    )
                                                }
                                            }
                                            if (dayItems.size > 3) {
                                                Text(
                                                    text = "+${dayItems.size - 3}",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(0xFFFBBF24)
                                                )
                                            } else {
                                                Text(
                                                    text = "${dayItems.size}",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFCBD5E1)
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(10.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF141C2B))
                    .border(1.dp, Color(0xFF233046), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = Color(0xFF34D399), label = "Alarm")
                    LegendDot(color = Color(0xFF60A5FA), label = "Rem")
                    LegendDot(color = Color(0xFFFBBF24), label = "High")
                    LegendDot(color = Color(0xFFF87171), label = "Crit")
                    LegendDot(color = Color(0xFFA78BFA), label = "Mtg/Ev")
                }
            }
        }
    }

    if (showMonthYearPicker) {
        val monthShortNames = remember { DateFormatSymbols(Locale.getDefault()).shortMonths.take(12) }
        val yearOptions = remember(todayYear) { (todayYear - 1..(todayYear + 6)).toList() }
        var pickedMonth by remember(displayMonth) { mutableIntStateOf(displayMonth) }
        var pickedYear by remember(displayYear) { mutableIntStateOf(displayYear) }

        Dialog(onDismissRequest = { showMonthYearPicker = false }) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141C2B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Select Month & Year",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFF8FAFC)
                    )

                    Text(
                        text = "Year",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF94A3B8)
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(yearOptions) { yr ->
                            val selected = yr == pickedYear
                            FilterChip(
                                selected = selected,
                                onClick = { pickedYear = yr },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.25f),
                                    selectedLabelColor = Color(0xFF38BDF8)
                                ),
                                label = {
                                    Text(
                                        text = yr.toString(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = "Month",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF94A3B8)
                    )

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(175.dp)
                    ) {
                        items(monthShortNames.size) { idx ->
                            val isSelected = idx == pickedMonth
                            Surface(
                                color = if (isSelected) Color(0xFF38BDF8).copy(alpha = 0.22f) else Color(0xFF0F1623),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        1.dp,
                                        if (isSelected) Color(0xFF38BDF8) else Color(0xFF233046),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { pickedMonth = idx }
                            ) {
                                Text(
                                    text = monthShortNames[idx],
                                    color = if (isSelected) Color(0xFF38BDF8) else Color(0xFFE2E8F0),
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { showMonthYearPicker = false },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel", color = Color(0xFF94A3B8))
                        }
                        Button(
                            onClick = {
                                displayYear = pickedYear
                                displayMonth = pickedMonth
                                showMonthYearPicker = false
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF38BDF8),
                                contentColor = Color(0xFF06131C)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Jump", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    val popupKey = selectedDayKeyForPopup
    if (popupKey != null) {
        val dayEntries = itemsByDayKey[popupKey].orEmpty()

        Dialog(onDismissRequest = { selectedDayKeyForPopup = null }) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141C2B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatDayKeyReadable(popupKey),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF8FAFC)
                            )
                            Text(
                                text = if (dayEntries.isEmpty()) {
                                    "No reminders, meetings, birthdays or events on this date"
                                } else {
                                    "${dayEntries.size} item(s) scheduled"
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }

                        Surface(
                            color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = dayEntries.size.toString(),
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (dayEntries.isEmpty()) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1623)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Free Day",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color(0xFFE2E8F0)
                                )
                                Text(
                                    text = "You can schedule a new reminder or alarm for this date.",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                        ) {
                            items(dayEntries, key = { it.id }) { entry ->
                                when (entry) {
                                    is CalendarDayItem.ReminderItem -> {
                                        val item = entry.task
                                        val accent = entry.accentColor
                                        Card(
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2234)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(accent)
                                                        )
                                                        Text(
                                                            text = item.title,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFF8FAFC),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    Surface(
                                                        color = if (item.isEnabled) {
                                                            Color(0xFF34D399).copy(alpha = 0.16f)
                                                        } else {
                                                            Color(0xFF64748B).copy(alpha = 0.2f)
                                                        },
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text(
                                                            text = if (item.isEnabled) "Active" else "Off",
                                                            color = if (item.isEnabled) Color(0xFF34D399) else Color(0xFF94A3B8),
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }

                                                Text(
                                                    text = "${entry.timeText}  •  ${item.priority.label}",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accent
                                                )

                                                if (item.notes.isNotBlank()) {
                                                    Text(
                                                        text = item.notes,
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFCBD5E1),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(
                                                    horizontalArrangement = Arrangement.End,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Button(
                                                        onClick = {
                                                            selectedDayKeyForPopup = null
                                                            onEditTask(item)
                                                        },
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = Color(0xFF38BDF8),
                                                            contentColor = Color(0xFF06131C)
                                                        ),
                                                        shape = RoundedCornerShape(10.dp),
                                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = "Edit Reminder",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    is CalendarDayItem.ExternalEventItem -> {
                                        val ev = entry.event
                                        val isReminderOn = entry.reminderEnabled
                                        val accent = entry.accentColor
                                        val autoLead = ReminderScheduleEngine.defaultLeadOptionForEvent(ev)
                                        Card(
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2234)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .clip(CircleShape)
                                                                .background(accent)
                                                        )
                                                        Text(
                                                            text = ev.title,
                                                            fontSize = 15.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFFF8FAFC),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    Surface(
                                                        color = accent.copy(alpha = 0.18f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text(
                                                            text = when {
                                                                ev.isBirthdayItem -> "Birthday"
                                                                ev.meetingHint.isNotBlank() -> ev.meetingHint
                                                                else -> ev.itemKind.label
                                                            },
                                                            color = accent,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                        )
                                                    }
                                                }

                                                Text(
                                                    text = "${entry.timeText}  •  ${entry.subtitleText}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accent,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )

                                                Text(
                                                    text = if (isReminderOn) {
                                                        "Schedule: ${autoLead.shortSummary}"
                                                    } else {
                                                        "Reminder OFF (toggle to set reminder)"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (isReminderOn) Color(0xFF60A5FA) else Color(0xFF94A3B8)
                                                )

                                                if (ev.location.isNotBlank()) {
                                                    Text(
                                                        text = "Location / Link: ${ev.location}",
                                                        fontSize = 12.sp,
                                                        color = Color(0xFFCBD5E1),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                if (ev.description.isNotBlank()) {
                                                    Text(
                                                        text = ev.description,
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF94A3B8),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                Row(
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 2.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Event Reminder",
                                                            color = Color(0xFFF8FAFC),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp
                                                        )
                                                        Text(
                                                            text = if (isReminderOn) "Reminder ON" else "Reminder OFF",
                                                            color = if (isReminderOn) Color(0xFF34D399) else Color(0xFF94A3B8),
                                                            fontSize = 10.sp
                                                        )
                                                    }

                                                    Switch(
                                                        checked = isReminderOn,
                                                        onCheckedChange = { turnOn ->
                                                            val nextCfg = GoogleCalendarSync.setEventReminderActive(
                                                                context = context,
                                                                eventId = ev.id,
                                                                enabled = turnOn,
                                                                event = ev
                                                            )
                                                            syncConfigState = nextCfg
                                                            if (turnOn) {
                                                                onSetReminderForEvent(ev)
                                                            }
                                                        },
                                                        colors = SwitchDefaults.colors(
                                                            checkedThumbColor = Color(0xFF06131C),
                                                            checkedTrackColor = Color(0xFF38BDF8)
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { selectedDayKeyForPopup = null },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Close", color = Color(0xFF94A3B8), fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                selectedDayKeyForPopup = null
                                onCreateForDate(popupKey)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF34D399),
                                contentColor = Color(0xFF052E16)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("+ Add for Date", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color(0xFFCBD5E1),
            fontWeight = FontWeight.Medium
        )
    }
}
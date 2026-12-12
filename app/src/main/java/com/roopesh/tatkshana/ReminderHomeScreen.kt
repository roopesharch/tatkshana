package com.roopesh.tatkshana

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.roopesh.tatkshana.calendar.AlarmCalendarScreen
import com.roopesh.tatkshana.calendar.GoogleCalendarSync
import com.roopesh.tatkshana.calendar.SyncedCalendarEvent
import com.roopesh.tatkshana.reminder.ReminderLeadOption
import com.roopesh.tatkshana.reminder.ReminderScheduleEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HomeTaskFilter(val label: String) {
    TOTAL("Total"),
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    CRITICAL("Critical")
}

@Composable
private fun BlueGearIcon(
    tint: Color = Color(0xFF38BDF8),
    modifier: Modifier = Modifier.size(22.dp)
) {
    Canvas(modifier = modifier) {
        val strokePx = size.minDimension * 0.11f
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.minDimension * 0.30f
        val innerRadius = size.minDimension * 0.12f
        val toothWidth = size.minDimension * 0.13f
        val toothHeight = size.minDimension * 0.14f
        val toothTop = center.y - outerRadius - toothHeight * 0.65f

        for (i in 0 until 8) {
            rotate(degrees = i * 45f, pivot = center) {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(center.x - toothWidth / 2f, toothTop),
                    size = Size(toothWidth, toothHeight),
                    cornerRadius = CornerRadius(toothWidth * 0.35f, toothWidth * 0.35f)
                )
            }
        }

        drawCircle(
            color = tint,
            radius = outerRadius,
            center = center,
            style = Stroke(width = strokePx)
        )

        drawCircle(
            color = tint,
            radius = innerRadius,
            center = center,
            style = Stroke(width = strokePx)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TatkshanaApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissions = rememberAppPermissionsController()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var selectedFilter by remember { mutableStateOf(HomeTaskFilter.TOTAL) }

    val tasks = remember {
        mutableStateListOf<ReminderTask>().apply {
            addAll(TaskStorage.loadTasks(context))
        }
    }

    val savedProofs = remember {
        mutableStateListOf<CriticalProofRecord>().apply {
            addAll(CriticalProofManager.loadProofs(context))
        }
    }
    var showProofsGallery by remember { mutableStateOf(false) }

    fun refreshProofs() {
        savedProofs.clear()
        savedProofs.addAll(CriticalProofManager.loadProofs(context))
    }

    fun refreshOverlayState() {
        permissions.refresh()
        hasOverlayPermission = Settings.canDrawOverlays(context)
    }

    fun syncCalendarIfEnabled() {
        val cfg = GoogleCalendarSync.loadConfig(context)
        if (cfg.syncEnabled && GoogleCalendarSync.hasCalendarPermission(context)) {
            GoogleCalendarSync.syncEventsNow(context, cfg)
        }
    }

    fun reloadTasksFromStorage() {
        val fresh = TaskStorage.loadTasks(context)
        tasks.clear()
        tasks.addAll(fresh)
        refreshProofs()
    }

    fun openRingingScreen(taskId: String) {
        val ringIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            putExtra("TASK_ID", taskId)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        try {
            context.startActivity(ringIntent)
        } catch (_: Exception) {
        }
    }

    fun checkAndRouteActiveRingingAlarm(): Boolean {
        val ringingId = if (AlarmService.isRinging) AlarmService.currentRingingTaskId else null
        return if (!ringingId.isNullOrBlank()) {
            openRingingScreen(ringingId)
            true
        } else {
            false
        }
    }

    LaunchedEffect(Unit) {
        refreshOverlayState()
        syncCalendarIfEnabled()
        reloadTasksFromStorage()
        checkAndRouteActiveRingingAlarm()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshOverlayState()
                syncCalendarIfEnabled()
                reloadTasksFromStorage()
                checkAndRouteActiveRingingAlarm()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!hasOverlayPermission) {
        MandatoryOverlayGateScreen(
            onOpenOverlaySettings = { permissions.openOverlaySettings() }
        )
        return
    }

    fun persistAndSync(updatedList: List<ReminderTask>) {
        TaskStorage.saveTasks(context, updatedList)
        val cleanedList = TaskStorage.loadTasks(context)
        tasks.clear()
        tasks.addAll(cleanedList)
    }

    fun createReminderFromCalendarEvent(event: SyncedCalendarEvent) {
        if (GoogleCalendarSync.isEventReminderIgnored(context, event.id)) {
            Toast.makeText(
                context,
                "Reminders are turned off for \"${event.title}\"",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val builtTask = ReminderScheduleEngine.buildReminderFromCalendarEvent(
            event = event,
            existingTasks = tasks.toList()
        )
        val exists = tasks.any { it.id == builtTask.id }
        val baseList = if (exists) {
            tasks.map { if (it.id == builtTask.id) builtTask else it }
        } else {
            listOf(builtTask) + tasks
        }
        TaskStorage.saveTasks(context, baseList)
        AlarmScheduler.scheduleTask(context, builtTask)
        val syncedList = TaskStorage.loadTasks(context)
        tasks.clear()
        tasks.addAll(syncedList)

        val leadSummary = ReminderLeadOption.fromId(builtTask.reminderLeadOptionId).shortSummary
        Toast.makeText(
            context,
            "Reminder set for \"${builtTask.title}\" ($leadSummary)",
            Toast.LENGTH_LONG
        ).show()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AlarmLifecycleController.ACTION_TASKS_UPDATED) {
                    reloadTasksFromStorage()
                }
            }
        }
        val filter = IntentFilter(AlarmLifecycleController.ACTION_TASKS_UPDATED)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    var isFormOpen by remember { mutableStateOf(false) }
    var isCalendarOpen by remember { mutableStateOf(false) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var taskBeingEdited by remember { mutableStateOf<ReminderTask?>(null) }
    var initialTriggerMillisForNewTask by remember { mutableStateOf<Long?>(null) }

    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm:ss a", Locale.getDefault()) }

    val ringingTaskId = if (AlarmService.isRinging) AlarmService.currentRingingTaskId else null
    val ringingTask = ringingTaskId?.let { id -> tasks.firstOrNull { it.id == id } }

    val blinkTransition = rememberInfiniteTransition(label = "ringing_banner_blink")
    val blinkAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 450),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringing_banner_alpha"
    )

    if (showProofsGallery) {
        PastCriticalProofsSheet(
            proofs = savedProofs.toList(),
            onDismiss = { showProofsGallery = false }
        )
    }

    if (isSettingsOpen) {
        SettingsScreen(
            onBack = { isSettingsOpen = false }
        )
    } else if (isCalendarOpen) {
        AlarmCalendarScreen(
            tasks = tasks.toList(),
            onBack = { isCalendarOpen = false },
            onEditTask = { targetTask ->
                isCalendarOpen = false
                initialTriggerMillisForNewTask = null
                taskBeingEdited = targetTask
                isFormOpen = true
            },
            onCreateForDate = { dayKey ->
                val year = (dayKey / 10_000L).toInt()
                val month = ((dayKey % 10_000L) / 100L).toInt() - 1
                val day = (dayKey % 100L).toInt()
                val cal = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month.coerceIn(0, 11))
                    set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                isCalendarOpen = false
                taskBeingEdited = null
                initialTriggerMillisForNewTask = cal.timeInMillis
                isFormOpen = true
            },
            onSetReminderForEvent = { syncedEvent ->
                createReminderFromCalendarEvent(syncedEvent)
            }
        )
    } else if (isFormOpen) {
        ReminderFormScreen(
            existingTask = taskBeingEdited,
            initialTriggerMillis = initialTriggerMillisForNewTask,
            allTasks = tasks.toList(),
            onBack = {
                isFormOpen = false
                taskBeingEdited = null
                initialTriggerMillisForNewTask = null
            },
            onSave = { savedTask ->
                val exists = tasks.any { it.id == savedTask.id }
                val baseList = if (exists) {
                    tasks.map { if (it.id == savedTask.id) savedTask else it }
                } else {
                    listOf(savedTask) + tasks
                }
                TaskStorage.saveTasks(context, baseList)
                AlarmScheduler.scheduleTask(context, savedTask)

                val syncedList = TaskStorage.loadTasks(context)
                tasks.clear()
                tasks.addAll(syncedList)

                val activeTask = syncedList.firstOrNull { it.id == savedTask.id } ?: savedTask
                Toast.makeText(
                    context,
                    "Saved! Next alarm: ${formatter.format(Date(activeTask.triggerTimeMillis))}",
                    Toast.LENGTH_LONG
                ).show()

                isFormOpen = false
                taskBeingEdited = null
                initialTriggerMillisForNewTask = null
            }
        )
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF111827),
                        titleContentColor = Color(0xFFF8FAFC)
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TatkshanaBrandBadge(sizeDp = 36)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Tatkshana",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp
                                )
                                Text(
                                    text = "Priority Alarms & Task Proof",
                                    fontSize = 10.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { isSettingsOpen = true }) {
                            BlueGearIcon(tint = Color(0xFF38BDF8))
                        }
                    }
                )
            },
            floatingActionButton = {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp)
                ) {
                    FloatingActionButton(
                        onClick = { isCalendarOpen = true },
                        containerColor = Color(0xFF1A2234),
                        contentColor = Color(0xFF38BDF8),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(
                            1.dp,
                            Color(0xFF38BDF8).copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                    ) {
                        Text(
                            text = "📅 Calendar",
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }

                    if (savedProofs.isNotEmpty()) {
                        PastProofBottomBarButton(
                            onClick = {
                                refreshProofs()
                                showProofsGallery = true
                            }
                        )
                    }

                    FloatingActionButton(
                        onClick = {
                            taskBeingEdited = null
                            initialTriggerMillisForNewTask = null
                            isFormOpen = true
                        },
                        containerColor = Color(0xFF38BDF8),
                        contentColor = Color(0xFF06131C),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "+ New",
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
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
            ) {
                if (ringingTaskId != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF3A1219)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .alpha(blinkAlpha)
                            .border(1.5.dp, Color(0xFFF87171), RoundedCornerShape(14.dp))
                            .clickable { openRingingScreen(ringingTaskId) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "● ALARM RINGING NOW — TAP TO OPEN",
                                    color = Color(0xFFF87171),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = ringingTask?.title ?: "Active Reminder",
                                    color = Color(0xFFF8FAFC),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = { openRingingScreen(ringingTaskId) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFF87171),
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Open & Stop", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                val activeCount = tasks.count { it.isEnabled }
                val inactiveCount = tasks.count { !it.isEnabled }
                val criticalCount = tasks.count { it.priority == PriorityLevel.CRITICAL }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    SummaryPill(
                        label = "Total",
                        value = tasks.size.toString(),
                        accent = Color(0xFF38BDF8),
                        selected = selectedFilter == HomeTaskFilter.TOTAL,
                        onClick = { selectedFilter = HomeTaskFilter.TOTAL },
                        modifier = Modifier.weight(1f)
                    )
                    SummaryPill(
                        label = "Active",
                        value = activeCount.toString(),
                        accent = Color(0xFF34D399),
                        selected = selectedFilter == HomeTaskFilter.ACTIVE,
                        onClick = { selectedFilter = HomeTaskFilter.ACTIVE },
                        modifier = Modifier.weight(1f)
                    )
                    SummaryPill(
                        label = "Inactive",
                        value = inactiveCount.toString(),
                        accent = Color(0xFF94A3B8),
                        selected = selectedFilter == HomeTaskFilter.INACTIVE,
                        onClick = { selectedFilter = HomeTaskFilter.INACTIVE },
                        modifier = Modifier.weight(1f)
                    )
                    SummaryPill(
                        label = "Critical",
                        value = criticalCount.toString(),
                        accent = Color(0xFFF87171),
                        selected = selectedFilter == HomeTaskFilter.CRITICAL,
                        onClick = { selectedFilter = HomeTaskFilter.CRITICAL },
                        modifier = Modifier.weight(1f)
                    )
                }

                val filteredTasks = remember(tasks.toList(), selectedFilter) {
                    when (selectedFilter) {
                        HomeTaskFilter.TOTAL -> tasks.toList()
                        HomeTaskFilter.ACTIVE -> tasks.filter { it.isEnabled }
                        HomeTaskFilter.INACTIVE -> tasks.filter { !it.isEnabled }
                        HomeTaskFilter.CRITICAL -> tasks.filter { it.priority == PriorityLevel.CRITICAL }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TatkshanaBrandBadge(sizeDp = 56)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = when (selectedFilter) {
                                    HomeTaskFilter.TOTAL -> "No reminders yet"
                                    HomeTaskFilter.ACTIVE -> "No active reminders"
                                    HomeTaskFilter.INACTIVE -> "No inactive reminders"
                                    HomeTaskFilter.CRITICAL -> "No critical reminders"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = Color(0xFFF1F5F9)
                            )
                            Text(
                                text = if (selectedFilter == HomeTaskFilter.TOTAL) {
                                    "Tap + New to set an alarm or hourly task"
                                } else {
                                    "Tap Total to view all items or + New to add one"
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredTasks, key = { it.id }) { task ->
                            ReminderCard(
                                task = task,
                                onToggleEnabled = { enabled ->
                                    val updatedTask = task.copy(
                                        isEnabled = enabled,
                                        futureRemindersDisabled = if (enabled) false else task.futureRemindersDisabled
                                    )
                                    val updatedList = tasks.map { if (it.id == task.id) updatedTask else it }
                                    persistAndSync(updatedList)
                                    if (enabled) {
                                        AlarmScheduler.scheduleTask(context, updatedTask)
                                    } else {
                                        AlarmScheduler.cancelTask(context, task.id)
                                    }
                                },
                                onToggleTodo = { todoId ->
                                    val updatedTodos = task.todos.map {
                                        if (it.id == todoId) it.copy(isDone = !it.isDone) else it
                                    }
                                    val updatedTask = task.copy(todos = updatedTodos)
                                    val updatedList = tasks.map { if (it.id == task.id) updatedTask else it }
                                    persistAndSync(updatedList)
                                },
                                onEdit = {
                                    taskBeingEdited = task
                                    initialTriggerMillisForNewTask = null
                                    isFormOpen = true
                                },
                                onTestRingNow = {
                                    val serviceIntent = Intent(context, AlarmService::class.java).apply {
                                        putExtra("TASK_ID", task.id)
                                    }
                                    ContextCompat.startForegroundService(context, serviceIntent)
                                },
                                onDelete = {
                                    AlarmScheduler.cancelTask(context, task.id)
                                    persistAndSync(tasks.filterNot { it.id == task.id })
                                }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(80.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryPill(
    label: String,
    value: String,
    accent: Color,
    selected: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.20f) else Color(0xFF1A2234),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else accent.copy(alpha = 0.25f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
        ) {
            Text(
                text = value,
                color = accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = label,
                color = if (selected) Color(0xFFF8FAFC) else Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun buildShortMessagePreview(rawNotes: String, maxChars: Int = 90): String {
    val singleLine = rawNotes.replace("\r\n", " ").replace("\n", " ").trim()
    if (singleLine.length <= maxChars) return singleLine
    return singleLine.take(maxChars).trimEnd() + "…"
}

@Composable
fun ReminderCard(
    task: ReminderTask,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleTodo: (String) -> Unit,
    onEdit: () -> Unit,
    onTestRingNow: () -> Unit,
    onDelete: () -> Unit
) {
    val priorityColor = priorityAccentColor(task.priority)

    val timeOnlyFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val dateOnlyFormatter = remember { SimpleDateFormat("dd MMM", Locale.getDefault()) }
    val formatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    // Always starts in short form on click-toggle, regardless of active or inactive state
    var isCardExpanded by remember(task.id) { mutableStateOf(false) }
    // Long notes/meeting details only expand/reduce when the message box itself is clicked
    var isMessageExpanded by remember(task.id) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.isEnabled) Color(0xFF1A2234) else Color(0xFF141B29)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .border(
                1.dp,
                if (task.isEnabled) Color(0xFF334155).copy(alpha = 0.55f) else Color(0xFF263248),
                RoundedCornerShape(16.dp)
            )
            .clickable { isCardExpanded = !isCardExpanded }
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 14.dp,
                vertical = if (isCardExpanded) 13.dp else 10.dp
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = priorityColor.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = task.priority.label.uppercase(),
                            color = priorityColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (task.isEnabled) Color(0xFFF8FAFC) else Color(0xFFCBD5E1),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dateOnlyFormatter.format(Date(task.triggerTimeMillis))} • ${timeOnlyFormatter.format(Date(task.triggerTimeMillis))}",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = task.isEnabled,
                    onCheckedChange = { enabled ->
                        onToggleEnabled(enabled)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF06131C),
                        checkedTrackColor = Color(0xFF38BDF8)
                    )
                )
            }

            if (!isCardExpanded) {
                Text(
                    text = if (task.isEnabled) "Active • Tap to expand" else "Inactive • Tap to expand",
                    color = Color(0xFF64748B),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
            } else {
                val leadSummary = ReminderLeadOption.fromId(task.reminderLeadOptionId).shortSummary
                val scheduleDescription = when (task.scheduleType) {
                    ScheduleType.ONE_TIME -> if (task.priority == PriorityLevel.REMINDER) {
                        "Event ${formatter.format(Date(task.triggerTimeMillis))} • $leadSummary"
                    } else {
                        "Once • ${formatter.format(Date(task.triggerTimeMillis))}"
                    }
                    ScheduleType.HOURLY_RANGE -> "Every ${task.intervalHours} hr(s) for ${task.durationDays} days • Next: ${formatter.format(Date(task.triggerTimeMillis))}"
                    ScheduleType.RECURRING_DAYS -> "Every ${task.recurringDays.joinToString(", ")} • Next: ${formatter.format(Date(task.triggerTimeMillis))}"
                }
                Text(
                    text = scheduleDescription,
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 8.dp)
                )

                Text(
                    text = "Stop Rule: ${task.priority.dismissalRule}",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp)
                )
                Text(
                    text = "Ringtone: ${task.audioFileName}  •  Snooze: ${task.snoozeMinutes}m",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )

                if (task.priority == PriorityLevel.REMINDER && task.futureRemindersDisabled) {
                    Text(
                        text = "Future reminders turned off for this event",
                        color = Color(0xFFF87171),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }

                if (!task.lastGrade.isNullOrBlank()) {
                    Text(
                        text = "Last Grade: ${task.lastGrade}",
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (task.notes.isNotBlank()) {
                    val isLongMessage = task.notes.length > 90 || task.notes.contains("\n")
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0F1623))
                            .border(1.dp, Color(0xFF233046), RoundedCornerShape(10.dp))
                            .clickable(enabled = isLongMessage) {
                                isMessageExpanded = !isMessageExpanded
                            }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (!isLongMessage || isMessageExpanded) {
                                task.notes
                            } else {
                                buildShortMessagePreview(task.notes, maxChars = 90)
                            },
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp
                        )
                        if (isLongMessage) {
                            Text(
                                text = if (isMessageExpanded) "▲ Show less" else "▼ Tap message to expand",
                                color = Color(0xFF38BDF8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (task.todos.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Checklist (${task.todos.count { it.isDone }}/${task.todos.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color(0xFFF1F5F9)
                    )
                    task.todos.forEach { todo ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleTodo(todo.id) }
                                .padding(vertical = 1.dp)
                        ) {
                            Checkbox(
                                checked = todo.isDone,
                                onCheckedChange = { onToggleTodo(todo.id) }
                            )
                            Text(
                                text = todo.text,
                                color = if (todo.isDone) Color(0xFF64748B) else Color(0xFFF1F5F9),
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    TextButton(onClick = onEdit) {
                        Text(
                            text = "Edit",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(onClick = onDelete) {
                        Text(
                            text = "Delete",
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onTestRingNow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ring Now (Test Sound & Stop Gate)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }
    }
}

fun priorityAccentColor(priority: PriorityLevel): Color = when (priority) {
    PriorityLevel.ALARM -> Color(0xFF34D399)
    PriorityLevel.REMINDER -> Color(0xFF60A5FA)
    PriorityLevel.HIGH -> Color(0xFFFBBF24)
    PriorityLevel.CRITICAL -> Color(0xFFF87171)
}
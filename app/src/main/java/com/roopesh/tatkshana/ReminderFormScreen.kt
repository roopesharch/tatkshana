package com.roopesh.tatkshana

import android.app.DatePickerDialog
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roopesh.tatkshana.reminder.ReminderLeadOption
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class HourlyPeriodOption(val label: String, val subtitle: String) {
    SPECIFIC_DAY(label = "Specific Day", subtitle = "Runs on one date you pick from the calendar"),
    SPECIFIED_DAYS(label = "Specified Days", subtitle = "Runs on selected weekdays (optionally from a chosen date)"),
    FULL_MONTH(label = "Full Month", subtitle = "Runs every day across a chosen month & year"),
    FULL_YEAR(label = "Full Year", subtitle = "Runs through December 31 of a chosen year")
}

enum class RecurringPatternMode(val label: String, val hint: String) {
    WEEKDAY_PRESETS(label = "Weekday Pattern", hint = "Quick presets or pick individual Mon–Sun days"),
    RANDOM_CALENDAR(label = "Random / Custom Calendar", hint = "Open calendar to tap custom or random dates"),
    YEAR_MONTHLY_DAYS(label = "Year & Month Day Pattern", hint = "Pick specific day numbers for each month across a full year")
}

private data class ReminderLeadUiMeta(
    val headline: String,
    val badges: List<String>
)

private fun reminderLeadUiMeta(option: ReminderLeadOption): ReminderLeadUiMeta {
    return when (option) {
        ReminderLeadOption.MORNING_9AM_30M_5M -> ReminderLeadUiMeta("Morning + Final Countdown", listOf("9:00 AM", "30m before", "5m before"))
        ReminderLeadOption.ONE_HOUR_AND_5M -> ReminderLeadUiMeta("Short Pre-Event Heads-Up", listOf("1h before", "5m before"))
        ReminderLeadOption.TWENTY_FOUR_HOURS_BEFORE -> ReminderLeadUiMeta("Day-Before Notice", listOf("24h before"))
        ReminderLeadOption.ONE_WEEK_BEFORE -> ReminderLeadUiMeta("Week-Ahead Notice", listOf("1 week before"))
        ReminderLeadOption.ALL_OF_IT -> ReminderLeadUiMeta("Full Alert Sequence", listOf("1 wk", "24h", "9:00 AM", "1h", "30m", "5m before"))
        ReminderLeadOption.MEETING_AUTO_SCHEDULE -> ReminderLeadUiMeta("Meeting Prep Schedule", listOf("24h notif", "12h", "1h", "5m before"))
        ReminderLeadOption.EVENT_AUTO_SCHEDULE -> ReminderLeadUiMeta("Event Prep Schedule", listOf("12h notif", "1h", "5m before"))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderLeadSelectorCard(
    selectedOption: ReminderLeadOption,
    palette: TatkshanaPalette,
    onSelect: (ReminderLeadOption) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedMeta = remember(selectedOption) { reminderLeadUiMeta(selectedOption) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.subtleBoxBg)
            .border(1.dp, palette.borderColor, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text("BEFORE-EVENT ALERTS", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = palette.accentPrimary, maxLines = 1)
                Text("Choose how you get notified beforehand", fontSize = 11.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = palette.elevatedSurfaceBg,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.border(1.dp, palette.accentPrimary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            ) {
                Text(selectedOption.shortSummary, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }

        Surface(
            color = palette.cardBg,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .border(1.dp, palette.accentPrimary.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                .clickable { expanded = !expanded }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(11.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(palette.accentPrimary))
                        Text(selectedMeta.headline, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (expanded) "Done ▲" else "Change ▼", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary, softWrap = false)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    selectedMeta.badges.forEach { badge ->
                        Surface(color = palette.chipUnselectedBg, shape = RoundedCornerShape(7.dp), modifier = Modifier.border(1.dp, palette.borderSubtleColor, RoundedCornerShape(7.dp))) {
                            Text(badge, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, softWrap = false, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }

        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                ReminderLeadOption.entries.forEach { option ->
                    val isSelected = option == selectedOption
                    val meta = reminderLeadUiMeta(option)
                    Surface(
                        color = if (isSelected) palette.accentPrimary.copy(alpha = 0.14f) else palette.cardBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(width = 1.dp, color = if (isSelected) palette.accentPrimary else palette.borderSubtleColor, shape = RoundedCornerShape(10.dp))
                            .clickable { onSelect(option); expanded = false }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(10.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(meta.headline, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (isSelected) palette.accentPrimary else palette.textPrimary)
                                if (isSelected) Text("ACTIVE", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = palette.accentPositive)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                meta.badges.forEach { badge ->
                                    Surface(color = palette.subtleBoxBg, shape = RoundedCornerShape(6.dp)) {
                                        Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = palette.textSecondary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FormSectionCard(
    title: String,
    accent: Color,
    palette: TatkshanaPalette = rememberTatkshanaPalette(ThemeStorage.loadThemeMode(LocalContext.current)),
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = palette.cardBg),
        modifier = modifier.fillMaxWidth().border(1.dp, palette.borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(accent))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = accent)
            }
            content()
        }
    }
}

private fun scheduleOptionTitle(type: ScheduleType): String = when (type) {
    ScheduleType.ONE_TIME -> "Specified Date & Time"
    ScheduleType.HOURLY_RANGE -> "Every N Hours"
    ScheduleType.RECURRING_DAYS -> "Weekly / Recurring Days"
}

private fun scheduleOptionSubtitle(type: ScheduleType): String = when (type) {
    ScheduleType.ONE_TIME -> "Rings once on a specific date and time"
    ScheduleType.HOURLY_RANGE -> "Repeats every N hours between a From and To time"
    ScheduleType.RECURRING_DAYS -> "Repeats in custom day patterns, calendar dates, or monthly year patterns"
}

private fun formatHourLabel(hour24: Int): String {
    val safeHour = hour24.coerceIn(0, 23)
    val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, safeHour); set(Calendar.MINUTE, 0) }
    return SimpleDateFormat("hh:00 a", Locale.getDefault()).format(cal.time)
}

private fun sanitizeHourlyIntervalInput(raw: String): String {
    val digitsOnly = raw.filter { it.isDigit() }
    if (digitsOnly.isEmpty()) return ""
    val parsed = digitsOnly.toIntOrNull() ?: return "1"
    return when {
        parsed < 1 -> "1"
        parsed > 12 -> "12"
        else -> parsed.toString()
    }
}

private fun sanitizePositiveIntInput(raw: String, maxDigits: Int = 4): String = raw.filter { it.isDigit() }.take(maxDigits)

private fun startOfDayMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, year); set(Calendar.MONTH, monthZeroBased); set(Calendar.DAY_OF_MONTH, dayOfMonth)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderFormScreen(
    existingTask: ReminderTask?,
    initialTriggerMillis: Long? = null,
    allTasks: List<ReminderTask> = emptyList(),
    palette: TatkshanaPalette = rememberTatkshanaPalette(ThemeStorage.loadThemeMode(LocalContext.current)),
    onBack: () -> Unit,
    onSave: (ReminderTask) -> Unit
) {
    val context = LocalContext.current
    val bundledRingtones = remember(context) { BundledRingtones.getAvailableRingtones(context) }

    var title by remember { mutableStateOf(existingTask?.title ?: "") }
    var notes by remember { mutableStateOf(existingTask?.notes ?: "") }
    var selectedPriority by remember { mutableStateOf(existingTask?.priority ?: PriorityLevel.ALARM) }
    var selectedHighAlertChallenge by remember {
        mutableStateOf(
            if (existingTask != null) HighAlertChallengeStorage.getChallengeType(context, existingTask.id)
            else HighAlertChallengeType.MATH
        )
    }
    var selectedCriticalProofMode by remember {
        mutableStateOf(
            if (existingTask != null) CriticalProofModeStorage.getMode(context, existingTask.id)
            else CriticalProofMode.PHOTO
        )
    }
    var selectedReminderLeadOption by remember { mutableStateOf(ReminderLeadOption.fromId(existingTask?.reminderLeadOptionId)) }
    var priorityDropdownExpanded by remember { mutableStateOf(false) }

    val initialRawSchedule = existingTask?.scheduleType ?: ScheduleType.ONE_TIME
    var selectedSchedule by remember { mutableStateOf(if (selectedPriority == PriorityLevel.REMINDER) ScheduleType.ONE_TIME else initialRawSchedule) }
    var scheduleDropdownExpanded by remember { mutableStateOf(false) }

    val requestPriorityChange = rememberCriticalPriorityGate(
        currentPriority = selectedPriority,
        onPriorityAccepted = { accepted ->
            selectedPriority = accepted
            if (accepted == PriorityLevel.REMINDER) {
                selectedSchedule = ScheduleType.ONE_TIME
                scheduleDropdownExpanded = false
            }
        },
        onCameraDeniedMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
    )

    val effectiveSchedule = if (selectedPriority == PriorityLevel.REMINDER) ScheduleType.ONE_TIME else selectedSchedule

    val initialCal = remember {
        Calendar.getInstance().apply {
            if (existingTask != null && existingTask.triggerTimeMillis > System.currentTimeMillis()) timeInMillis = existingTask.triggerTimeMillis
            else if (initialTriggerMillis != null) timeInMillis = initialTriggerMillis
            else add(Calendar.MINUTE, 1)
        }
    }
    var pickedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var pickedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var pickedDay by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var pickedHour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var pickedMinute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var showTimePickerDialog by remember { mutableStateOf(false) }

    val formattedPickedTime = remember(pickedHour, pickedMinute) {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, pickedHour); set(Calendar.MINUTE, pickedMinute) }
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }
    val formattedPickedDate = remember(pickedYear, pickedMonth, pickedDay) {
        val cal = Calendar.getInstance().apply { set(pickedYear, pickedMonth, pickedDay) }
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    if (showTimePickerDialog) {
        FreshTimePickerSheet(
            initialHour24 = pickedHour,
            initialMinute = pickedMinute,
            onDismiss = { showTimePickerDialog = false },
            onConfirm = { h, min -> pickedHour = h; pickedMinute = min; showTimePickerDialog = false }
        )
    }

    var intervalHours by remember { mutableStateOf(sanitizeHourlyIntervalInput((existingTask?.intervalHours ?: 1).toString()).ifEmpty { "1" }) }
    var fromHour by remember { mutableIntStateOf((existingTask?.activeStartHour ?: 8).coerceIn(0, 23)) }
    var toHour by remember { mutableIntStateOf((existingTask?.activeEndHour ?: 22).coerceIn(0, 23)) }
    var pickingRollingFromTime by remember { mutableStateOf<Boolean?>(null) }

    if (pickingRollingFromTime != null) {
        val isFrom = pickingRollingFromTime == true
        FreshTimePickerSheet(
            titleText = if (isFrom) "Rolling Window: From Time" else "Rolling Window: To Time",
            initialHour24 = if (isFrom) fromHour else toHour,
            initialMinute = 0,
            onDismiss = { pickingRollingFromTime = null },
            onConfirm = { h, _ -> if (isFrom) fromHour = h.coerceIn(0, 23) else toHour = h.coerceIn(0, 23); pickingRollingFromTime = null }
        )
    }

    val allDays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val selectedDays = remember { mutableStateListOf<String>().apply { addAll(existingTask?.recurringDays ?: listOf("Mon", "Wed", "Fri")) } }

    val defaultBundled = bundledRingtones.firstOrNull()?.rawResName ?: "tatkshana_default"
    val defaultBundledLabel = bundledRingtones.firstOrNull()?.displayName ?: "Tatkshana Default Ringtone"

    var ringtoneSource by remember { mutableStateOf(existingTask?.ringtoneSource ?: "BUNDLED") }
    var previousNonRandomSource by remember {
        mutableStateOf(
            if ((existingTask?.ringtoneSource ?: "BUNDLED").equals(RINGTONE_SOURCE_RANDOM_CHASE, ignoreCase = true)) {
                "BUNDLED"
            } else {
                existingTask?.ringtoneSource ?: "BUNDLED"
            }
        )
    }
    var selectedBundledRes by remember { mutableStateOf(existingTask?.bundledResName ?: defaultBundled) }
    var audioUri by remember { mutableStateOf(existingTask?.audioUri) }
    var audioFileName by remember {
        mutableStateOf(
            if ((existingTask?.ringtoneSource ?: "").equals(RINGTONE_SOURCE_RANDOM_CHASE, ignoreCase = true)) {
                "Play random song"
            } else {
                existingTask?.audioFileName ?: defaultBundledLabel
            }
        )
    }
    var soundDropdownExpanded by remember { mutableStateOf(false) }

    val isRandomChaseSelected = ringtoneSource.equals(RINGTONE_SOURCE_RANDOM_CHASE, ignoreCase = true)

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    fun stopPreviewSound() {
        try { previewPlayer?.stop(); previewPlayer?.release() } catch (_: Exception) {}
        previewPlayer = null
        isPreviewPlaying = false
    }

    fun playPreviewSound(source: String, bundledName: String, customUriString: String?) {
        stopPreviewSound()
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val uriToPlay: Uri = when {
            source.equals(RINGTONE_SOURCE_RANDOM_CHASE, ignoreCase = true) -> {
                bundledRingtones
                    .shuffled()
                    .firstNotNullOfOrNull { BundledRingtones.resolveUri(context, it.rawResName) }
                    ?: defaultUri
            }
            source == "STORAGE" -> {
                val bundledUri = BundledRingtones.resolveUri(context, bundledName)
                if (!customUriString.isNullOrBlank()) Uri.parse(customUriString) else (bundledUri ?: defaultUri)
            }
            source == "BUNDLED" -> BundledRingtones.resolveUri(context, bundledName) ?: defaultUri
            else -> defaultUri
        } ?: return
        try {
            previewPlayer = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(context, uriToPlay)
                isLooping = false
                setOnCompletionListener { stopPreviewSound() }
                prepare()
                start()
            }
            isPreviewPlaying = true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to preview this sound track", Toast.LENGTH_SHORT).show()
            stopPreviewSound()
        }
    }

    DisposableEffect(Unit) { onDispose { stopPreviewSound() } }

    val audioPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            var name = "Custom Storage Audio"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) name = cursor.getString(idx)
            }
            ringtoneSource = "STORAGE"; previousNonRandomSource = "STORAGE"; audioUri = uri.toString(); audioFileName = name
            playPreviewSound("STORAGE", selectedBundledRes, uri.toString())
        }
    }

    val snoozePresets = listOf("5m" to 5, "15m" to 15, "1h" to 60, "1d" to 1440)
    var selectedSnoozeMins by remember { mutableIntStateOf(existingTask?.snoozeMinutes ?: 5) }
    var customSnoozeText by remember { mutableStateOf(sanitizePositiveIntInput((existingTask?.snoozeMinutes ?: 5).toString()).ifEmpty { "5" }) }

    var newTodoText by remember { mutableStateOf("") }
    val todoList = remember { mutableStateListOf<TodoItem>().apply { addAll(existingTask?.todos ?: emptyList()) } }

    fun submitForm() {
        stopPreviewSound()
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            Toast.makeText(context, "Please enter a Reminder Title first", Toast.LENGTH_SHORT).show()
            return
        }

        val activeSchedule = if (selectedPriority == PriorityLevel.REMINDER) ScheduleType.ONE_TIME else selectedSchedule
        val nowMillis = System.currentTimeMillis()
        val currentCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayStartMillis = startOfDayMillis(currentCal.get(Calendar.YEAR), currentCal.get(Calendar.MONTH), currentCal.get(Calendar.DAY_OF_MONTH))
        val stepHours = intervalHours.toIntOrNull()?.coerceIn(1, 12) ?: 1
        intervalHours = stepHours.toString()
        val safeFromHour = fromHour.coerceIn(0, 23)
        val safeToHour = toHour.coerceIn(0, 23)

        if (activeSchedule == ScheduleType.ONE_TIME) {
            val chosenCal = Calendar.getInstance().apply { set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0); set(Calendar.MILLISECOND, 0) }
            if (startOfDayMillis(pickedYear, pickedMonth, pickedDay) < todayStartMillis) {
                Toast.makeText(context, "Can't set one for a past date", Toast.LENGTH_SHORT).show(); return
            }
            if (chosenCal.timeInMillis <= nowMillis) {
                Toast.makeText(context, "Can't set one for a past time", Toast.LENGTH_SHORT).show(); return
            }
        }

        val targetMillis = Calendar.getInstance().apply {
            when (activeSchedule) {
                ScheduleType.ONE_TIME -> set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0)
                ScheduleType.HOURLY_RANGE -> set(pickedYear, pickedMonth, pickedDay, safeFromHour, 0, 0)
                ScheduleType.RECURRING_DAYS -> { set(Calendar.HOUR_OF_DAY, pickedHour); set(Calendar.MINUTE, pickedMinute); set(Calendar.SECOND, 0) }
            }
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val taskId = existingTask?.id ?: UUID.randomUUID().toString()
        HighAlertChallengeStorage.setChallengeType(context, taskId, selectedHighAlertChallenge)
        CriticalProofModeStorage.setMode(context, taskId, selectedCriticalProofMode)

        val draft = ReminderTask(
            id = taskId,
            title = cleanTitle,
            notes = notes.trim(),
            priority = selectedPriority,
            scheduleType = activeSchedule,
            reminderLeadOptionId = selectedReminderLeadOption.id,
            triggerTimeMillis = targetMillis,
            intervalHours = stepHours,
            durationDays = 30,
            endDateMillis = targetMillis + 30L * 86_400_000L,
            activeStartHour = safeFromHour,
            activeEndHour = safeToHour,
            recurringDays = if (selectedDays.isEmpty()) allDays else selectedDays.toList(),
            hourOfDay = if (activeSchedule == ScheduleType.HOURLY_RANGE) safeFromHour else pickedHour,
            minuteOfHour = if (activeSchedule == ScheduleType.HOURLY_RANGE) 0 else pickedMinute,
            ringtoneSource = ringtoneSource,
            bundledResName = selectedBundledRes,
            audioUri = audioUri,
            audioFileName = if (isRandomChaseSelected) "Play random song" else audioFileName,
            snoozeMinutes = customSnoozeText.toIntOrNull()?.coerceAtLeast(1) ?: selectedSnoozeMins,
            todos = todoList.toList(),
            isEnabled = true,
            lastGrade = existingTask?.lastGrade,
            futureRemindersDisabled = false
        )

        val computedNext = AlarmScheduler.computeNextTriggerMillis(draft)
        onSave(draft.copy(triggerTimeMillis = if (activeSchedule == ScheduleType.ONE_TIME) targetMillis else (computedNext ?: targetMillis)))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.topBarBg, titleContentColor = palette.textPrimary),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TatkshanaBrandBadge(sizeDp = 28)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (existingTask == null) "New Reminder" else "Edit Reminder", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { stopPreviewSound(); onBack() }) {
                        Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary)
                    }
                },
                actions = {
                    Button(onClick = { submitForm() }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccentPrimary), modifier = Modifier.padding(end = 8.dp)) {
                        Text("SAVE", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenGradientBrush())
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FormSectionCard(title = "REMINDER & PRIORITY", accent = palette.accentSecondary, palette = palette) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1.35f))
                    Box(modifier = Modifier.weight(0.95f)) {
                        OutlinedButton(onClick = { priorityDropdownExpanded = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(selectedPriority.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = priorityAccentColor(selectedPriority, palette), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text("▼", color = priorityAccentColor(selectedPriority, palette), fontSize = 10.sp)
                            }
                        }
                        DropdownMenu(expanded = priorityDropdownExpanded, onDismissRequest = { priorityDropdownExpanded = false }, modifier = Modifier.background(palette.elevatedSurfaceBg)) {
                            PriorityLevel.entries.forEach { level ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(level.label, color = priorityAccentColor(level, palette), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text(level.dismissalRule, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    },
                                    onClick = { priorityDropdownExpanded = false; requestPriorityChange(level) }
                                )
                            }
                        }
                    }
                }

                if (selectedPriority == PriorityLevel.HIGH) {
                    HighAlertChallengeSelectorCard(selectedType = selectedHighAlertChallenge, palette = palette, onSelect = { selectedHighAlertChallenge = it })
                }

                if (selectedPriority == PriorityLevel.CRITICAL) {
                    CriticalProofModeSelectorCard(selectedMode = selectedCriticalProofMode, palette = palette, onSelect = { selectedCriticalProofMode = it })
                }

                Text("Stop: ${selectedPriority.dismissalRule}", fontSize = 10.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            FormSectionCard(title = "SCHEDULE & TIME", accent = palette.accentPrimary, palette = palette) {
                if (selectedPriority == PriorityLevel.REMINDER) {
                    ReminderLeadSelectorCard(selectedOption = selectedReminderLeadOption, palette = palette, onSelect = { selectedReminderLeadOption = it })
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { scheduleDropdownExpanded = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scheduleOptionTitle(effectiveSchedule), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                    Text(scheduleOptionSubtitle(effectiveSchedule), fontSize = 11.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("▼", color = palette.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        DropdownMenu(expanded = scheduleDropdownExpanded, onDismissRequest = { scheduleDropdownExpanded = false }, modifier = Modifier.background(palette.elevatedSurfaceBg)) {
                            ScheduleType.entries.forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(scheduleOptionTitle(type), color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                    onClick = { selectedSchedule = type; scheduleDropdownExpanded = false }
                                )
                            }
                        }
                    }
                }

                if (effectiveSchedule == ScheduleType.ONE_TIME) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { showTimePickerDialog = true }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), modifier = Modifier.weight(0.95f)) {
                            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                                Text("TIME", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = palette.textSecondary)
                                Text(formattedPickedTime, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = palette.accentPrimary)
                            }
                        }
                        OutlinedButton(
                            onClick = { DatePickerDialog(context, { _, y, m, d -> pickedYear = y; pickedMonth = m; pickedDay = d }, pickedYear, pickedMonth, pickedDay).show() },
                            shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), modifier = Modifier.weight(1.05f)
                        ) {
                            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                                Text("DATE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = palette.textSecondary)
                                Text(formattedPickedDate, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = palette.textPrimary)
                            }
                        }
                    }
                } else if (effectiveSchedule == ScheduleType.HOURLY_RANGE) {
                    OutlinedTextField(value = intervalHours, onValueChange = { intervalHours = sanitizeHourlyIntervalInput(it) }, label = { Text("Repeat Every N Hours (1–12)", fontSize = 11.sp) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { pickingRollingFromTime = true }, modifier = Modifier.weight(1f)) { Text("From: ${formatHourLabel(fromHour)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary) }
                        OutlinedButton(onClick = { pickingRollingFromTime = false }, modifier = Modifier.weight(1f)) { Text("To: ${formatHourLabel(toHour)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary) }
                    }
                } else {
                    OutlinedButton(onClick = { showTimePickerDialog = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Alarm Time: $formattedPickedTime", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("Tap to change", fontSize = 11.sp, color = palette.accentPrimary)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(allDays) { day ->
                            val isSelected = selectedDays.contains(day)
                            FilterChip(selected = isSelected, onClick = { if (isSelected) selectedDays.remove(day) else selectedDays.add(day) }, label = { Text(day, fontSize = 11.sp) })
                        }
                    }
                }
            }

            FormSectionCard(title = "SOUND & SNOOZE", accent = palette.accentPositive, palette = palette) {
                RandomChaseSelectorCard(
                    enabled = isRandomChaseSelected,
                    onToggle = { enabled ->
                        stopPreviewSound()
                        if (enabled) {
                            if (!isRandomChaseSelected) {
                                previousNonRandomSource = ringtoneSource
                            }
                            ringtoneSource = RINGTONE_SOURCE_RANDOM_CHASE
                            audioFileName = "Play random song"
                            playPreviewSound(RINGTONE_SOURCE_RANDOM_CHASE, selectedBundledRes, audioUri)
                        } else {
                            ringtoneSource = previousNonRandomSource
                            audioFileName = when (previousNonRandomSource) {
                                "STORAGE" -> audioUri?.let { "Custom Storage Audio" } ?: defaultBundledLabel
                                "SYSTEM" -> "System Default Alarm"
                                else -> bundledRingtones.firstOrNull { it.rawResName == selectedBundledRes }?.displayName ?: defaultBundledLabel
                            }
                        }
                    }
                )

                if (!isRandomChaseSelected) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { soundDropdownExpanded = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(if (isPreviewPlaying) "♪ $audioFileName (Playing)" else audioFileName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("▼", color = palette.accentPrimary, fontSize = 11.sp)
                            }
                        }
                        DropdownMenu(expanded = soundDropdownExpanded, onDismissRequest = { soundDropdownExpanded = false }, modifier = Modifier.background(palette.elevatedSurfaceBg)) {
                            DropdownMenuItem(text = { Text("Select from Device (MP3 / Audio)", color = palette.accentPrimary, fontWeight = FontWeight.Bold) }, onClick = { soundDropdownExpanded = false; stopPreviewSound(); audioPickerLauncher.launch(arrayOf("audio/*")) })
                            bundledRingtones.forEach { track ->
                                DropdownMenuItem(text = { Text(track.displayName, color = palette.textPrimary) }, onClick = { soundDropdownExpanded = false; ringtoneSource = "BUNDLED"; previousNonRandomSource = "BUNDLED"; selectedBundledRes = track.rawResName; audioFileName = track.displayName; playPreviewSound("BUNDLED", track.rawResName, audioUri) })
                            }
                            DropdownMenuItem(text = { Text("System Default Alarm", color = palette.textSecondary) }, onClick = { soundDropdownExpanded = false; ringtoneSource = "SYSTEM"; previousNonRandomSource = "SYSTEM"; audioFileName = "System Default Alarm"; playPreviewSound("SYSTEM", selectedBundledRes, audioUri) })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    snoozePresets.forEach { (label, mins) ->
                        FilterChip(selected = selectedSnoozeMins == mins, onClick = { selectedSnoozeMins = mins; customSnoozeText = mins.toString() }, label = { Text(label, fontSize = 11.sp) })
                    }
                    OutlinedTextField(value = customSnoozeText, onValueChange = { customSnoozeText = sanitizePositiveIntInput(it) }, label = { Text("Mins", fontSize = 10.sp) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }

            FormSectionCard(title = "CHECKLIST & NOTES", accent = palette.accentPrimary, palette = palette) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newTodoText, onValueChange = { newTodoText = it }, label = { Text("Add subtask", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { if (newTodoText.isNotBlank()) { todoList.add(TodoItem(text = newTodoText.trim())); newTodoText = "" } }) { Text("Add", fontSize = 12.sp) }
                }
                todoList.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("• ${item.text}", color = palette.textPrimary, fontSize = 12.sp)
                        TextButton(onClick = { todoList.remove(item) }) { Text("Remove", color = palette.accentDanger, fontSize = 11.sp) }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Optional notes...", fontSize = 11.sp) }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
            }

            Button(onClick = { submitForm() }, colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary, contentColor = palette.onAccentPrimary), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(46.dp)) {
                Text("SAVE REMINDER", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
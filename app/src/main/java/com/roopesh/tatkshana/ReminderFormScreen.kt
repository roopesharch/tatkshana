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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateMapOf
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
    SPECIFIC_DAY(
        label = "Specific Day",
        subtitle = "Runs on one date you pick from the calendar"
    ),
    SPECIFIED_DAYS(
        label = "Specified Days",
        subtitle = "Runs on selected weekdays (optionally from a chosen date)"
    ),
    FULL_MONTH(
        label = "Full Month",
        subtitle = "Runs every day across a chosen month & year"
    ),
    FULL_YEAR(
        label = "Full Year",
        subtitle = "Runs through December 31 of a chosen year"
    )
}

enum class RecurringPatternMode(val label: String, val hint: String) {
    WEEKDAY_PRESETS(
        label = "Weekday Pattern",
        hint = "Quick presets or pick individual Mon–Sun days"
    ),
    RANDOM_CALENDAR(
        label = "Random / Custom Calendar",
        hint = "Open calendar to tap custom or random dates"
    ),
    YEAR_MONTHLY_DAYS(
        label = "Year & Month Day Pattern",
        hint = "Pick specific day numbers for each month across a full year"
    )
}

private data class ReminderLeadUiMeta(
    val headline: String,
    val badges: List<String>
)

private fun reminderLeadUiMeta(option: ReminderLeadOption): ReminderLeadUiMeta {
    return when (option) {
        ReminderLeadOption.MORNING_9AM_30M_5M -> ReminderLeadUiMeta(
            headline = "Morning + Final Countdown",
            badges = listOf("9:00 AM", "30m before", "5m before")
        )
        ReminderLeadOption.ONE_HOUR_AND_5M -> ReminderLeadUiMeta(
            headline = "Short Pre-Event Heads-Up",
            badges = listOf("1h before", "5m before")
        )
        ReminderLeadOption.TWENTY_FOUR_HOURS_BEFORE -> ReminderLeadUiMeta(
            headline = "Day-Before Notice",
            badges = listOf("24h before")
        )
        ReminderLeadOption.ONE_WEEK_BEFORE -> ReminderLeadUiMeta(
            headline = "Week-Ahead Notice",
            badges = listOf("1 week before")
        )
        ReminderLeadOption.ALL_OF_IT -> ReminderLeadUiMeta(
            headline = "Full Alert Sequence",
            badges = listOf("1 wk", "24h", "9:00 AM", "1h", "30m", "5m before")
        )
        ReminderLeadOption.MEETING_AUTO_SCHEDULE -> ReminderLeadUiMeta(
            headline = "Meeting Prep Schedule",
            badges = listOf("24h notif", "12h", "1h", "5m before")
        )
        ReminderLeadOption.EVENT_AUTO_SCHEDULE -> ReminderLeadUiMeta(
            headline = "Event Prep Schedule",
            badges = listOf("12h notif", "1h", "5m before")
        )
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
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "BEFORE-EVENT ALERTS",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.accentPrimary,
                    maxLines = 1
                )
                Text(
                    text = "Choose how you get notified beforehand",
                    fontSize = 11.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = palette.elevatedSurfaceBg,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.border(1.dp, palette.accentPrimary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            ) {
                Text(
                    text = selectedOption.shortSummary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.accentPrimary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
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
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(11.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette.accentPrimary)
                        )
                        Text(
                            text = selectedMeta.headline,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (expanded) "Done ▲" else "Change ▼",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.accentPrimary,
                        softWrap = false
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    selectedMeta.badges.forEach { badge ->
                        Surface(
                            color = palette.chipUnselectedBg,
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier.border(1.dp, palette.borderSubtleColor, RoundedCornerShape(7.dp))
                        ) {
                            Text(
                                text = badge,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ReminderLeadOption.entries.forEach { option ->
                    val isSelected = option == selectedOption
                    val meta = reminderLeadUiMeta(option)
                    Surface(
                        color = if (isSelected) palette.accentPrimary.copy(alpha = 0.14f) else palette.cardBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) palette.accentPrimary else palette.borderSubtleColor,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                onSelect(option)
                                expanded = false
                            }
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .border(
                                                1.5.dp,
                                                if (isSelected) palette.accentPrimary else palette.textMuted,
                                                CircleShape
                                            )
                                    ) {
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(palette.accentPrimary)
                                            )
                                        }
                                    }
                                    Text(
                                        text = meta.headline,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) palette.accentPrimary else palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "ACTIVE",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = palette.accentPositive,
                                        softWrap = false
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(start = 22.dp)
                            ) {
                                meta.badges.forEach { badge ->
                                    Surface(
                                        color = palette.subtleBoxBg,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = badge,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.textSecondary,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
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
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, palette.borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = accent
                )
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
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, safeHour)
        set(Calendar.MINUTE, 0)
    }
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

private fun sanitizePositiveIntInput(raw: String, maxDigits: Int = 4): String {
    return raw.filter { it.isDigit() }.take(maxDigits)
}

private fun startOfDayMillis(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, dayOfMonth)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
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
    val nowCal = remember { Calendar.getInstance() }
    val defaultYear = nowCal.get(Calendar.YEAR)
    val defaultMonth = nowCal.get(Calendar.MONTH)

    var title by remember { mutableStateOf(existingTask?.title ?: "") }
    var notes by remember { mutableStateOf(existingTask?.notes ?: "") }
    var selectedPriority by remember { mutableStateOf(existingTask?.priority ?: PriorityLevel.ALARM) }
    var selectedReminderLeadOption by remember {
        mutableStateOf(ReminderLeadOption.fromId(existingTask?.reminderLeadOptionId))
    }
    var priorityDropdownExpanded by remember { mutableStateOf(false) }

    val initialRawSchedule = existingTask?.scheduleType ?: ScheduleType.ONE_TIME
    var selectedSchedule by remember {
        mutableStateOf(
            if (selectedPriority == PriorityLevel.REMINDER) ScheduleType.ONE_TIME else initialRawSchedule
        )
    }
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
        onCameraDeniedMessage = { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    )

    val effectiveSchedule = if (selectedPriority == PriorityLevel.REMINDER) {
        ScheduleType.ONE_TIME
    } else {
        selectedSchedule
    }

    var recurringPatternMode by remember { mutableStateOf(RecurringPatternMode.WEEKDAY_PRESETS) }
    var patternDropdownExpanded by remember { mutableStateOf(false) }

    val randomCalendarKeys = remember { mutableStateListOf<Long>() }
    var showRandomCalendarDialog by remember { mutableStateOf(false) }

    val monthDayPatternMap = remember {
        mutableStateMapOf<Int, Set<Int>>().apply {
            for (m in 0..11) {
                put(m, emptySet())
            }
        }
    }
    var activePatternMonthIdx by remember { mutableIntStateOf(defaultMonth.coerceIn(0, 11)) }

    var hourlyPeriod by remember { mutableStateOf(HourlyPeriodOption.SPECIFIC_DAY) }
    var hourlyPeriodDropdownExpanded by remember { mutableStateOf(false) }
    var hourlyUseStartDate by remember { mutableStateOf(false) }

    val initialCal = remember {
        Calendar.getInstance().apply {
            if (existingTask != null && existingTask.triggerTimeMillis > System.currentTimeMillis()) {
                timeInMillis = existingTask.triggerTimeMillis
            } else if (initialTriggerMillis != null) {
                timeInMillis = initialTriggerMillis
            } else {
                add(Calendar.MINUTE, 1)
            }
        }
    }
    var pickedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var pickedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var pickedDay by remember { mutableIntStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var pickedHour by remember { mutableIntStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var pickedMinute by remember { mutableIntStateOf(initialCal.get(Calendar.MINUTE)) }
    var showTimePickerDialog by remember { mutableStateOf(false) }

    var selectedMonthIdx by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH).coerceIn(0, 11)) }
    var monthDropdownExpanded by remember { mutableStateOf(false) }

    var selectedYearValue by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR).coerceAtLeast(defaultYear)) }
    var yearDropdownExpanded by remember { mutableStateOf(false) }

    val monthsShort = remember {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
    val monthsOfYear = remember {
        listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
    }
    val selectableYears = remember(defaultYear) {
        (defaultYear..(defaultYear + 10)).toList()
    }

    val formattedPickedTime = remember(pickedHour, pickedMinute) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, pickedHour)
            set(Calendar.MINUTE, pickedMinute)
        }
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    val formattedPickedDate = remember(pickedYear, pickedMonth, pickedDay) {
        val cal = Calendar.getInstance().apply {
            set(pickedYear, pickedMonth, pickedDay)
        }
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    if (showTimePickerDialog) {
        FreshTimePickerSheet(
            initialHour24 = pickedHour,
            initialMinute = pickedMinute,
            onDismiss = { showTimePickerDialog = false },
            onConfirm = { h, min ->
                pickedHour = h
                pickedMinute = min
                showTimePickerDialog = false
            }
        )
    }

    if (showRandomCalendarDialog) {
        RandomCalendarPatternDialog(
            initialYear = selectedYearValue,
            initialMonth = selectedMonthIdx,
            initialPickedKeys = randomCalendarKeys.toSet(),
            onDismiss = { showRandomCalendarDialog = false },
            onConfirm = { updatedKeys ->
                randomCalendarKeys.clear()
                randomCalendarKeys.addAll(updatedKeys.sorted())
                showRandomCalendarDialog = false
            }
        )
    }

    var intervalHours by remember {
        mutableStateOf(
            sanitizeHourlyIntervalInput((existingTask?.intervalHours ?: 1).toString()).ifEmpty { "1" }
        )
    }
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
            onConfirm = { h, _ ->
                if (isFrom) fromHour = h.coerceIn(0, 23) else toHour = h.coerceIn(0, 23)
                pickingRollingFromTime = null
            }
        )
    }

    val allDays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val selectedDays = remember {
        mutableStateListOf<String>().apply {
            addAll(existingTask?.recurringDays ?: listOf("Mon", "Wed", "Fri"))
        }
    }

    fun applyDayPreset(presetDays: List<String>) {
        selectedDays.clear()
        selectedDays.addAll(presetDays)
    }

    val defaultBundled = bundledRingtones.firstOrNull()?.rawResName ?: "tatkshana_default"
    val defaultBundledLabel = bundledRingtones.firstOrNull()?.displayName ?: "Tatkshana Default Ringtone"

    var ringtoneSource by remember { mutableStateOf(existingTask?.ringtoneSource ?: "BUNDLED") }
    var selectedBundledRes by remember { mutableStateOf(existingTask?.bundledResName ?: defaultBundled) }
    var audioUri by remember { mutableStateOf(existingTask?.audioUri) }
    var audioFileName by remember {
        mutableStateOf(existingTask?.audioFileName ?: defaultBundledLabel)
    }
    var soundDropdownExpanded by remember { mutableStateOf(false) }

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    fun stopPreviewSound() {
        try {
            previewPlayer?.stop()
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
        isPreviewPlaying = false
    }

    fun playPreviewSound(source: String, bundledName: String, customUriString: String?) {
        stopPreviewSound()

        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val bundledUri = BundledRingtones.resolveUri(context, bundledName)
        val uriToPlay: Uri = when (source) {
            "STORAGE" -> if (!customUriString.isNullOrBlank()) Uri.parse(customUriString) else (bundledUri ?: defaultUri)
            "BUNDLED" -> bundledUri ?: defaultUri
            else -> defaultUri
        } ?: return

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uriToPlay)
                isLooping = false
                setOnCompletionListener {
                    stopPreviewSound()
                }
                prepare()
                start()
            }
            previewPlayer = player
            isPreviewPlaying = true
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Unable to preview this sound track (missing raw file or audio format)",
                Toast.LENGTH_SHORT
            ).show()
            stopPreviewSound()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopPreviewSound()
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            val newSource = "STORAGE"
            val newUriString = uri.toString()
            var name = "Custom Storage Audio"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) {
                    name = cursor.getString(nameIndex)
                }
            }
            ringtoneSource = newSource
            audioUri = newUriString
            audioFileName = name
            playPreviewSound(newSource, selectedBundledRes, newUriString)
        }
    }

    val snoozePresets = listOf("5m" to 5, "15m" to 15, "1h" to 60, "1d" to 1440)
    var selectedSnoozeMins by remember { mutableIntStateOf(existingTask?.snoozeMinutes ?: 5) }
    var customSnoozeText by remember {
        mutableStateOf(
            sanitizePositiveIntInput((existingTask?.snoozeMinutes ?: 5).toString()).ifEmpty { "5" }
        )
    }

    var newTodoText by remember { mutableStateOf("") }
    val todoList = remember {
        mutableStateListOf<TodoItem>().apply {
            addAll(existingTask?.todos ?: emptyList())
        }
    }

    fun submitForm() {
        stopPreviewSound()
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            Toast.makeText(context, "Please enter a Reminder Title first", Toast.LENGTH_SHORT).show()
            return
        }

        val activeSchedule = if (selectedPriority == PriorityLevel.REMINDER) {
            ScheduleType.ONE_TIME
        } else {
            selectedSchedule
        }

        val nowMillis = System.currentTimeMillis()
        val currentCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayStartMillis = startOfDayMillis(
            currentCal.get(Calendar.YEAR),
            currentCal.get(Calendar.MONTH),
            currentCal.get(Calendar.DAY_OF_MONTH)
        )

        val stepHours = intervalHours.toIntOrNull()?.coerceIn(1, 12) ?: 1
        intervalHours = stepHours.toString()
        val safeFromHour = fromHour.coerceIn(0, 23)
        val safeToHour = toHour.coerceIn(0, 23)

        if (activeSchedule == ScheduleType.ONE_TIME) {
            val pickedDayStart = startOfDayMillis(pickedYear, pickedMonth, pickedDay)
            val chosenCal = Calendar.getInstance().apply {
                set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (pickedDayStart < todayStartMillis) {
                Toast.makeText(
                    context,
                    "Can't set one for a past date",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            if (chosenCal.timeInMillis <= nowMillis) {
                Toast.makeText(
                    context,
                    "Can't set one for a past time",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
        } else if (activeSchedule == ScheduleType.HOURLY_RANGE) {
            when (hourlyPeriod) {
                HourlyPeriodOption.SPECIFIC_DAY -> {
                    val pickedDayStart = startOfDayMillis(pickedYear, pickedMonth, pickedDay)
                    if (pickedDayStart < todayStartMillis) {
                        Toast.makeText(
                            context,
                            "Can't set one for a past date",
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }
                }
                HourlyPeriodOption.SPECIFIED_DAYS -> {
                    if (hourlyUseStartDate) {
                        val pickedDayStart = startOfDayMillis(pickedYear, pickedMonth, pickedDay)
                        if (pickedDayStart < todayStartMillis) {
                            Toast.makeText(
                                context,
                                "Can't set one for a past date",
                                Toast.LENGTH_SHORT
                            ).show()
                            return
                        }
                    }
                }
                HourlyPeriodOption.FULL_MONTH -> {
                    val monthEndCal = Calendar.getInstance().apply {
                        set(Calendar.YEAR, selectedYearValue)
                        set(Calendar.MONTH, selectedMonthIdx)
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }
                    if (monthEndCal.timeInMillis < nowMillis) {
                        Toast.makeText(
                            context,
                            "Can't set one for a past date",
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }
                }
                HourlyPeriodOption.FULL_YEAR -> {
                    if (selectedYearValue < currentCal.get(Calendar.YEAR)) {
                        Toast.makeText(
                            context,
                            "Can't set one for a past date",
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }
                }
            }
        }

        val cal = Calendar.getInstance().apply {
            when (activeSchedule) {
                ScheduleType.ONE_TIME -> {
                    set(pickedYear, pickedMonth, pickedDay, pickedHour, pickedMinute, 0)
                }
                ScheduleType.HOURLY_RANGE -> {
                    when (hourlyPeriod) {
                        HourlyPeriodOption.SPECIFIC_DAY -> {
                            set(pickedYear, pickedMonth, pickedDay, safeFromHour, 0, 0)
                        }
                        HourlyPeriodOption.SPECIFIED_DAYS -> {
                            if (hourlyUseStartDate) {
                                set(pickedYear, pickedMonth, pickedDay, safeFromHour, 0, 0)
                            } else {
                                set(Calendar.HOUR_OF_DAY, safeFromHour)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                            }
                        }
                        HourlyPeriodOption.FULL_MONTH -> {
                            set(Calendar.YEAR, selectedYearValue)
                            set(Calendar.MONTH, selectedMonthIdx)
                            val startDay = if (selectedYearValue == defaultYear && selectedMonthIdx == defaultMonth) {
                                nowCal.get(Calendar.DAY_OF_MONTH)
                            } else {
                                1
                            }
                            set(Calendar.DAY_OF_MONTH, startDay)
                            set(Calendar.HOUR_OF_DAY, safeFromHour)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }
                        HourlyPeriodOption.FULL_YEAR -> {
                            set(Calendar.YEAR, selectedYearValue)
                            val startMonth = if (selectedYearValue == defaultYear) defaultMonth else Calendar.JANUARY
                            val startDay = if (selectedYearValue == defaultYear) nowCal.get(Calendar.DAY_OF_MONTH) else 1
                            set(Calendar.MONTH, startMonth)
                            set(Calendar.DAY_OF_MONTH, startDay)
                            set(Calendar.HOUR_OF_DAY, safeFromHour)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }
                    }
                }
                ScheduleType.RECURRING_DAYS -> {
                    when (recurringPatternMode) {
                        RecurringPatternMode.WEEKDAY_PRESETS -> {
                            set(Calendar.HOUR_OF_DAY, pickedHour)
                            set(Calendar.MINUTE, pickedMinute)
                            set(Calendar.SECOND, 0)
                        }
                        RecurringPatternMode.RANDOM_CALENDAR -> {
                            val firstKey = randomCalendarKeys.minOrNull()
                            if (firstKey != null) {
                                val y = (firstKey / 10_000L).toInt()
                                val m = ((firstKey % 10_000L) / 100L).toInt() - 1
                                val d = (firstKey % 100L).toInt()
                                set(y, m.coerceIn(0, 11), d.coerceIn(1, 31), pickedHour, pickedMinute, 0)
                            } else {
                                set(Calendar.HOUR_OF_DAY, pickedHour)
                                set(Calendar.MINUTE, pickedMinute)
                                set(Calendar.SECOND, 0)
                            }
                        }
                        RecurringPatternMode.YEAR_MONTHLY_DAYS -> {
                            set(Calendar.YEAR, selectedYearValue)
                            val firstMonthWithDays = (0..11).firstOrNull { !monthDayPatternMap[it].isNullOrEmpty() }
                                ?: activePatternMonthIdx
                            val firstDay = monthDayPatternMap[firstMonthWithDays]?.minOrNull() ?: 1
                            set(Calendar.MONTH, firstMonthWithDays)
                            set(Calendar.DAY_OF_MONTH, firstDay)
                            set(Calendar.HOUR_OF_DAY, pickedHour)
                            set(Calendar.MINUTE, pickedMinute)
                            set(Calendar.SECOND, 0)
                        }
                    }
                }
            }
            set(Calendar.MILLISECOND, 0)
        }

        val targetMillis = cal.timeInMillis

        val endMillis = when (activeSchedule) {
            ScheduleType.ONE_TIME -> targetMillis
            ScheduleType.HOURLY_RANGE -> when (hourlyPeriod) {
                HourlyPeriodOption.SPECIFIC_DAY -> {
                    Calendar.getInstance().apply {
                        timeInMillis = targetMillis
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }.timeInMillis
                }
                HourlyPeriodOption.SPECIFIED_DAYS -> {
                    System.currentTimeMillis() + 365L * 86_400_000L
                }
                HourlyPeriodOption.FULL_MONTH -> {
                    Calendar.getInstance().apply {
                        set(Calendar.YEAR, selectedYearValue)
                        set(Calendar.MONTH, selectedMonthIdx)
                        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }.timeInMillis
                }
                HourlyPeriodOption.FULL_YEAR -> {
                    Calendar.getInstance().apply {
                        set(Calendar.YEAR, selectedYearValue)
                        set(Calendar.MONTH, Calendar.DECEMBER)
                        set(Calendar.DAY_OF_MONTH, 31)
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }.timeInMillis
                }
            }
            ScheduleType.RECURRING_DAYS -> when (recurringPatternMode) {
                RecurringPatternMode.WEEKDAY_PRESETS -> {
                    System.currentTimeMillis() + 365L * 86_400_000L
                }
                RecurringPatternMode.RANDOM_CALENDAR -> {
                    val lastKey = randomCalendarKeys.maxOrNull()
                    if (lastKey != null) {
                        val y = (lastKey / 10_000L).toInt()
                        val m = ((lastKey % 10_000L) / 100L).toInt() - 1
                        val d = (lastKey % 100L).toInt()
                        Calendar.getInstance().apply {
                            set(y, m.coerceIn(0, 11), d.coerceIn(1, 31), 23, 59, 59)
                            set(Calendar.MILLISECOND, 999)
                        }.timeInMillis
                    } else {
                        System.currentTimeMillis() + 365L * 86_400_000L
                    }
                }
                RecurringPatternMode.YEAR_MONTHLY_DAYS -> {
                    Calendar.getInstance().apply {
                        set(Calendar.YEAR, selectedYearValue)
                        set(Calendar.MONTH, Calendar.DECEMBER)
                        set(Calendar.DAY_OF_MONTH, 31)
                        set(Calendar.HOUR_OF_DAY, 23)
                        set(Calendar.MINUTE, 59)
                        set(Calendar.SECOND, 59)
                        set(Calendar.MILLISECOND, 999)
                    }.timeInMillis
                }
            }
        }

        val daysCount = ((endMillis - System.currentTimeMillis()).coerceAtLeast(86_400_000L) / 86_400_000L)
            .toInt()
            .coerceAtLeast(1)
        val finalSnooze = customSnoozeText.toIntOrNull()?.coerceAtLeast(1) ?: selectedSnoozeMins

        val effectiveDaysForHourly = when (hourlyPeriod) {
            HourlyPeriodOption.SPECIFIED_DAYS -> if (selectedDays.isEmpty()) allDays else selectedDays.toList()
            else -> allDays
        }

        val effectiveRecurringDays = if (selectedDays.isEmpty()) allDays else selectedDays.toList()

        val draft = ReminderTask(
            id = existingTask?.id ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            notes = notes.trim(),
            priority = selectedPriority,
            scheduleType = activeSchedule,
            reminderLeadOptionId = selectedReminderLeadOption.id,
            triggerTimeMillis = targetMillis,
            intervalHours = stepHours,
            durationDays = daysCount,
            endDateMillis = endMillis,
            activeStartHour = safeFromHour,
            activeEndHour = safeToHour,
            recurringDays = if (activeSchedule == ScheduleType.HOURLY_RANGE) {
                effectiveDaysForHourly
            } else {
                effectiveRecurringDays
            },
            hourOfDay = if (activeSchedule == ScheduleType.HOURLY_RANGE) safeFromHour else pickedHour,
            minuteOfHour = if (activeSchedule == ScheduleType.HOURLY_RANGE) 0 else pickedMinute,
            ringtoneSource = ringtoneSource,
            bundledResName = selectedBundledRes,
            audioUri = audioUri,
            audioFileName = audioFileName,
            snoozeMinutes = finalSnooze,
            todos = todoList.toList(),
            isEnabled = true,
            lastGrade = existingTask?.lastGrade,
            futureRemindersDisabled = false
        )

        val computedNext = AlarmScheduler.computeNextTriggerMillis(draft)
        val finalTask = draft.copy(
            triggerTimeMillis = when (activeSchedule) {
                ScheduleType.ONE_TIME -> targetMillis
                else -> computedNext ?: targetMillis
            }
        )
        onSave(finalTask)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.topBarBg,
                    titleContentColor = palette.textPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TatkshanaBrandBadge(sizeDp = 28)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (existingTask == null) "New Reminder" else "Edit Reminder",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopPreviewSound()
                            onBack()
                        }
                    ) {
                        Text("←", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = palette.accentPrimary)
                    }
                },
                actions = {
                    Button(
                        onClick = { submitForm() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentPrimary,
                            contentColor = palette.onAccentPrimary
                        ),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title *", fontSize = 11.sp) },
                        placeholder = { Text("Drink water / Check", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1.35f)
                    )

                    Box(modifier = Modifier.weight(0.95f)) {
                        OutlinedButton(
                            onClick = { priorityDropdownExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = selectedPriority.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = priorityAccentColor(selectedPriority, palette),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "▼",
                                    color = priorityAccentColor(selectedPriority, palette),
                                    fontSize = 10.sp
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = priorityDropdownExpanded,
                            onDismissRequest = { priorityDropdownExpanded = false },
                            modifier = Modifier.background(palette.elevatedSurfaceBg)
                        ) {
                            PriorityLevel.entries.forEach { level ->
                                val levelColor = priorityAccentColor(level, palette)
                                val isSelected = selectedPriority == level
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = level.label,
                                                color = if (isSelected) levelColor else palette.textPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = level.dismissalRule,
                                                color = palette.textSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    onClick = {
                                        priorityDropdownExpanded = false
                                        requestPriorityChange(level)
                                    }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Stop: ${selectedPriority.dismissalRule}",
                    fontSize = 10.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FormSectionCard(title = "SCHEDULE & TIME", accent = palette.accentPrimary, palette = palette) {
                if (selectedPriority == PriorityLevel.REMINDER) {
                    Surface(
                        color = palette.subtleBoxBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = "Reminder is set for a specific date & time (use Alarm for every N hours or weekly repeats).",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { scheduleDropdownExpanded = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = scheduleOptionTitle(effectiveSchedule),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.textPrimary
                                    )
                                    Text(
                                        text = scheduleOptionSubtitle(effectiveSchedule),
                                        fontSize = 11.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("▼", color = palette.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }

                        DropdownMenu(
                            expanded = scheduleDropdownExpanded,
                            onDismissRequest = { scheduleDropdownExpanded = false },
                            modifier = Modifier.background(palette.elevatedSurfaceBg)
                        ) {
                            ScheduleType.entries.forEach { type ->
                                val isSelected = effectiveSchedule == type
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = scheduleOptionTitle(type),
                                                color = if (isSelected) palette.accentPrimary else palette.textPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = scheduleOptionSubtitle(type),
                                                color = palette.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedSchedule = type
                                        scheduleDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedPriority == PriorityLevel.REMINDER) {
                    ReminderLeadSelectorCard(
                        selectedOption = selectedReminderLeadOption,
                        palette = palette,
                        onSelect = { selectedReminderLeadOption = it }
                    )
                }

                if (effectiveSchedule == ScheduleType.ONE_TIME) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { showTimePickerDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.Start,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "TIME",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formattedPickedTime,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.accentPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        pickedYear = y
                                        pickedMonth = m
                                        pickedDay = d
                                    },
                                    pickedYear,
                                    pickedMonth,
                                    pickedDay
                                ).show()
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1.05f)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.Start,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "DATE",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formattedPickedDate,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else if (effectiveSchedule == ScheduleType.RECURRING_DAYS) {
                    OutlinedButton(
                        onClick = { showTimePickerDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Alarm Time: $formattedPickedTime",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                softWrap = false,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tap to change",
                                fontSize = 11.sp,
                                color = palette.accentPrimary,
                                softWrap = false,
                                maxLines = 1
                            )
                        }
                    }
                }

                when (effectiveSchedule) {
                    ScheduleType.ONE_TIME -> Unit

                    ScheduleType.HOURLY_RANGE -> {
                        val stepVal = intervalHours.toIntOrNull()?.coerceIn(1, 12) ?: 1

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = intervalHours,
                                onValueChange = { input ->
                                    intervalHours = sanitizeHourlyIntervalInput(input)
                                },
                                label = { Text("Repeat Every N Hours (1–12)", fontSize = 11.sp) },
                                placeholder = { Text("1 to 12", fontSize = 11.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    onClick = { pickingRollingFromTime = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "From: ${formatHourLabel(fromHour)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentPrimary,
                                        softWrap = false,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { pickingRollingFromTime = false },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "To: ${formatHourLabel(toHour)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentPrimary,
                                        softWrap = false,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { hourlyPeriodDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Schedule Span: ${hourlyPeriod.label}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = hourlyPeriod.subtitle,
                                            fontSize = 11.sp,
                                            color = palette.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("▼", color = palette.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }

                            DropdownMenu(
                                expanded = hourlyPeriodDropdownExpanded,
                                onDismissRequest = { hourlyPeriodDropdownExpanded = false },
                                modifier = Modifier.background(palette.elevatedSurfaceBg)
                            ) {
                                HourlyPeriodOption.entries.forEach { period ->
                                    val isChosen = hourlyPeriod == period
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = period.label,
                                                    color = if (isChosen) palette.accentPrimary else palette.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = period.subtitle,
                                                    color = palette.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        },
                                        onClick = {
                                            hourlyPeriod = period
                                            hourlyPeriodDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        when (hourlyPeriod) {
                            HourlyPeriodOption.SPECIFIC_DAY -> {
                                OutlinedButton(
                                    onClick = {
                                        DatePickerDialog(
                                            context,
                                            { _, y, m, d ->
                                                pickedYear = y
                                                pickedMonth = m
                                                pickedDay = d
                                            },
                                            pickedYear,
                                            pickedMonth,
                                            pickedDay
                                        ).show()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Pick Date: $formattedPickedDate",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.accentPrimary,
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                }
                            }

                            HourlyPeriodOption.SPECIFIED_DAYS -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(allDays) { day ->
                                        val isSelected = selectedDays.contains(day)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                if (isSelected) selectedDays.remove(day) else selectedDays.add(day)
                                            },
                                            label = { Text(day, fontSize = 11.sp, softWrap = false) }
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { hourlyUseStartDate = !hourlyUseStartDate }
                                    ) {
                                        Checkbox(
                                            checked = hourlyUseStartDate,
                                            onCheckedChange = { hourlyUseStartDate = it }
                                        )
                                        Text(
                                            text = "Start from specific date",
                                            color = palette.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }

                                    if (hourlyUseStartDate) {
                                        OutlinedButton(
                                            onClick = {
                                                DatePickerDialog(
                                                    context,
                                                    { _, y, m, d ->
                                                        pickedYear = y
                                                        pickedMonth = m
                                                        pickedDay = d
                                                    },
                                                    pickedYear,
                                                    pickedMonth,
                                                    pickedDay
                                                ).show()
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = formattedPickedDate,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                softWrap = false,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            HourlyPeriodOption.FULL_MONTH -> {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(modifier = Modifier.weight(1.3f)) {
                                        OutlinedButton(
                                            onClick = { monthDropdownExpanded = true },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = monthsOfYear[selectedMonthIdx],
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.accentPrimary,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text("▼", color = palette.accentPrimary, fontSize = 11.sp)
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = monthDropdownExpanded,
                                            onDismissRequest = { monthDropdownExpanded = false },
                                            modifier = Modifier.background(palette.elevatedSurfaceBg)
                                        ) {
                                            monthsOfYear.forEachIndexed { idx, monthName ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = monthName,
                                                            color = if (idx == selectedMonthIdx) palette.accentPrimary else palette.textPrimary,
                                                            fontWeight = if (idx == selectedMonthIdx) FontWeight.Bold else FontWeight.Normal,
                                                            fontSize = 12.sp
                                                        )
                                                    },
                                                    onClick = {
                                                        selectedMonthIdx = idx
                                                        monthDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = { yearDropdownExpanded = true },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "Year: $selectedYearValue",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = palette.accentSecondary,
                                                    softWrap = false,
                                                    maxLines = 1
                                                )
                                                Text("▼", color = palette.accentSecondary, fontSize = 11.sp)
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = yearDropdownExpanded,
                                            onDismissRequest = { yearDropdownExpanded = false },
                                            modifier = Modifier.background(palette.elevatedSurfaceBg)
                                        ) {
                                            selectableYears.forEach { yr ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = yr.toString(),
                                                            color = if (yr == selectedYearValue) palette.accentSecondary else palette.textPrimary,
                                                            fontWeight = if (yr == selectedYearValue) FontWeight.Bold else FontWeight.Normal,
                                                            fontSize = 12.sp
                                                        )
                                                    },
                                                    onClick = {
                                                        selectedYearValue = yr
                                                        yearDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HourlyPeriodOption.FULL_YEAR -> {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { yearDropdownExpanded = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Full Year: $selectedYearValue",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.accentSecondary,
                                                softWrap = false,
                                                maxLines = 1
                                            )
                                            Text("▼", color = palette.accentSecondary, fontSize = 11.sp)
                                        }
                                    }

                                    DropdownMenu(
                                        expanded = yearDropdownExpanded,
                                        onDismissRequest = { yearDropdownExpanded = false },
                                        modifier = Modifier.background(palette.elevatedSurfaceBg)
                                    ) {
                                        selectableYears.forEach { yr ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = yr.toString(),
                                                        color = if (yr == selectedYearValue) palette.accentSecondary else palette.textPrimary,
                                                        fontWeight = if (yr == selectedYearValue) FontWeight.Bold else FontWeight.Normal,
                                                        fontSize = 12.sp
                                                    )
                                                },
                                                onClick = {
                                                    selectedYearValue = yr
                                                    yearDropdownExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val spanSummary = when (hourlyPeriod) {
                            HourlyPeriodOption.SPECIFIC_DAY -> "on $formattedPickedDate"
                            HourlyPeriodOption.SPECIFIED_DAYS -> {
                                val daysLabel = if (selectedDays.isEmpty()) "every day" else selectedDays.joinToString(", ")
                                if (hourlyUseStartDate) "on $daysLabel from $formattedPickedDate" else "on $daysLabel"
                            }
                            HourlyPeriodOption.FULL_MONTH -> "throughout ${monthsOfYear[selectedMonthIdx]} $selectedYearValue"
                            HourlyPeriodOption.FULL_YEAR -> "throughout $selectedYearValue"
                        }
                        Surface(
                            color = palette.subtleBoxBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = "Rings every $stepVal hr(s) from ${formatHourLabel(fromHour)} to ${formatHourLabel(toHour)} $spanSummary",
                                color = palette.accentPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    ScheduleType.RECURRING_DAYS -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri")
                            val weekends = listOf("Sat", "Sun")
                            val isWeekdays = selectedDays.toSet() == weekdays.toSet()
                            val isWeekends = selectedDays.toSet() == weekends.toSet()
                            val isAllDays = selectedDays.toSet() == allDays.toSet()

                            FilterChip(
                                selected = isWeekdays,
                                onClick = {
                                    recurringPatternMode = RecurringPatternMode.WEEKDAY_PRESETS
                                    applyDayPreset(weekdays)
                                },
                                label = { Text("Weekdays", fontSize = 11.sp, softWrap = false) }
                            )
                            FilterChip(
                                selected = isWeekends,
                                onClick = {
                                    recurringPatternMode = RecurringPatternMode.WEEKDAY_PRESETS
                                    applyDayPreset(weekends)
                                },
                                label = { Text("Weekends", fontSize = 11.sp, softWrap = false) }
                            )
                            FilterChip(
                                selected = isAllDays,
                                onClick = {
                                    recurringPatternMode = RecurringPatternMode.WEEKDAY_PRESETS
                                    applyDayPreset(allDays)
                                },
                                label = { Text("Every Day", fontSize = 11.sp, softWrap = false) }
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(allDays) { day ->
                                val isSelected = selectedDays.contains(day)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        if (isSelected) selectedDays.remove(day) else selectedDays.add(day)
                                    },
                                    label = { Text(day, fontSize = 11.sp, softWrap = false) }
                                )
                            }
                        }

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { patternDropdownExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Pattern Mode: ${recurringPatternMode.label}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = palette.textPrimary
                                        )
                                        Text(
                                            text = recurringPatternMode.hint,
                                            fontSize = 11.sp,
                                            color = palette.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("▼", color = palette.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }

                            DropdownMenu(
                                expanded = patternDropdownExpanded,
                                onDismissRequest = { patternDropdownExpanded = false },
                                modifier = Modifier.background(palette.elevatedSurfaceBg)
                            ) {
                                RecurringPatternMode.entries.forEach { mode ->
                                    val isChosen = recurringPatternMode == mode
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = mode.label,
                                                    color = if (isChosen) palette.accentPrimary else palette.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = mode.hint,
                                                    color = palette.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        },
                                        onClick = {
                                            recurringPatternMode = mode
                                            patternDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        when (recurringPatternMode) {
                            RecurringPatternMode.WEEKDAY_PRESETS -> {
                                val summaryDays = if (selectedDays.isEmpty()) "Every Day" else selectedDays.joinToString(", ")
                                Surface(
                                    color = palette.subtleBoxBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(10.dp))
                                ) {
                                    Text(
                                        text = "Rings at $formattedPickedTime on $summaryDays",
                                        color = palette.accentPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            RecurringPatternMode.RANDOM_CALENDAR -> {
                                Button(
                                    onClick = { showRandomCalendarDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.subtleBoxBg,
                                        contentColor = palette.accentPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.accentPrimary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                ) {
                                    Text(
                                        text = if (randomCalendarKeys.isEmpty()) {
                                            "📅  Select Random / Custom Pattern on Calendar"
                                        } else {
                                            "📅  Edit Random / Custom Pattern (${randomCalendarKeys.size} dates)"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }

                                Surface(
                                    color = palette.subtleBoxBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(10.dp))
                                ) {
                                    val infoText = if (randomCalendarKeys.isEmpty()) {
                                        "Tap the calendar button above to pick random or custom dates at $formattedPickedTime"
                                    } else {
                                        "Custom pattern (${randomCalendarKeys.size} dates) at $formattedPickedTime"
                                    }
                                    Text(
                                        text = infoText,
                                        color = palette.accentPositive,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            RecurringPatternMode.YEAR_MONTHLY_DAYS -> {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = palette.subtleBoxBg),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(12.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "Select Days per Month",
                                                color = palette.textPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )

                                            Box {
                                                OutlinedButton(
                                                    onClick = { yearDropdownExpanded = true },
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = "Year: $selectedYearValue ▼",
                                                        color = palette.accentSecondary,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        softWrap = false
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = yearDropdownExpanded,
                                                    onDismissRequest = { yearDropdownExpanded = false },
                                                    modifier = Modifier.background(palette.elevatedSurfaceBg)
                                                ) {
                                                    selectableYears.forEach { yr ->
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    text = yr.toString(),
                                                                    color = if (yr == selectedYearValue) palette.accentSecondary else palette.textPrimary,
                                                                    fontSize = 12.sp
                                                                )
                                                            },
                                                            onClick = {
                                                                selectedYearValue = yr
                                                                yearDropdownExpanded = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            items(12) { mIdx ->
                                                val countForMonth = monthDayPatternMap[mIdx]?.size ?: 0
                                                val isActiveTab = activePatternMonthIdx == mIdx
                                                FilterChip(
                                                    selected = isActiveTab,
                                                    onClick = { activePatternMonthIdx = mIdx },
                                                    label = {
                                                        Text(
                                                            text = if (countForMonth > 0) "${monthsShort[mIdx]} ($countForMonth)" else monthsShort[mIdx],
                                                            fontSize = 11.sp,
                                                            softWrap = false
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                        val daysInActiveMonth = remember(selectedYearValue, activePatternMonthIdx) {
                                            Calendar.getInstance().apply {
                                                set(Calendar.YEAR, selectedYearValue)
                                                set(Calendar.MONTH, activePatternMonthIdx)
                                            }.getActualMaximum(Calendar.DAY_OF_MONTH)
                                        }
                                        val currentMonthDays = monthDayPatternMap[activePatternMonthIdx].orEmpty()

                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(7),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(156.dp)
                                        ) {
                                            items((1..daysInActiveMonth).toList()) { dayNum ->
                                                val checked = currentMonthDays.contains(dayNum)
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .aspectRatio(1.25f)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(
                                                            if (checked) palette.accentPrimary else palette.cardBg
                                                        )
                                                        .border(
                                                            1.dp,
                                                            if (checked) palette.accentPrimary else palette.borderSubtleColor,
                                                            RoundedCornerShape(7.dp)
                                                        )
                                                        .clickable {
                                                            val nextSet = if (checked) {
                                                                currentMonthDays - dayNum
                                                            } else {
                                                                currentMonthDays + dayNum
                                                            }
                                                            monthDayPatternMap[activePatternMonthIdx] = nextSet
                                                        }
                                                ) {
                                                    Text(
                                                        text = dayNum.toString(),
                                                        fontSize = 11.sp,
                                                        fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.Medium,
                                                        color = if (checked) palette.onAccentPrimary else palette.textPrimary
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val template = monthDayPatternMap[activePatternMonthIdx].orEmpty()
                                                    for (m in 0..11) {
                                                        monthDayPatternMap[m] = template
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = "Copy ${monthsShort[activePatternMonthIdx]} to All Months",
                                                    fontSize = 10.sp,
                                                    color = palette.accentPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    for (m in 0..11) {
                                                        monthDayPatternMap[m] = emptySet()
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "Clear Year",
                                                    fontSize = 10.sp,
                                                    color = palette.accentDanger,
                                                    fontWeight = FontWeight.Bold,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        val totalDaysAcrossYear = (0..11).sumOf { monthDayPatternMap[it]?.size ?: 0 }
                                        val activeMonthsCount = (0..11).count { !monthDayPatternMap[it].isNullOrEmpty() }
                                        Text(
                                            text = "$selectedYearValue Pattern: $totalDaysAcrossYear day(s) across $activeMonthsCount month(s) at $formattedPickedTime",
                                            color = palette.accentPositive,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FormSectionCard(title = "SOUND & SNOOZE", accent = palette.accentPositive, palette = palette) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { soundDropdownExpanded = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isPreviewPlaying) "♪ $audioFileName (Playing)" else audioFileName,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp,
                                color = if (isPreviewPlaying) palette.accentPositive else palette.textPrimary,
                                fontWeight = if (isPreviewPlaying) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("▼", color = palette.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    DropdownMenu(
                        expanded = soundDropdownExpanded,
                        onDismissRequest = { soundDropdownExpanded = false },
                        modifier = Modifier.background(palette.elevatedSurfaceBg)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Select from Device (MP3 / Audio)",
                                    color = palette.accentPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            onClick = {
                                soundDropdownExpanded = false
                                stopPreviewSound()
                                audioPickerLauncher.launch(arrayOf("audio/*"))
                            }
                        )

                        bundledRingtones.forEach { track ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = track.displayName,
                                        color = palette.textPrimary
                                    )
                                },
                                onClick = {
                                    soundDropdownExpanded = false
                                    ringtoneSource = "BUNDLED"
                                    selectedBundledRes = track.rawResName
                                    audioFileName = track.displayName
                                    playPreviewSound("BUNDLED", track.rawResName, audioUri)
                                }
                            )
                        }

                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "System Default Alarm",
                                    color = palette.textSecondary
                                )
                            },
                            onClick = {
                                soundDropdownExpanded = false
                                ringtoneSource = "SYSTEM"
                                audioFileName = "System Default Alarm"
                                playPreviewSound("SYSTEM", selectedBundledRes, audioUri)
                            }
                        )
                    }
                }

                if (isPreviewPlaying) {
                    Button(
                        onClick = { stopPreviewSound() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentDanger,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                    ) {
                        Text(
                            text = "■  STOP PREVIEW SOUND",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    snoozePresets.forEach { (label, mins) ->
                        FilterChip(
                            selected = selectedSnoozeMins == mins,
                            onClick = {
                                selectedSnoozeMins = mins
                                customSnoozeText = mins.toString()
                            },
                            label = { Text(label, fontSize = 11.sp, softWrap = false) }
                        )
                    }
                    OutlinedTextField(
                        value = customSnoozeText,
                        onValueChange = { input ->
                            customSnoozeText = sanitizePositiveIntInput(input)
                        },
                        label = { Text("Mins", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            FormSectionCard(title = "CHECKLIST & NOTES", accent = palette.accentPrimary, palette = palette) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newTodoText,
                        onValueChange = { newTodoText = it },
                        label = { Text("Add subtask", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newTodoText.isNotBlank()) {
                                todoList.add(TodoItem(text = newTodoText.trim()))
                                newTodoText = ""
                            }
                        }
                    ) {
                        Text("Add", fontSize = 12.sp)
                    }
                }

                todoList.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("• ${item.text}", color = palette.textPrimary, fontSize = 12.sp)
                        TextButton(onClick = { todoList.remove(item) }) {
                            Text("Remove", color = palette.accentDanger, fontSize = 11.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Optional notes...", fontSize = 11.sp) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = { submitForm() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accentPrimary,
                    contentColor = palette.onAccentPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("SAVE REMINDER", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
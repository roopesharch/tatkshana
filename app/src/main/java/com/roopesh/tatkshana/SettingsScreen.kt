package com.roopesh.tatkshana

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BrandBlue = Color(0xFF38BDF8)
private val AccentGreen = Color(0xFF34D399)
private val CardSurface = Color(0xFF1A2234)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)

private enum class SettingIconType {
    BACK,
    GEAR,
    CHEVRON_DOWN,
    CHEVRON_UP,
    CAMERA,
    BELL,
    ALARM,
    AUDIO,
    FULLSCREEN,
    LAYERS,
    CALENDAR_SYNC
}

@Composable
private fun SettingsRowIcon(
    type: SettingIconType,
    tint: Color = BrandBlue,
    modifier: Modifier = Modifier.size(22.dp)
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.095f
        val strokeStyle = Stroke(
            width = strokeWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (type) {
            SettingIconType.BACK -> {
                val path = Path().apply {
                    moveTo(size.width * 0.62f, size.height * 0.22f)
                    lineTo(size.width * 0.34f, size.height * 0.50f)
                    lineTo(size.width * 0.62f, size.height * 0.78f)
                }
                drawPath(path = path, color = tint, style = strokeStyle)
            }

            SettingIconType.CHEVRON_DOWN -> {
                val path = Path().apply {
                    moveTo(size.width * 0.25f, size.height * 0.38f)
                    lineTo(size.width * 0.50f, size.height * 0.64f)
                    lineTo(size.width * 0.75f, size.height * 0.38f)
                }
                drawPath(path = path, color = tint, style = strokeStyle)
            }

            SettingIconType.CHEVRON_UP -> {
                val path = Path().apply {
                    moveTo(size.width * 0.25f, size.height * 0.62f)
                    lineTo(size.width * 0.50f, size.height * 0.36f)
                    lineTo(size.width * 0.75f, size.height * 0.62f)
                }
                drawPath(path = path, color = tint, style = strokeStyle)
            }

            SettingIconType.GEAR -> {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension * 0.28f
                val innerRadius = size.minDimension * 0.11f
                val toothW = size.minDimension * 0.12f
                val toothH = size.minDimension * 0.13f
                val toothTop = center.y - outerRadius - toothH * 0.65f

                for (i in 0 until 8) {
                    rotate(degrees = i * 45f, pivot = center) {
                        drawRoundRect(
                            color = tint,
                            topLeft = Offset(center.x - toothW / 2f, toothTop),
                            size = Size(toothW, toothH),
                            cornerRadius = CornerRadius(toothW * 0.35f, toothW * 0.35f)
                        )
                    }
                }
                drawCircle(color = tint, radius = outerRadius, center = center, style = strokeStyle)
                drawCircle(color = tint, radius = innerRadius, center = center, style = strokeStyle)
            }

            SettingIconType.CAMERA -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.14f, size.height * 0.28f),
                    size = Size(size.width * 0.72f, size.height * 0.50f),
                    cornerRadius = CornerRadius(size.minDimension * 0.09f, size.minDimension * 0.09f),
                    style = strokeStyle
                )
                val bump = Path().apply {
                    moveTo(size.width * 0.32f, size.height * 0.28f)
                    lineTo(size.width * 0.40f, size.height * 0.17f)
                    lineTo(size.width * 0.60f, size.height * 0.17f)
                    lineTo(size.width * 0.68f, size.height * 0.28f)
                }
                drawPath(path = bump, color = tint, style = strokeStyle)
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.14f,
                    center = Offset(size.width * 0.50f, size.height * 0.53f),
                    style = strokeStyle
                )
            }

            SettingIconType.BELL -> {
                val bellPath = Path().apply {
                    moveTo(size.width * 0.26f, size.height * 0.68f)
                    lineTo(size.width * 0.74f, size.height * 0.68f)
                    lineTo(size.width * 0.68f, size.height * 0.44f)
                    cubicTo(
                        size.width * 0.68f, size.height * 0.28f,
                        size.width * 0.58f, size.height * 0.20f,
                        size.width * 0.50f, size.height * 0.20f
                    )
                    cubicTo(
                        size.width * 0.42f, size.height * 0.20f,
                        size.width * 0.32f, size.height * 0.28f,
                        size.width * 0.32f, size.height * 0.44f
                    )
                    close()
                }
                drawPath(path = bellPath, color = tint, style = strokeStyle)
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.07f,
                    center = Offset(size.width * 0.50f, size.height * 0.80f)
                )
            }

            SettingIconType.ALARM -> {
                val center = Offset(size.width * 0.50f, size.height * 0.54f)
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.30f,
                    center = center,
                    style = strokeStyle
                )
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(size.width * 0.50f, size.height * 0.38f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = center,
                    end = Offset(size.width * 0.62f, size.height * 0.58f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.20f, size.height * 0.22f),
                    end = Offset(size.width * 0.32f, size.height * 0.32f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.80f, size.height * 0.22f),
                    end = Offset(size.width * 0.68f, size.height * 0.32f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            SettingIconType.AUDIO -> {
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.36f, size.height * 0.68f),
                    end = Offset(size.width * 0.36f, size.height * 0.24f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.72f, size.height * 0.60f),
                    end = Offset(size.width * 0.72f, size.height * 0.18f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.36f, size.height * 0.24f),
                    end = Offset(size.width * 0.72f, size.height * 0.18f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.09f,
                    center = Offset(size.width * 0.28f, size.height * 0.68f),
                    style = strokeStyle
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.09f,
                    center = Offset(size.width * 0.64f, size.height * 0.60f),
                    style = strokeStyle
                )
            }

            SettingIconType.FULLSCREEN -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.18f, size.height * 0.22f),
                    size = Size(size.width * 0.64f, size.height * 0.56f),
                    cornerRadius = CornerRadius(size.minDimension * 0.08f, size.minDimension * 0.08f),
                    style = strokeStyle
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.34f, size.height * 0.50f),
                    end = Offset(size.width * 0.66f, size.height * 0.50f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            SettingIconType.LAYERS -> {
                val topDiamond = Path().apply {
                    moveTo(size.width * 0.50f, size.height * 0.20f)
                    lineTo(size.width * 0.82f, size.height * 0.38f)
                    lineTo(size.width * 0.50f, size.height * 0.56f)
                    lineTo(size.width * 0.18f, size.height * 0.38f)
                    close()
                }
                drawPath(path = topDiamond, color = tint, style = strokeStyle)
                val bottomFold = Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.54f)
                    lineTo(size.width * 0.50f, size.height * 0.72f)
                    lineTo(size.width * 0.82f, size.height * 0.54f)
                }
                drawPath(path = bottomFold, color = tint, style = strokeStyle)
            }

            SettingIconType.CALENDAR_SYNC -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.16f, size.height * 0.24f),
                    size = Size(size.width * 0.68f, size.height * 0.58f),
                    cornerRadius = CornerRadius(size.minDimension * 0.09f, size.minDimension * 0.09f),
                    style = strokeStyle
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.16f, size.height * 0.42f),
                    end = Offset(size.width * 0.84f, size.height * 0.42f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.34f, size.height * 0.16f),
                    end = Offset(size.width * 0.34f, size.height * 0.30f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = tint,
                    start = Offset(size.width * 0.66f, size.height * 0.16f),
                    end = Offset(size.width * 0.66f, size.height * 0.30f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private enum class PermissionSettingRow(
    val title: String,
    val subtitle: String,
    val iconType: SettingIconType
) {
    CAMERA(
        title = "Camera",
        subtitle = "Capture photo proof for critical alarms",
        iconType = SettingIconType.CAMERA
    ),
    NOTIFICATIONS(
        title = "Notifications",
        subtitle = "Show reminder alerts and alarm status",
        iconType = SettingIconType.BELL
    ),
    EXACT_ALARMS(
        title = "Alarms & Reminders",
        subtitle = "Trigger alarms at exact scheduled times",
        iconType = SettingIconType.ALARM
    ),
    AUDIO_FILES(
        title = "Audio & Ringtones",
        subtitle = "Select custom MP3 files for alarms",
        iconType = SettingIconType.AUDIO
    ),
    FULL_SCREEN_INTENT(
        title = "Full-Screen Lockscreen",
        subtitle = "Display ringing screen over lockscreen",
        iconType = SettingIconType.FULLSCREEN
    ),
    DISPLAY_OVER_APPS(
        title = "Display Over Other Apps",
        subtitle = "Launch alarm screens reliably in background",
        iconType = SettingIconType.LAYERS
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isPermissionsExpanded by remember { mutableStateOf(false) }
    var isCalendarSyncExpanded by remember { mutableStateOf(false) }

    var permissionStates by remember { mutableStateOf(readPermissionStates(context)) }
    var hasCalendarPermission by remember { mutableStateOf(GoogleCalendarSync.hasCalendarPermission(context)) }
    var syncConfig by remember { mutableStateOf(GoogleCalendarSync.loadConfig(context)) }
    var deviceAccounts by remember { mutableStateOf(GoogleCalendarSync.getDeviceAccounts(context)) }
    var cachedEventCount by remember { mutableStateOf(GoogleCalendarSync.loadCachedEvents(context).size) }

    val refreshAll = {
        permissionStates = readPermissionStates(context)
        val calPerm = GoogleCalendarSync.hasCalendarPermission(context)
        hasCalendarPermission = calPerm
        val currentCfg = GoogleCalendarSync.loadConfig(context)
        syncConfig = currentCfg
        if (calPerm) {
            val foundAccounts = GoogleCalendarSync.getDeviceAccounts(context)
            deviceAccounts = foundAccounts
            if (currentCfg.syncEnabled) {
                val synced = GoogleCalendarSync.syncEventsNow(context, currentCfg)
                cachedEventCount = synced.size
                syncConfig = GoogleCalendarSync.loadConfig(context)
            } else {
                cachedEventCount = GoogleCalendarSync.loadCachedEvents(context).size
            }
        } else {
            deviceAccounts = emptyList()
            cachedEventCount = GoogleCalendarSync.loadCachedEvents(context).size
        }
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val latestCfg = GoogleCalendarSync.loadConfig(context)
            if (latestCfg.syncEnabled && GoogleCalendarSync.hasCalendarPermission(context)) {
                val synced = GoogleCalendarSync.syncEventsNow(context, latestCfg)
                cachedEventCount = synced.size
                Toast.makeText(
                    context,
                    "Calendar synced: ${synced.size} event(s) loaded",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        refreshAll()
    }

    val systemSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        refreshAll()
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allowedPermissionCount = permissionStates.values.count { it }
    val totalPermissionCount = permissionStates.size

    val lastSyncLabel = remember(syncConfig.lastSyncedMillis) {
        if (syncConfig.lastSyncedMillis <= 0L) {
            "Not synced yet"
        } else {
            SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(syncConfig.lastSyncedMillis))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        SettingsRowIcon(type = SettingIconType.BACK, tint = BrandBlue)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF111827),
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = BrandBlue
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0B0F17), Color(0xFF101827))
                    )
                )
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Expandable Permissions Dropdown Card
            item(key = "permissions_dropdown_card") {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF334155).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isPermissionsExpanded = !isPermissionsExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(type = SettingIconType.GEAR, tint = BrandBlue)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permissions",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "$allowedPermissionCount of $totalPermissionCount granted • Tap to ${if (isPermissionsExpanded) "collapse" else "view"}",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsRowIcon(
                                type = if (isPermissionsExpanded) SettingIconType.CHEVRON_UP else SettingIconType.CHEVRON_DOWN,
                                tint = BrandBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = isPermissionsExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    thickness = 0.5.dp,
                                    color = Color(0xFF263248)
                                )
                                val rows = PermissionSettingRow.entries
                                rows.forEachIndexed { index, row ->
                                    val isAllowed = permissionStates[row] == true
                                    PermissionSwitchRow(
                                        row = row,
                                        checked = isAllowed,
                                        onToggle = { turnOn ->
                                            onPermissionSwitchToggled(
                                                context = context,
                                                row = row,
                                                turnOn = turnOn,
                                                launchRuntime = { perm ->
                                                    runtimePermissionLauncher.launch(perm)
                                                },
                                                launchSettings = { intent ->
                                                    systemSettingsLauncher.launch(intent)
                                                }
                                            )
                                        }
                                    )
                                    if (index < rows.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            thickness = 0.5.dp,
                                            color = Color(0xFF263248)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Expandable Google Calendar Sync Dropdown Card
            item(key = "google_calendar_sync_card") {
                Surface(
                    color = CardSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF334155).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isCalendarSyncExpanded = !isCalendarSyncExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(type = SettingIconType.CALENDAR_SYNC, tint = BrandBlue)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Calendar Sync",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = if (syncConfig.syncEnabled) {
                                        "On (${syncConfig.syncMode.label}) • $cachedEventCount event(s)"
                                    } else {
                                        "Off • Show meetings & events in calendar"
                                    },
                                    color = if (syncConfig.syncEnabled) AccentGreen else TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsRowIcon(
                                type = if (isCalendarSyncExpanded) SettingIconType.CHEVRON_UP else SettingIconType.CHEVRON_DOWN,
                                tint = BrandBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = isCalendarSyncExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = Color(0xFF263248)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Sync Calendar Events & Meetings",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Includes Google Calendar, Zoom, Teams & Meet events on device",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Switch(
                                        checked = syncConfig.syncEnabled,
                                        onCheckedChange = { enable ->
                                            if (!enable) {
                                                val updated = syncConfig.copy(syncEnabled = false)
                                                GoogleCalendarSync.saveConfig(context, updated)
                                                GoogleCalendarSync.clearCachedEvents(context)
                                                syncConfig = updated
                                                cachedEventCount = 0
                                            } else if (!GoogleCalendarSync.hasCalendarPermission(context)) {
                                                val pending = syncConfig.copy(syncEnabled = true)
                                                GoogleCalendarSync.saveConfig(context, pending)
                                                syncConfig = pending
                                                runtimePermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                            } else {
                                                val accounts = GoogleCalendarSync.getDeviceAccounts(context)
                                                deviceAccounts = accounts
                                                val initialKeys = if (syncConfig.selectedAccountKeys.isEmpty()) {
                                                    accounts.map { it.uniqueKey }.toSet()
                                                } else {
                                                    syncConfig.selectedAccountKeys
                                                }
                                                val updated = syncConfig.copy(
                                                    syncEnabled = true,
                                                    selectedAccountKeys = initialKeys
                                                )
                                                GoogleCalendarSync.saveConfig(context, updated)
                                                val synced = GoogleCalendarSync.syncEventsNow(context, updated)
                                                syncConfig = GoogleCalendarSync.loadConfig(context)
                                                cachedEventCount = synced.size
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFF06131C),
                                            checkedTrackColor = BrandBlue,
                                            uncheckedThumbColor = Color(0xFF94A3B8),
                                            uncheckedTrackColor = Color(0xFF0F1623),
                                            uncheckedBorderColor = Color(0xFF334155)
                                        )
                                    )
                                }

                                if (!hasCalendarPermission) {
                                    Surface(
                                        color = Color(0xFF0F1623),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, Color(0xFF263248), RoundedCornerShape(12.dp))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp)
                                        ) {
                                            Text(
                                                text = "Calendar permission required to read accounts & events.",
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    runtimePermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = BrandBlue,
                                                    contentColor = Color(0xFF06131C)
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text("Allow", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        CalendarSyncMode.entries.forEach { mode ->
                                            val selected = syncConfig.syncMode == mode
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    val nextKeys = if (mode == CalendarSyncMode.CUSTOM_ACCOUNTS && syncConfig.selectedAccountKeys.isEmpty()) {
                                                        deviceAccounts.map { it.uniqueKey }.toSet()
                                                    } else {
                                                        syncConfig.selectedAccountKeys
                                                    }
                                                    val updated = syncConfig.copy(
                                                        syncMode = mode,
                                                        selectedAccountKeys = nextKeys
                                                    )
                                                    GoogleCalendarSync.saveConfig(context, updated)
                                                    if (updated.syncEnabled) {
                                                        val synced = GoogleCalendarSync.syncEventsNow(context, updated)
                                                        cachedEventCount = synced.size
                                                    }
                                                    syncConfig = GoogleCalendarSync.loadConfig(context)
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = BrandBlue.copy(alpha = 0.22f),
                                                    selectedLabelColor = BrandBlue
                                                ),
                                                label = {
                                                    Text(
                                                        text = mode.label,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    if (syncConfig.syncMode == CalendarSyncMode.CUSTOM_ACCOUNTS) {
                                        Surface(
                                            color = Color(0xFF0F1623),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, Color(0xFF263248), RoundedCornerShape(12.dp))
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Choose Accounts / Calendars on Device",
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )

                                                if (deviceAccounts.isEmpty()) {
                                                    Text(
                                                        text = "No calendar accounts found on this device.",
                                                        color = TextSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                } else {
                                                    deviceAccounts.forEach { acc ->
                                                        val checked = acc.uniqueKey in syncConfig.selectedAccountKeys
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    val nextKeys = if (checked) {
                                                                        syncConfig.selectedAccountKeys - acc.uniqueKey
                                                                    } else {
                                                                        syncConfig.selectedAccountKeys + acc.uniqueKey
                                                                    }
                                                                    val updated = syncConfig.copy(selectedAccountKeys = nextKeys)
                                                                    GoogleCalendarSync.saveConfig(context, updated)
                                                                    if (updated.syncEnabled) {
                                                                        val synced = GoogleCalendarSync.syncEventsNow(context, updated)
                                                                        cachedEventCount = synced.size
                                                                    }
                                                                    syncConfig = GoogleCalendarSync.loadConfig(context)
                                                                }
                                                                .padding(vertical = 2.dp)
                                                        ) {
                                                            Checkbox(
                                                                checked = checked,
                                                                onCheckedChange = null,
                                                                colors = CheckboxDefaults.colors(
                                                                    checkedColor = BrandBlue,
                                                                    checkmarkColor = Color(0xFF06131C),
                                                                    uncheckedColor = TextSecondary
                                                                )
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = acc.accountName,
                                                                    color = TextPrimary,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 12.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                if (acc.displayName != acc.accountName) {
                                                                    Text(
                                                                        text = acc.displayName,
                                                                        color = TextSecondary,
                                                                        fontSize = 11.sp,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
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
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Last sync: $lastSyncLabel",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val enabledCfg = if (!syncConfig.syncEnabled) {
                                                    syncConfig.copy(syncEnabled = true)
                                                } else {
                                                    syncConfig
                                                }
                                                GoogleCalendarSync.saveConfig(context, enabledCfg)
                                                val synced = GoogleCalendarSync.syncEventsNow(context, enabledCfg)
                                                syncConfig = GoogleCalendarSync.loadConfig(context)
                                                cachedEventCount = synced.size
                                                Toast.makeText(
                                                    context,
                                                    "Synced ${synced.size} calendar event(s)",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = BrandBlue,
                                                contentColor = Color(0xFF06131C)
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "Sync Now",
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp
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
}

@Composable
private fun PermissionSwitchRow(
    row: PermissionSettingRow,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        SettingsRowIcon(type = row.iconType, tint = BrandBlue)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = row.subtitle,
                color = TextSecondary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF06131C),
                checkedTrackColor = BrandBlue,
                uncheckedThumbColor = Color(0xFF94A3B8),
                uncheckedTrackColor = Color(0xFF0F1623),
                uncheckedBorderColor = Color(0xFF334155)
            )
        )
    }
}

private fun readPermissionStates(context: Context): Map<PermissionSettingRow, Boolean> {
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val notificationsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    val exactAlarmsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    val fullScreenAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.canUseFullScreenIntent()
    } else {
        true
    }

    val overlayAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }

    return mapOf(
        PermissionSettingRow.CAMERA to (
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                ),
        PermissionSettingRow.NOTIFICATIONS to notificationsAllowed,
        PermissionSettingRow.EXACT_ALARMS to exactAlarmsAllowed,
        PermissionSettingRow.AUDIO_FILES to (
                ContextCompat.checkSelfPermission(context, audioPermission) ==
                        PackageManager.PERMISSION_GRANTED
                ),
        PermissionSettingRow.FULL_SCREEN_INTENT to fullScreenAllowed,
        PermissionSettingRow.DISPLAY_OVER_APPS to overlayAllowed
    )
}

private fun onPermissionSwitchToggled(
    context: Context,
    row: PermissionSettingRow,
    turnOn: Boolean,
    launchRuntime: (String) -> Unit,
    launchSettings: (Intent) -> Unit
) {
    val packageUri = Uri.parse("package:${context.packageName}")
    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

    when (row) {
        PermissionSettingRow.CAMERA -> {
            if (turnOn) {
                launchRuntime(Manifest.permission.CAMERA)
            } else {
                launchSettings(appDetailsIntent)
            }
        }

        PermissionSettingRow.NOTIFICATIONS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && turnOn) {
                launchRuntime(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    appDetailsIntent
                }
                launchSettings(intent)
            }
        }

        PermissionSettingRow.EXACT_ALARMS -> {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = packageUri
                }
            } else {
                appDetailsIntent
            }
            launchSettings(intent)
        }

        PermissionSettingRow.AUDIO_FILES -> {
            val audioPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            if (turnOn) {
                launchRuntime(audioPerm)
            } else {
                launchSettings(appDetailsIntent)
            }
        }

        PermissionSettingRow.FULL_SCREEN_INTENT -> {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
            } else {
                appDetailsIntent
            }
            launchSettings(intent)
        }

        PermissionSettingRow.DISPLAY_OVER_APPS -> {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            } else {
                appDetailsIntent
            }
            launchSettings(intent)
        }
    }
}
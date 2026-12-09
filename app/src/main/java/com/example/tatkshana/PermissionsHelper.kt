package com.roopesh.tatkshana

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

data class AppPermissionGateItem(
    val title: String,
    val description: String,
    val isGranted: Boolean,
    val onRequest: () -> Unit
)

data class AppPermissionsController(
    val canPostNotifications: Boolean,
    val canOverlay: Boolean,
    val canAudioStorage: Boolean,
    val canCamera: Boolean,
    val allGatePermissionsGranted: Boolean,
    val gateItems: List<AppPermissionGateItem>,
    val refresh: () -> Unit,
    val requestRuntimeBatch: () -> Unit,
    val openOverlaySettings: () -> Unit
)

@Composable
fun rememberAppPermissionsController(): AppPermissionsController {
    val context = LocalContext.current

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var canPostNotifications by remember { mutableStateOf(true) }
    var canOverlay by remember { mutableStateOf(true) }
    var canAudioStorage by remember { mutableStateOf(true) }
    var canCamera by remember { mutableStateOf(true) }

    fun refreshPermissions() {
        canPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        canOverlay = Settings.canDrawOverlays(context)

        canAudioStorage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                audioPermission
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

        canCamera = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
    }

    fun requestRuntimeBatch() {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (!canAudioStorage) {
                add(audioPermission)
            }
            if (!canCamera) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isNotEmpty()) {
            multiPermissionLauncher.launch(needed.toTypedArray())
        } else {
            refreshPermissions()
        }
    }

    fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    }

    val items = listOf(
        AppPermissionGateItem(
            title = "Notifications",
            description = "Show alarm notifications and background alerts",
            isGranted = canPostNotifications,
            onRequest = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    multiPermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            }
        ),
        AppPermissionGateItem(
            title = "Display Over Other Apps",
            description = "Display ringing alarms automatically above other apps",
            isGranted = canOverlay,
            onRequest = { openOverlaySettings() }
        ),
        AppPermissionGateItem(
            title = "Storage",
            description = "Pick and play custom MP3 / audio ringtones from storage",
            isGranted = canAudioStorage,
            onRequest = {
                multiPermissionLauncher.launch(arrayOf(audioPermission))
            }
        ),
        AppPermissionGateItem(
            title = "Camera",
            description = "Capture photo proof for Critical priority tasks",
            isGranted = canCamera,
            onRequest = {
                multiPermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            }
        )
    )

    val allGranted = canPostNotifications && canOverlay && canAudioStorage && canCamera

    return AppPermissionsController(
        canPostNotifications = canPostNotifications,
        canOverlay = canOverlay,
        canAudioStorage = canAudioStorage,
        canCamera = canCamera,
        allGatePermissionsGranted = allGranted,
        gateItems = items,
        refresh = { refreshPermissions() },
        requestRuntimeBatch = { requestRuntimeBatch() },
        openOverlaySettings = { openOverlaySettings() }
    )
}

@Composable
fun PermissionGateScreen(
    items: List<AppPermissionGateItem>,
    allGranted: Boolean,
    onRequestRuntimeBatch: () -> Unit,
    onSkip: () -> Unit,
    onProceed: () -> Unit
) {
    val grantedCount = items.count { it.isGranted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0B0F17), Color(0xFF101827))
                )
            )
            .padding(20.dp)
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
                TatkshanaBrandBadge(sizeDp = 46)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Permissions Setup",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFF8FAFC)
                    )
                    Text(
                        text = "Optional setup ($grantedCount/${items.size} allowed) — or skip anytime",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            TextButton(onClick = onSkip) {
                Text(
                    text = "Skip",
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = onRequestRuntimeBatch,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF38BDF8),
                contentColor = Color(0xFF06131C)
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Allow App Permissions (Notifications, Storage, Camera)",
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.forEach { item ->
                val statusColor = if (item.isGranted) Color(0xFF34D399) else Color(0xFFFBBF24)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2234)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = Color(0xFFF8FAFC),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = item.description,
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Text(
                                text = if (item.isGranted) "Allowed" else "Not yet allowed",
                                color = statusColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        if (!item.isGranted) {
                            OutlinedButton(
                                onClick = item.onRequest,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Allow", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onSkip,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(0.42f)
                    .height(52.dp)
            ) {
                Text(
                    text = "SKIP",
                    color = Color(0xFFCBD5E1),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }

            Button(
                onClick = onProceed,
                enabled = allGranted,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF34D399),
                    contentColor = Color(0xFF052E16),
                    disabledContainerColor = Color(0xFF1E293B),
                    disabledContentColor = Color(0xFF64748B)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    text = if (allGranted) "PROCEED TO TATKSHANA" else "OR TAP SKIP TO CONTINUE",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
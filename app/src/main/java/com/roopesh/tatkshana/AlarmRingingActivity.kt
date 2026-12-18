package com.roopesh.tatkshana

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.roopesh.tatkshana.ui.theme.TatkshanaTheme
import java.io.File
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AlarmRingingActivity : ComponentActivity() {

    private var isScreenOffReceiverRegistered = false
    private var activeTaskId: String? = null
    private var activePriority: PriorityLevel = PriorityLevel.ALARM
    private var isHandledAction: Boolean = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                if (activePriority != PriorityLevel.CRITICAL) {
                    muteAlarmSoundKeepVibration()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentInstance = WeakReference(this)
        enableShowWhenLockedAndTurnScreenOn()

        val taskId = intent.getStringExtra("TASK_ID") ?: intent.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
        activeTaskId = taskId
        val focusSnooze = intent.getBooleanExtra("FOCUS_SNOOZE", false)
        val leadLabel = intent.getStringExtra(AlarmScheduler.EXTRA_REMINDER_LEAD_LABEL)
        val task = taskId?.let { TaskStorage.getTaskById(this, it) }

        if (task == null) {
            stopAlarmService(taskId)
            closeSelfCompletely()
            return
        }

        activePriority = task.priority
        registerScreenOffReceiver()
        AlarmLifecycleController.setRingingUiVisible(this, true, task.id)

        setContent {
            TatkshanaTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AlarmRingingScreen(
                        task = task,
                        leadLabel = leadLabel,
                        focusSnooze = focusSnooze,
                        onDisableFutureReminders = {
                            if (isHandledAction) return@AlarmRingingScreen
                            isHandledAction = true
                            AlarmLifecycleController.setRingingUiVisible(this, false, task.id)
                            TaskStorage.disableFutureReminders(this, task.id)
                            stopAlarmService(task.id)
                            sendBroadcast(Intent(AlarmLifecycleController.ACTION_TASKS_UPDATED).setPackage(packageName))
                            Toast.makeText(this, "Future reminders turned off for \"${task.title}\"", Toast.LENGTH_SHORT).show()
                            closeSelfCompletely()
                        },
                        onSnooze = { minutes ->
                            if (isHandledAction) return@AlarmRingingScreen
                            isHandledAction = true
                            AlarmLifecycleController.setRingingUiVisible(this, false, task.id)
                            stopAlarmService(task.id)
                            AlarmScheduler.snoozeTask(this, task, minutes)
                            closeSelfCompletely()
                        },
                        onCompleteAndStop = { updatedTodos, grade ->
                            if (isHandledAction) return@AlarmRingingScreen
                            isHandledAction = true
                            AlarmLifecycleController.setRingingUiVisible(this, false, task.id)
                            stopAlarmService(task.id)
                            val nextTime = if (task.scheduleType == ScheduleType.ONE_TIME) null
                            else AlarmScheduler.computeNextTriggerMillis(task, System.currentTimeMillis() + 5_000L)
                            if (nextTime == null) AlarmScheduler.cancelTask(this, task.id)
                            val updatedTask = task.copy(
                                todos = updatedTodos,
                                lastGrade = grade,
                                isEnabled = nextTime != null,
                                triggerTimeMillis = nextTime ?: task.triggerTimeMillis
                            )
                            TaskStorage.updateTask(this, updatedTask)
                            if (nextTime != null) AlarmScheduler.scheduleTask(this, updatedTask, nextTime)
                            sendBroadcast(Intent(AlarmLifecycleController.ACTION_TASKS_UPDATED).setPackage(packageName))
                            closeSelfCompletely()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enableShowWhenLockedAndTurnScreenOn()
        val newTaskId = intent.getStringExtra("TASK_ID") ?: intent.getStringExtra(AlarmLifecycleController.EXTRA_TASK_ID)
        if (!newTaskId.isNullOrBlank()) {
            activeTaskId = newTaskId
            TaskStorage.getTaskById(this, newTaskId)?.let { activePriority = it.priority }
            isHandledAction = false
        }
        AlarmLifecycleController.setRingingUiVisible(this, true, activeTaskId)
    }

    override fun onResume() {
        super.onResume()
        enableShowWhenLockedAndTurnScreenOn()
        AlarmLifecycleController.setRingingUiVisible(this, true, activeTaskId)
        if (!AlarmService.isMediaCaptureActive && activePriority == PriorityLevel.CRITICAL) {
            sendPopupVisibilityCommand(this, activeTaskId ?: "", hideForCamera = true)
        }
    }

    override fun onPause() {
        if (!AlarmService.isMediaCaptureActive) {
            AlarmLifecycleController.setRingingUiVisible(this, false, activeTaskId)
        }
        super.onPause()
    }

    private fun closeSelfCompletely() {
        try { finishAndRemoveTask() } catch (_: Exception) { finish() }
    }

    private fun enableShowWhenLockedAndTurnScreenOn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun registerScreenOffReceiver() {
        if (isScreenOffReceiverRegistered) return
        try {
            ContextCompat.registerReceiver(this, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            isScreenOffReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun unregisterScreenOffReceiver() {
        if (!isScreenOffReceiverRegistered) return
        try { unregisterReceiver(screenOffReceiver) } catch (_: Exception) {}
        isScreenOffReceiverRegistered = false
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (activePriority == PriorityLevel.CRITICAL) return true
            if (event.action == KeyEvent.ACTION_DOWN) muteAlarmSoundKeepVibration()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (activePriority == PriorityLevel.CRITICAL) return true
            muteAlarmSoundKeepVibration()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun muteAlarmSoundKeepVibration() {
        if (activePriority == PriorityLevel.CRITICAL) return
        AlarmLifecycleController.muteSoundKeepVibration(this, activeTaskId)
    }

    private fun stopAlarmService(taskId: String? = activeTaskId) {
        val stopIntent = Intent(this, AlarmService::class.java).apply {
            action = "STOP_ALARM_ONLY"
            if (!taskId.isNullOrBlank()) putExtra("TASK_ID", taskId)
        }
        try { startService(stopIntent) } catch (_: Exception) {}
    }

    override fun onDestroy() {
        if (currentInstance?.get() === this) currentInstance = null
        AlarmLifecycleController.setRingingUiVisible(this, false, activeTaskId)
        unregisterScreenOffReceiver()
        super.onDestroy()
    }

    companion object {
        private var currentInstance: WeakReference<AlarmRingingActivity>? = null
        private val mainHandler = Handler(Looper.getMainLooper())

        fun closeRingingScreen() {
            mainHandler.post {
                currentInstance?.get()?.let { activity ->
                    if (!activity.isFinishing && !activity.isDestroyed) activity.closeSelfCompletely()
                }
            }
        }
    }
}

private enum class PendingCameraMode { PHOTO, VIDEO }

private fun sendPopupVisibilityCommand(context: Context, taskId: String, hideForCamera: Boolean) {
    val intent = Intent(context, AlarmService::class.java).apply {
        action = if (hideForCamera) "HIDE_POPUP_FOR_RINGING_UI" else "SHOW_POPUP_IF_NEEDED"
        putExtra("TASK_ID", taskId)
    }
    try { context.startService(intent) } catch (_: Exception) {}
}

@Composable
fun AlarmRingingScreen(
    task: ReminderTask,
    leadLabel: String? = null,
    focusSnooze: Boolean = false,
    onDisableFutureReminders: () -> Unit = {},
    onSnooze: (Int) -> Unit,
    onCompleteAndStop: (List<TodoItem>, String?) -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val todos = remember { mutableStateListOf(*task.todos.toTypedArray()) }

    LaunchedEffect(focusSnooze) { if (focusSnooze) scrollState.animateScrollTo(scrollState.maxValue) }

    val priorityAccent = when (task.priority) {
        PriorityLevel.ALARM -> Color(0xFF34D399)
        PriorityLevel.REMINDER -> Color(0xFF60A5FA)
        PriorityLevel.HIGH -> Color(0xFFFBBF24)
        PriorityLevel.CRITICAL -> Color(0xFFF87171)
    }

    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val eventFormatter = remember { SimpleDateFormat("EEE, dd MMM yyyy • hh:mm a", Locale.getDefault()) }

    val activeChallengeType = remember(task.id) { HighAlertChallengeStorage.resolveForRinging(context, task.id) }
    var highAlertSolved by remember(task.id) { mutableStateOf(false) }

    val proofMode = remember(task.id) { CriticalProofModeStorage.getMode(context, task.id) }
    var completionNote by remember { mutableStateOf("") }

    var proofBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var proofVideoFile by remember { mutableStateOf<File?>(null) }
    var pendingVideoFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraMode by remember { mutableStateOf<PendingCameraMode?>(null) }

    var proofVoiceFile by remember { mutableStateOf<File?>(null) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var mediaRecorder by remember { mutableStateOf<MediaRecorder?>(null) }

    var selectedGrade by remember { mutableStateOf("A - Completed Fully") }
    val grades = listOf("A - Completed Fully", "B - Done with Minor Delay", "C - Partial Progress")

    val showPhotoButton = proofMode in setOf(
        CriticalProofMode.PHOTO,
        CriticalProofMode.PHOTO_AND_NOTE,
        CriticalProofMode.PHOTO_OR_VOICE_CHECKLIST
    )
    val showVideoButton = proofMode == CriticalProofMode.VIDEO
    val showVoiceButton = proofMode in setOf(
        CriticalProofMode.VOICE_RECORD,
        CriticalProofMode.PHOTO_OR_VOICE_CHECKLIST
    )

    fun stopVoiceRecording() {
        try { mediaRecorder?.stop(); mediaRecorder?.release() } catch (_: Exception) {}
        mediaRecorder = null
        isRecordingVoice = false
        AlarmService.isMediaCaptureActive = false
        sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
    }

    fun startVoiceRecording() {
        val outFile = CriticalProofManager.createPendingProofVoiceFile(context)
        AlarmService.isMediaCaptureActive = true
        sendPopupVisibilityCommand(context, task.id, hideForCamera = true)
        try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context)
            else { @Suppress("DEPRECATION") MediaRecorder() }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            proofVoiceFile = outFile
            isRecordingVoice = true
        } catch (_: Exception) {
            stopVoiceRecording()
            Toast.makeText(context, "Unable to start voice recording.", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecordingVoice || mediaRecorder != null) {
                stopVoiceRecording()
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted || CriticalProofManager.hasAudioPermission(context)) startVoiceRecording()
        else Toast.makeText(context, "Microphone permission is required for voice proof.", Toast.LENGTH_SHORT).show()
    }

    fun toggleVoiceRecording() {
        if (isRecordingVoice) stopVoiceRecording()
        else if (CriticalProofManager.hasAudioPermission(context)) startVoiceRecording()
        else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val videoCaptureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { recorded ->
        val candidateFile = pendingVideoFile
        pendingVideoFile = null
        AlarmService.isMediaCaptureActive = false
        sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
        if (recorded && candidateFile != null && candidateFile.exists() && candidateFile.length() > 0L) {
            proofBitmap = null
            proofVoiceFile?.let { if (it.exists()) it.delete() }
            proofVoiceFile = null
            proofVideoFile = candidateFile
        } else {
            if (candidateFile?.exists() == true) candidateFile.delete()
            Toast.makeText(context, "No video recorded.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchVideoRecorder() {
        val outputFile = CriticalProofManager.createPendingProofVideoFile(context)
        val outputUri: Uri? = CriticalProofManager.getVideoUriForCapture(context, outputFile)
        if (outputUri == null) { Toast.makeText(context, "Unable to prepare video storage URI.", Toast.LENGTH_SHORT).show(); return }
        pendingVideoFile = outputFile
        AlarmService.isMediaCaptureActive = true
        sendPopupVisibilityCommand(context, task.id, hideForCamera = true)
        try { videoCaptureLauncher.launch(outputUri) } catch (_: Exception) {
            pendingVideoFile = null; if (outputFile.exists()) outputFile.delete()
            AlarmService.isMediaCaptureActive = false
            sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
            Toast.makeText(context, "Camera video capture unavailable.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        AlarmService.isMediaCaptureActive = false
        sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
        if (bitmap != null) {
            proofVideoFile?.let { if (it.exists()) it.delete() }; proofVideoFile = null
            if (proofMode == CriticalProofMode.PHOTO) {
                proofVoiceFile?.let { if (it.exists()) it.delete() }; proofVoiceFile = null
            }
            proofBitmap = CriticalProofManager.stampBottomDetails(bitmap, task.title, task.priority.label.uppercase(), selectedGrade)
        }
    }

    fun launchPhotoCapture() {
        AlarmService.isMediaCaptureActive = true
        sendPopupVisibilityCommand(context, task.id, hideForCamera = true)
        try { cameraLauncher.launch(null) } catch (_: Exception) {
            AlarmService.isMediaCaptureActive = false
            sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
            Toast.makeText(context, "Camera photo capture unavailable.", Toast.LENGTH_SHORT).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val mode = pendingCameraMode; pendingCameraMode = null
        if (granted || CriticalProofManager.hasCameraPermission(context)) {
            when (mode) { PendingCameraMode.VIDEO -> launchVideoRecorder(); PendingCameraMode.PHOTO, null -> launchPhotoCapture() }
        } else {
            AlarmService.isMediaCaptureActive = false
            sendPopupVisibilityCommand(context, task.id, hideForCamera = false)
            Toast.makeText(context, "Camera permission required for proof.", Toast.LENGTH_SHORT).show()
        }
    }

    val allTodosDone = todos.all { it.isDone }
    val hasPhotoProof = proofBitmap != null
    val hasVideoProof = proofVideoFile?.exists() == true
    val hasVoiceProof = proofVoiceFile?.exists() == true && !isRecordingVoice
    val hasNoteProof = completionNote.trim().isNotEmpty()

    val hasCriticalProof = when (proofMode) {
        CriticalProofMode.PHOTO -> hasPhotoProof
        CriticalProofMode.VIDEO -> hasVideoProof
        CriticalProofMode.VOICE_RECORD -> hasVoiceProof
        CriticalProofMode.PHOTO_AND_NOTE -> hasPhotoProof && hasNoteProof
        CriticalProofMode.PHOTO_OR_VOICE_CHECKLIST -> hasPhotoProof || hasVoiceProof
    }

    val canDismiss = when (task.priority) {
        PriorityLevel.ALARM, PriorityLevel.REMINDER -> true
        PriorityLevel.HIGH -> allTodosDone && highAlertSolved
        PriorityLevel.CRITICAL -> allTodosDone && hasCriticalProof
    }

    val snoozePresets = listOf("5 mins" to 5, "15 mins" to 15, "1 hour" to 60, "Next Day" to 1440)
    var customSnoozeInput by remember { mutableStateOf(task.snoozeMinutes.toString()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = priorityAccent, unfocusedBorderColor = Color(0xFF2B3A52),
        focusedLabelColor = priorityAccent, unfocusedLabelColor = Color(0xFF94A3B8),
        focusedTextColor = Color(0xFFF8FAFC), unfocusedTextColor = Color(0xFFF1F5F9), cursorColor = priorityAccent
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF060911), Color(0xFF0E1626), Color(0xFF070B13))))
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TatkshanaBrandBadge(sizeDp = 40)
                Spacer(modifier = Modifier.width(10.dp))
                Surface(color = priorityAccent.copy(alpha = 0.14f), shape = CircleShape, border = BorderStroke(1.dp, priorityAccent.copy(alpha = 0.55f))) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(priorityAccent))
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(if (task.priority == PriorityLevel.REMINDER && !leadLabel.isNullOrBlank()) "REMINDER • ${leadLabel.uppercase()}" else task.priority.label.uppercase(), color = priorityAccent, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                }
            }
            Surface(color = Color(0xFF141E30), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFF26354C))) {
                Text(timeFormatter.format(Date()), color = Color(0xFFF1F5F9), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }

        Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF121B2C)), border = BorderStroke(1.5.dp, priorityAccent.copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(if (task.priority == PriorityLevel.REMINDER) "TATKSHANA • UPCOMING EVENT REMINDER" else "TATKSHANA • ACTIVE ALARM", color = priorityAccent, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.3.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(task.title, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF8FAFC), lineHeight = 36.sp)
                if (task.priority == PriorityLevel.REMINDER) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Reminder for \"${task.title}\" (${eventFormatter.format(Date(task.triggerTimeMillis))}).", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFDBEAFE))
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(onClick = onDisableFutureReminders, border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.65f)), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("Turn Off Future Reminders for This Event", color = Color(0xFFF87171), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = Color(0xFF223047))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Stop Rule: ${task.priority.dismissalRule}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE2E8F0))
            }
        }

        if (todos.isNotEmpty()) {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111928)), border = BorderStroke(1.dp, Color(0xFF23324A)), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CHECKLIST (${todos.count { it.isDone }}/${todos.size} done)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF38BDF8))
                    todos.forEachIndexed { index, item ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B111D)).clickable { todos[index] = item.copy(isDone = !item.isDone) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Checkbox(checked = item.isDone, onCheckedChange = { todos[index] = item.copy(isDone = it) })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(item.text, fontSize = 15.sp, textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None, color = if (item.isDone) Color(0xFF64748B) else Color(0xFFF1F5F9))
                        }
                    }
                }
            }
        }

        when (task.priority) {
            PriorityLevel.HIGH -> {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1710)), border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(18.dp)) {
                        HighAlertChallengeGate(challengeType = activeChallengeType, isSolved = highAlertSolved, onSolved = { highAlertSolved = true })
                    }
                }
            }

            PriorityLevel.CRITICAL -> {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1115)), border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("CRITICAL PROOF REQUIRED: ${proofMode.label.uppercase()}", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFFF87171))
                        Text(proofMode.shortHint, fontSize = 12.sp, color = Color(0xFFCBD5E1))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (showPhotoButton) {
                                Button(
                                    onClick = {
                                        if (CriticalProofManager.hasCameraPermission(context)) launchPhotoCapture()
                                        else { pendingCameraMode = PendingCameraMode.PHOTO; permissionLauncher.launch(Manifest.permission.CAMERA) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF06131C)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (proofBitmap == null) "Photo" else "Retake", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }

                            if (showVideoButton) {
                                Button(
                                    onClick = {
                                        if (CriticalProofManager.hasCameraPermission(context)) launchVideoRecorder()
                                        else { pendingCameraMode = PendingCameraMode.VIDEO; permissionLauncher.launch(Manifest.permission.CAMERA) }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA78BFA), contentColor = Color(0xFF130926)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (proofVideoFile == null) "Video" else "Re-record", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }

                            if (showVoiceButton) {
                                Button(
                                    onClick = { toggleVoiceRecording() },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (isRecordingVoice) Color(0xFFEF4444) else Color(0xFFF59E0B), contentColor = Color(0xFF181104)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(if (isRecordingVoice) "Stop Voice" else if (proofVoiceFile != null) "Re-voice" else "Voice", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            }
                        }

                        if (proofMode == CriticalProofMode.PHOTO_AND_NOTE) {
                            OutlinedTextField(
                                value = completionNote,
                                onValueChange = { completionNote = it },
                                label = { Text("Completion Note (Required)") },
                                singleLine = true,
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        proofBitmap?.let { bmp ->
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = "Proof Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(16.dp)))
                        }
                        if (hasVideoProof) {
                            Text("Video proof ready to save.", color = Color(0xFFA78BFA), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        if (hasVoiceProof) {
                            Text("Voice note ready to save.", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        grades.forEach { grade ->
                            FilterChip(selected = selectedGrade == grade, onClick = { selectedGrade = grade }, label = { Text(grade) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            else -> Unit
        }

        Button(
            onClick = {
                if (isRecordingVoice || mediaRecorder != null) {
                    stopVoiceRecording()
                }
                val finalGrade = if (task.priority == PriorityLevel.CRITICAL) selectedGrade else null
                if (task.priority == PriorityLevel.CRITICAL) {
                    when (proofMode) {
                        CriticalProofMode.VIDEO -> {
                            proofVideoFile?.let { vid -> CriticalProofManager.saveVideoProof(context, vid, task, finalGrade) }
                        }
                        CriticalProofMode.VOICE_RECORD -> {
                            proofVoiceFile?.let { voice -> CriticalProofManager.saveVoiceProof(context, voice, task, finalGrade) }
                        }
                        CriticalProofMode.PHOTO, CriticalProofMode.PHOTO_AND_NOTE -> {
                            proofBitmap?.let { bmp -> CriticalProofManager.saveStampedProof(context, bmp, task, finalGrade) }
                        }
                        CriticalProofMode.PHOTO_OR_VOICE_CHECKLIST -> {
                            if (hasPhotoProof) {
                                proofBitmap?.let { bmp -> CriticalProofManager.saveStampedProof(context, bmp, task, finalGrade) }
                            } else {
                                proofVoiceFile?.let { voice -> CriticalProofManager.saveVoiceProof(context, voice, task, finalGrade) }
                            }
                        }
                    }
                }
                onCompleteAndStop(todos.toList(), finalGrade)
            },
            enabled = canDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color(0xFF052E16), disabledContainerColor = Color(0xFF182234), disabledContentColor = Color(0xFF64748B)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().height(60.dp)
        ) {
            Text(if (canDismiss) "STOP ALARM & MARK COMPLETE" else "COMPLETE REQUIREMENTS ABOVE TO STOP", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        }

        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111928)), border = BorderStroke(1.dp, Color(0xFF23324A)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("SNOOZE", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF94A3B8))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(snoozePresets) { (label, mins) ->
                        OutlinedButton(onClick = { onSnooze(mins) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF2B3A52)), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(label, color = Color(0xFFF1F5F9), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = customSnoozeInput, onValueChange = { customSnoozeInput = it }, label = { Text("Custom Mins") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { onSnooze(customSnoozeInput.toIntOrNull()?.coerceAtLeast(1) ?: 5) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                        Text("Snooze Custom", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
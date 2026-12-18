package com.roopesh.tatkshana

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ProofMediaType(val label: String) {
    IMAGE("Photo"),
    VIDEO("Video"),
    VOICE("Voice")
}

enum class ProofSortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    NAME_ASC("A–Z"),
    NAME_DESC("Z–A"),
    SIZE_DESC("Largest"),
    SIZE_ASC("Smallest"),
    TYPE_VARIANT("Type")
}

enum class ProofGroupOption(val label: String) {
    NONE("All"),
    DAY("Day"),
    MONTH("Month"),
    YEAR("Year"),
    TYPE("Proof Type")
}

private data class ProofGalleryGroup(
    val key: String,
    val title: String,
    val items: List<CriticalProofRecord>
)

data class CriticalProofRecord(
    val id: String,
    val taskId: String,
    val taskTitle: String,
    val grade: String?,
    val timestampMillis: Long,
    val imagePath: String,
    val mediaType: ProofMediaType = ProofMediaType.IMAGE
)

private fun proofFileSizeBytes(item: CriticalProofRecord): Long {
    return try {
        val file = File(item.imagePath)
        if (file.exists()) file.length() else 0L
    } catch (_: Exception) {
        0L
    }
}

private fun formatProofSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

private fun proofTypeRank(type: ProofMediaType): Int = when (type) {
    ProofMediaType.IMAGE -> 0
    ProofMediaType.VIDEO -> 1
    ProofMediaType.VOICE -> 2
}

private fun sortProofRecords(
    records: List<CriticalProofRecord>,
    sortOption: ProofSortOption
): List<CriticalProofRecord> {
    return when (sortOption) {
        ProofSortOption.NEWEST -> records.sortedByDescending { it.timestampMillis }
        ProofSortOption.OLDEST -> records.sortedBy { it.timestampMillis }
        ProofSortOption.NAME_ASC -> records.sortedWith(
            compareBy<CriticalProofRecord> { it.taskTitle.lowercase(Locale.getDefault()) }
                .thenByDescending { it.timestampMillis }
        )
        ProofSortOption.NAME_DESC -> records.sortedWith(
            compareByDescending<CriticalProofRecord> { it.taskTitle.lowercase(Locale.getDefault()) }
                .thenByDescending { it.timestampMillis }
        )
        ProofSortOption.SIZE_DESC -> records.sortedWith(
            compareByDescending<CriticalProofRecord> { proofFileSizeBytes(it) }
                .thenByDescending { it.timestampMillis }
        )
        ProofSortOption.SIZE_ASC -> records.sortedWith(
            compareBy<CriticalProofRecord> { proofFileSizeBytes(it) }
                .thenByDescending { it.timestampMillis }
        )
        ProofSortOption.TYPE_VARIANT -> records.sortedWith(
            compareBy<CriticalProofRecord> { proofTypeRank(it.mediaType) }
                .thenByDescending { it.timestampMillis }
        )
    }
}

private fun groupProofRecords(
    sortedRecords: List<CriticalProofRecord>,
    groupOption: ProofGroupOption
): List<ProofGalleryGroup> {
    if (sortedRecords.isEmpty()) return emptyList()
    if (groupOption == ProofGroupOption.NONE) {
        return listOf(ProofGalleryGroup(key = "all", title = "All Proofs", items = sortedRecords))
    }

    val dayFmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
    val monthFmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val yearFmt = SimpleDateFormat("yyyy", Locale.getDefault())

    val grouped = LinkedHashMap<String, Pair<String, MutableList<CriticalProofRecord>>>()
    sortedRecords.forEach { item ->
        val cal = Calendar.getInstance().apply { timeInMillis = item.timestampMillis }
        val (key, title) = when (groupOption) {
            ProofGroupOption.NONE -> "all" to "All Proofs"
            ProofGroupOption.DAY -> {
                val y = cal.get(Calendar.YEAR)
                val d = cal.get(Calendar.DAY_OF_YEAR)
                "day_${y}_$d" to dayFmt.format(Date(item.timestampMillis))
            }
            ProofGroupOption.MONTH -> {
                val y = cal.get(Calendar.YEAR)
                val m = cal.get(Calendar.MONTH)
                "month_${y}_$m" to monthFmt.format(Date(item.timestampMillis))
            }
            ProofGroupOption.YEAR -> {
                val y = cal.get(Calendar.YEAR)
                "year_$y" to yearFmt.format(Date(item.timestampMillis))
            }
            ProofGroupOption.TYPE -> {
                "type_${item.mediaType.name}" to "${item.mediaType.label} Proofs"
            }
        }
        val entry = grouped.getOrPut(key) { title to mutableListOf() }
        entry.second.add(item)
    }

    return grouped.map { (key, pair) ->
        ProofGalleryGroup(key = key, title = pair.first, items = pair.second)
    }
}

private fun shareProofRecord(
    context: Context,
    item: CriticalProofRecord,
    formattedTime: String
) {
    val file = File(item.imagePath)
    if (!file.exists()) {
        Toast.makeText(context, "Proof file not found.", Toast.LENGTH_SHORT).show()
        return
    }

    val mediaKindLabel = when (item.mediaType) {
        ProofMediaType.VIDEO -> "Video Proof"
        ProofMediaType.VOICE -> "Voice Proof"
        ProofMediaType.IMAGE -> "Proof Image"
    }
    val summaryText = buildString {
        append("Tatkshana Critical $mediaKindLabel: ${item.taskTitle}")
        if (!item.grade.isNullOrBlank()) {
            append("\nGrade: ${item.grade}")
        }
        append("\nCaptured: $formattedTime")
    }

    val authority = "${context.packageName}.fileprovider"
    val uri = try {
        FileProvider.getUriForFile(context, authority, file)
    } catch (_: Exception) {
        Toast.makeText(
            context,
            "FileProvider missing for $authority. Add FileProvider in AndroidManifest.xml.",
            Toast.LENGTH_LONG
        ).show()
        return
    }

    val mimeType = when (item.mediaType) {
        ProofMediaType.VIDEO -> "video/mp4"
        ProofMediaType.VOICE -> "audio/mp4"
        ProofMediaType.IMAGE -> "image/jpeg"
    }

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Tatkshana Proof • ${item.taskTitle}")
        putExtra(Intent.EXTRA_TEXT, summaryText)
        clipData = ClipData.newUri(context.contentResolver, "Tatkshana Proof", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    try {
        val chooser = Intent.createChooser(shareIntent, "Share Proof & Details").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open share sheet on this device.", Toast.LENGTH_SHORT).show()
    }
}

object CriticalProofManager {

    private const val PROOFS_DIR_NAME = "critical_proofs"
    private const val INDEX_FILE_NAME = "proof_index.json"

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun createPendingProofVideoFile(
        context: Context,
        timestampMillis: Long = System.currentTimeMillis()
    ): File {
        val dir = File(context.filesDir, PROOFS_DIR_NAME).apply { mkdirs() }
        return File(dir, "proof_video_$timestampMillis.mp4")
    }

    fun createPendingProofVoiceFile(
        context: Context,
        timestampMillis: Long = System.currentTimeMillis()
    ): File {
        val dir = File(context.filesDir, PROOFS_DIR_NAME).apply { mkdirs() }
        return File(dir, "proof_voice_$timestampMillis.m4a")
    }

    fun getVideoUriForCapture(context: Context, videoFile: File): Uri? {
        return try {
            val authority = "${context.packageName}.fileprovider"
            FileProvider.getUriForFile(context, authority, videoFile)
        } catch (_: Exception) {
            null
        }
    }

    fun stampBottomDetails(
        source: Bitmap,
        taskTitle: String,
        priorityLabel: String,
        grade: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): Bitmap {
        val safeBitmap = if (source.isMutable) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val width = safeBitmap.width.coerceAtLeast(480)
        val height = safeBitmap.height.coerceAtLeast(320)
        val base = if (safeBitmap.width != width || safeBitmap.height != height) {
            Bitmap.createScaledBitmap(safeBitmap, width, height, true)
        } else {
            safeBitmap
        }

        val bannerHeight = (height * 0.22f).toInt().coerceIn(96, 240)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(base, 0f, 0f, null)

        val topOfBanner = (height - bannerHeight).toFloat()
        val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(225, 10, 15, 25)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, topOfBanner, width.toFloat(), height.toFloat(), bannerPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#38BDF8")
            style = Paint.Style.FILL
        }
        canvas.drawRect(
            0f,
            topOfBanner,
            width.toFloat(),
            (bannerHeight * 0.04f).coerceAtLeast(4f) + topOfBanner,
            accentPaint
        )

        val formatter = SimpleDateFormat("dd MMM yyyy • hh:mm:ss a", Locale.getDefault())
        val formattedTime = formatter.format(Date(timestampMillis))

        val padX = (width * 0.04f).coerceAtLeast(16f)
        val titleSize = (bannerHeight * 0.27f).coerceIn(18f, 36f)
        val metaSize = (bannerHeight * 0.21f).coerceIn(14f, 28f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#F8FAFC")
            textSize = titleSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#CBD5E1")
            textSize = metaSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val accentTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#38BDF8")
            textSize = metaSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val clippedTitle = if (taskTitle.length > 36) taskTitle.take(33) + "..." else taskTitle
        val line1Y = topOfBanner + bannerHeight * 0.42f
        val line2Y = topOfBanner + bannerHeight * 0.76f

        canvas.drawText("$clippedTitle  [$priorityLabel]", padX, line1Y, titlePaint)
        canvas.drawText(formattedTime, padX, line2Y, metaPaint)

        if (!grade.isNullOrBlank()) {
            val gradeLabel = grade.substringBefore(" -").trim()
            val gradeWidth = accentTextPaint.measureText(gradeLabel)
            canvas.drawText(
                gradeLabel,
                (width - padX - gradeWidth).coerceAtLeast(padX),
                line2Y,
                accentTextPaint
            )
        }

        return out
    }

    fun saveStampedProof(
        context: Context,
        rawBitmap: Bitmap,
        task: ReminderTask,
        grade: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): CriticalProofRecord? {
        return try {
            val dir = File(context.filesDir, PROOFS_DIR_NAME).apply { mkdirs() }
            val proofId = UUID.randomUUID().toString()
            val file = File(dir, "proof_$timestampMillis.jpg")
            val stamped = stampBottomDetails(
                source = rawBitmap,
                taskTitle = task.title,
                priorityLabel = task.priority.label.uppercase(),
                grade = grade,
                timestampMillis = timestampMillis
            )

            FileOutputStream(file).use { out ->
                stamped.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }

            val record = CriticalProofRecord(
                id = proofId,
                taskId = task.id,
                taskTitle = task.title,
                grade = grade,
                timestampMillis = timestampMillis,
                imagePath = file.absolutePath,
                mediaType = ProofMediaType.IMAGE
            )

            val existing = loadProofs(context).toMutableList()
            existing.add(0, record)
            saveProofIndex(context, existing)
            record
        } catch (_: Exception) {
            null
        }
    }

    fun saveVideoProof(
        context: Context,
        videoFile: File,
        task: ReminderTask,
        grade: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): CriticalProofRecord? {
        return try {
            if (!videoFile.exists() || videoFile.length() <= 0L) return null
            val proofId = UUID.randomUUID().toString()
            val record = CriticalProofRecord(
                id = proofId,
                taskId = task.id,
                taskTitle = task.title,
                grade = grade,
                timestampMillis = timestampMillis,
                imagePath = videoFile.absolutePath,
                mediaType = ProofMediaType.VIDEO
            )
            val existing = loadProofs(context).toMutableList()
            existing.add(0, record)
            saveProofIndex(context, existing)
            record
        } catch (_: Exception) {
            null
        }
    }

    fun saveVoiceProof(
        context: Context,
        voiceFile: File,
        task: ReminderTask,
        grade: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): CriticalProofRecord? {
        return try {
            if (!voiceFile.exists() || voiceFile.length() <= 0L) return null
            val proofId = UUID.randomUUID().toString()
            val record = CriticalProofRecord(
                id = proofId,
                taskId = task.id,
                taskTitle = task.title,
                grade = grade,
                timestampMillis = timestampMillis,
                imagePath = voiceFile.absolutePath,
                mediaType = ProofMediaType.VOICE
            )
            val existing = loadProofs(context).toMutableList()
            existing.add(0, record)
            saveProofIndex(context, existing)
            record
        } catch (_: Exception) {
            null
        }
    }

    fun deleteProof(context: Context, proofId: String): List<CriticalProofRecord> {
        val currentList = loadProofs(context)
        val target = currentList.firstOrNull { it.id == proofId }
        if (target != null) {
            try {
                val mediaFile = File(target.imagePath)
                if (mediaFile.exists()) {
                    mediaFile.delete()
                }
            } catch (_: Exception) {
            }
        }
        val remaining = currentList.filterNot { it.id == proofId }
        saveProofIndex(context, remaining)
        return remaining
    }

    fun loadProofs(context: Context): List<CriticalProofRecord> {
        return try {
            val indexFile = File(File(context.filesDir, PROOFS_DIR_NAME), INDEX_FILE_NAME)
            if (!indexFile.exists()) return emptyList()
            val array = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val path = obj.optString("imagePath")
                    if (path.isBlank() || !File(path).exists()) continue
                    val typeName = obj.optString("mediaType", ProofMediaType.IMAGE.name)
                    val parsedType = try {
                        ProofMediaType.valueOf(typeName)
                    } catch (_: Exception) {
                        ProofMediaType.IMAGE
                    }
                    add(
                        CriticalProofRecord(
                            id = obj.optString("id"),
                            taskId = obj.optString("taskId"),
                            taskTitle = obj.optString("taskTitle"),
                            grade = obj.optString("grade").takeIf { it.isNotBlank() && it != "null" },
                            timestampMillis = obj.optLong("timestampMillis"),
                            imagePath = path,
                            mediaType = parsedType
                        )
                    )
                }
            }.sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveProofIndex(context: Context, proofs: List<CriticalProofRecord>) {
        try {
            val dir = File(context.filesDir, PROOFS_DIR_NAME).apply { mkdirs() }
            val indexFile = File(dir, INDEX_FILE_NAME)
            val array = JSONArray()
            proofs.forEach { item ->
                array.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("taskId", item.taskId)
                        put("taskTitle", item.taskTitle)
                        put("grade", item.grade ?: JSONObject.NULL)
                        put("timestampMillis", item.timestampMillis)
                        put("imagePath", item.imagePath)
                        put("mediaType", item.mediaType.name)
                    }
                )
            }
            indexFile.writeText(array.toString())
        } catch (_: Exception) {
        }
    }
}

@Composable
fun rememberCriticalPriorityGate(
    currentPriority: PriorityLevel,
    onPriorityAccepted: (PriorityLevel) -> Unit,
    onCameraDeniedMessage: ((String) -> Unit)? = null
): (PriorityLevel) -> Unit {
    val context = LocalContext.current
    val currentOnPriorityAccepted by rememberUpdatedState(onPriorityAccepted)
    val currentOnCameraDeniedMessage by rememberUpdatedState(onCameraDeniedMessage)
    var showAllowRejectDialog by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || CriticalProofManager.hasCameraPermission(context)) {
            currentOnPriorityAccepted(PriorityLevel.CRITICAL)
        } else {
            currentOnCameraDeniedMessage?.invoke("Camera permission rejected.")
        }
    }

    if (showAllowRejectDialog) {
        AlertDialog(
            onDismissRequest = {
                showAllowRejectDialog = false
                currentOnCameraDeniedMessage?.invoke("Camera permission rejected.")
            },
            containerColor = Color(0xFF141C2B),
            titleContentColor = Color(0xFFF8FAFC),
            textContentColor = Color(0xFFCBD5E1),
            title = { Text("Camera Permission Needed", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = { Text("Critical alarms need camera access to capture proof. Allow camera permission?", fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        showAllowRejectDialog = false
                        if (CriticalProofManager.hasCameraPermission(context)) {
                            currentOnPriorityAccepted(PriorityLevel.CRITICAL)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF06131C))
                ) { Text("Allow", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAllowRejectDialog = false
                        currentOnCameraDeniedMessage?.invoke("Camera permission rejected.")
                    }
                ) { Text("Reject", color = Color(0xFFF87171), fontWeight = FontWeight.Bold) }
            }
        )
    }

    return remember(context) {
        { requestedPriority ->
            if (requestedPriority != PriorityLevel.CRITICAL) {
                currentOnPriorityAccepted(requestedPriority)
            } else if (CriticalProofManager.hasCameraPermission(context)) {
                currentOnPriorityAccepted(PriorityLevel.CRITICAL)
            } else {
                showAllowRejectDialog = true
            }
        }
    }
}

@Composable
fun PastProofBottomBarButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(50.dp)
            .clickable(onClick = onClick)
    ) {
        Text(text = "📷", fontSize = 20.sp, color = Color(0xFF38BDF8))
    }
}

@Composable
private fun FullscreenProofViewerDialog(
    item: CriticalProofRecord,
    bitmap: Bitmap?,
    formattedTime: String,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF050811))
                .padding(16.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.taskTitle, color = Color(0xFFF8FAFC), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${item.mediaType.label} • $formattedTime", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A2234), contentColor = Color(0xFFF8FAFC)),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Close", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(vertical = 12.dp)
                ) {
                    if (item.mediaType == ProofMediaType.VIDEO) {
                        AndroidView(
                            factory = { ctx ->
                                FrameLayout(ctx).apply {
                                    setBackgroundColor(AndroidColor.BLACK)
                                    val videoView = VideoView(ctx).apply {
                                        layoutParams = FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            Gravity.CENTER
                                        )
                                        setVideoPath(item.imagePath)
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setOnPreparedListener { mp -> mp.isLooping = false; start() }
                                    }
                                    addView(videoView)
                                }
                            },
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                        )
                    } else if (item.mediaType == ProofMediaType.VOICE) {
                        var playing by remember { mutableStateOf(false) }
                        var player by remember { mutableStateOf<MediaPlayer?>(null) }
                        DisposableEffect(item.imagePath) {
                            onDispose {
                                try { player?.stop(); player?.release() } catch (_: Exception) {}
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("🎙️ Voice Proof Recording", color = Color(0xFFF59E0B), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                            Button(
                                onClick = {
                                    if (playing) {
                                        try { player?.stop(); player?.release() } catch (_: Exception) {}
                                        player = null
                                        playing = false
                                    } else {
                                        try {
                                            player = MediaPlayer().apply {
                                                setDataSource(item.imagePath)
                                                setOnCompletionListener { playing = false }
                                                prepare()
                                                start()
                                            }
                                            playing = true
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Unable to play voice note.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color(0xFF181104))
                            ) {
                                Text(if (playing) "■ Stop Voice Note" else "▶ Play Voice Note", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    } else if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Full proof for ${item.taskTitle}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f)),
                        modifier = Modifier.weight(0.9f).height(48.dp)
                    ) { Text("Delete", color = Color(0xFFF87171), fontWeight = FontWeight.Bold) }

                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF06131C)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.3f).height(48.dp)
                    ) { Text("Share Proof", fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastCriticalProofsSheet(
    proofs: List<CriticalProofRecord>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateTimeFormatter = remember { SimpleDateFormat("EEE, dd MMM yyyy • hh:mm:ss a", Locale.getDefault()) }
    val displayedProofs = remember(proofs) { mutableStateListOf<CriticalProofRecord>().apply { addAll(proofs) } }
    val bitmapCache = remember { mutableStateMapOf<String, Bitmap?>() }
    val listState = rememberLazyListState()
    var fullscreenSelection by remember { mutableStateOf<Pair<CriticalProofRecord, Bitmap?>?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<CriticalProofRecord?>(null) }

    var selectedSort by remember { mutableStateOf(ProofSortOption.NEWEST) }
    var selectedGroup by remember { mutableStateOf(ProofGroupOption.NONE) }

    val groupedProofs = remember(displayedProofs.toList(), selectedSort, selectedGroup) {
        val sorted = sortProofRecords(displayedProofs.toList(), selectedSort)
        groupProofRecords(sorted, selectedGroup)
    }

    // Absorbs post-scroll/post-fling deltas past the list ends so ModalBottomSheet
    // never triggers a rubber-band/oscillation loop after the last proof.
    val sheetOverscrollBlocker = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = available

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity = available
        }
    }

    fun handleDeleteProof(target: CriticalProofRecord) {
        val updated = CriticalProofManager.deleteProof(context, target.id)
        displayedProofs.clear()
        displayedProofs.addAll(updated)
        bitmapCache.remove(target.id)
        if (fullscreenSelection?.first?.id == target.id) fullscreenSelection = null
        pendingDeleteItem = null
        Toast.makeText(context, "Proof deleted from storage & log.", Toast.LENGTH_SHORT).show()
    }

    pendingDeleteItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = Color(0xFF141C2B),
            title = { Text("Delete Proof?", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color(0xFFF8FAFC)) },
            text = { Text("This permanently removes \"${itemToDelete.taskTitle}\" proof and entry from app storage.", fontSize = 13.sp, color = Color(0xFFCBD5E1)) },
            confirmButton = {
                Button(onClick = { handleDeleteProof(itemToDelete) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF87171), contentColor = Color.White)) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("Cancel", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold) }
            }
        )
    }

    fullscreenSelection?.let { (selectedItem, selectedBitmap) ->
        FullscreenProofViewerDialog(
            item = selectedItem,
            bitmap = selectedBitmap,
            formattedTime = dateTimeFormatter.format(Date(selectedItem.timestampMillis)),
            onDismiss = { fullscreenSelection = null },
            onShare = { shareProofRecord(context, selectedItem, dateTimeFormatter.format(Date(selectedItem.timestampMillis))) },
            onDelete = { pendingDeleteItem = selectedItem }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0B101B),
        contentColor = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(colors = listOf(Color(0xFF0E1626), Color(0xFF080C14))))
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("PROOF VAULT", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.2.sp)
                    Text("Captured Proofs (${displayedProofs.size})", color = Color(0xFFF8FAFC), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                }
                Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A2234), contentColor = Color(0xFF38BDF8)), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    Text("Done", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (displayedProofs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SORT BY", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ProofSortOption.entries) { option ->
                            val selected = option == selectedSort
                            FilterChip(
                                selected = selected,
                                onClick = { selectedSort = option },
                                label = { Text(option.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF38BDF8).copy(alpha = 0.22f),
                                    selectedLabelColor = Color(0xFF38BDF8),
                                    containerColor = Color(0xFF121B2C),
                                    labelColor = Color(0xFFCBD5E1)
                                )
                            )
                        }
                    }

                    Text("GROUP BY", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ProofGroupOption.entries) { option ->
                            val selected = option == selectedGroup
                            FilterChip(
                                selected = selected,
                                onClick = { selectedGroup = option },
                                label = { Text(option.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFA78BFA).copy(alpha = 0.22f),
                                    selectedLabelColor = Color(0xFFC4B5FD),
                                    containerColor = Color(0xFF121B2C),
                                    labelColor = Color(0xFFCBD5E1)
                                )
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF1F2C42))

            if (displayedProofs.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(200.dp)) {
                    Text("No proof photos, videos, or voice notes saved yet.", color = Color(0xFF94A3B8), fontSize = 14.sp)
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp)
                        .nestedScroll(sheetOverscrollBlocker)
                ) {
                    groupedProofs.forEach { group ->
                        if (selectedGroup != ProofGroupOption.NONE) {
                            item(key = "header_${group.key}") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = group.title,
                                        color = Color(0xFFC4B5FD),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "${group.items.size}",
                                        color = Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        items(group.items, key = { "${group.key}_${it.id}" }) { item ->
                            val bitmap: Bitmap? = if (item.mediaType == ProofMediaType.IMAGE) {
                                if (bitmapCache.containsKey(item.id)) {
                                    bitmapCache[item.id]
                                } else {
                                    val decoded = try { BitmapFactory.decodeFile(item.imagePath) } catch (_: Exception) { null }
                                    bitmapCache[item.id] = decoded
                                    decoded
                                }
                            } else {
                                null
                            }
                            val formattedTime = dateTimeFormatter.format(Date(item.timestampMillis))
                            val sizeLabel = formatProofSize(proofFileSizeBytes(item))

                            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF121B2C)), border = BorderStroke(1.dp, Color(0xFF28354D)), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                            Box(
                                                modifier = Modifier.size(8.dp).clip(CircleShape).background(
                                                    when (item.mediaType) {
                                                        ProofMediaType.VIDEO -> Color(0xFFA78BFA)
                                                        ProofMediaType.VOICE -> Color(0xFFF59E0B)
                                                        ProofMediaType.IMAGE -> Color(0xFF38BDF8)
                                                    }
                                                )
                                            )
                                            Text(item.taskTitle, color = Color(0xFFF8FAFC), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            color = when (item.mediaType) {
                                                ProofMediaType.VIDEO -> Color(0xFFA78BFA).copy(alpha = 0.16f)
                                                ProofMediaType.VOICE -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                                                ProofMediaType.IMAGE -> Color(0xFF34D399).copy(alpha = 0.14f)
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = item.mediaType.label.uppercase(),
                                                color = when (item.mediaType) {
                                                    ProofMediaType.VIDEO -> Color(0xFFA78BFA)
                                                    ProofMediaType.VOICE -> Color(0xFFF59E0B)
                                                    ProofMediaType.IMAGE -> Color(0xFF34D399)
                                                },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    when (item.mediaType) {
                                        ProofMediaType.VIDEO -> {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF090E1A)).border(1.dp, Color(0xFFA78BFA).copy(alpha = 0.45f), RoundedCornerShape(18.dp)).clickable { fullscreenSelection = item to null }
                                            ) {
                                                Text("▶  PLAY RECORDED VIDEO", color = Color(0xFFA78BFA), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            }
                                        }
                                        ProofMediaType.VOICE -> {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF17130B)).border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f), RoundedCornerShape(18.dp)).clickable { fullscreenSelection = item to null }
                                            ) {
                                                Text("🎙️  OPEN VOICE RECORDING", color = Color(0xFFF59E0B), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            }
                                        }
                                        ProofMediaType.IMAGE -> {
                                            bitmap?.let { bmp ->
                                                Box(
                                                    modifier = Modifier.fillMaxWidth().height(235.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF28354D), RoundedCornerShape(18.dp)).clickable { fullscreenSelection = item to bmp }
                                                ) {
                                                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "Proof for ${item.taskTitle}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                }
                                            }
                                        }
                                    }

                                    Text("Captured (${item.mediaType.label} • $sizeLabel): $formattedTime", color = Color(0xFF94A3B8), fontSize = 11.sp)

                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(onClick = { pendingDeleteItem = item }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)), border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f)), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(0.85f).height(44.dp)) {
                                            Text("Delete", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }
                                        Button(onClick = { shareProofRecord(context, item, formattedTime) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF06131C)), shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1.35f).height(44.dp)) {
                                            Text("Share Proof & Details", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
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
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.style.TextOverflow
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
import java.util.Date
import java.util.Locale
import java.util.UUID


enum class ProofMediaType(val label: String) {
    IMAGE("Photo"),
    VIDEO("Video")
}

data class CriticalProofRecord(
    val id: String,
    val taskId: String,
    val taskTitle: String,
    val grade: String?,
    val timestampMillis: Long,
    val imagePath: String,
    val mediaType: ProofMediaType = ProofMediaType.IMAGE
)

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

    val mediaKindLabel = if (item.mediaType == ProofMediaType.VIDEO) "Video Proof" else "Proof Image"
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

    val mimeType = if (item.mediaType == ProofMediaType.VIDEO) "video/mp4" else "image/jpeg"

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

    fun createPendingProofVideoFile(
        context: Context,
        timestampMillis: Long = System.currentTimeMillis()
    ): File {
        val dir = File(context.filesDir, PROOFS_DIR_NAME).apply { mkdirs() }
        return File(dir, "proof_video_$timestampMillis.mp4")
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

    fun deleteProof(context: Context, proofId: String): List<CriticalProofRecord> {
        val currentList = loadProofs(context)
        val target = currentList.firstOrNull { it.id == proofId }
        if (target != null) {
            try {
                val imageFile = File(target.imagePath)
                if (imageFile.exists()) {
                    imageFile.delete()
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
            title = {
                Text(
                    text = "Camera Permission Needed",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "Critical alarms need camera access to capture proof. Allow camera permission?",
                    fontSize = 13.sp
                )
            },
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF38BDF8),
                        contentColor = Color(0xFF06131C)
                    )
                ) {
                    Text("Allow", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAllowRejectDialog = false
                        currentOnCameraDeniedMessage?.invoke("Camera permission rejected.")
                    }
                ) {
                    Text("Reject", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                }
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
            .size(56.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1A2842), Color(0xFF121C2E))
                )
            )
            .clickable(onClick = onClick)
    ) {
        Text(
            text = "📷",
            fontSize = 22.sp,
            color = Color(0xFF38BDF8)
        )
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
                        Text(
                            text = item.taskTitle,
                            color = Color(0xFFF8FAFC),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.mediaType.label} • $formattedTime",
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1A2234),
                            contentColor = Color(0xFFF8FAFC)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                ) {
                    if (item.mediaType == ProofMediaType.VIDEO) {
                        DisposableEffect(item.imagePath) {
                            onDispose {}
                        }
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
                                        setOnPreparedListener { mp ->
                                            mp.isLooping = false
                                            start()
                                        }
                                    }
                                    addView(videoView)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    } else if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Full proof for ${item.taskTitle}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Text("Delete", color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onShare,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF38BDF8),
                            contentColor = Color(0xFF06131C)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                    ) {
                        Text("Share Proof", fontWeight = FontWeight.ExtraBold)
                    }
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
    val dateTimeFormatter = remember {
        SimpleDateFormat("EEE, dd MMM yyyy • hh:mm:ss a", Locale.getDefault())
    }
    val displayedProofs = remember(proofs) {
        mutableStateListOf<CriticalProofRecord>().apply { addAll(proofs) }
    }
    var fullscreenSelection by remember { mutableStateOf<Pair<CriticalProofRecord, Bitmap?>?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<CriticalProofRecord?>(null) }

    fun handleDeleteProof(target: CriticalProofRecord) {
        val updated = CriticalProofManager.deleteProof(context, target.id)
        displayedProofs.clear()
        displayedProofs.addAll(updated)
        if (fullscreenSelection?.first?.id == target.id) {
            fullscreenSelection = null
        }
        pendingDeleteItem = null
        Toast.makeText(context, "Proof deleted from storage & log.", Toast.LENGTH_SHORT).show()
    }

    pendingDeleteItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = Color(0xFF141C2B),
            titleContentColor = Color(0xFFF8FAFC),
            textContentColor = Color(0xFFCBD5E1),
            title = {
                Text(
                    text = "Delete Proof?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Text(
                    text = "This permanently removes \"${itemToDelete.taskTitle}\" proof and entry from app storage.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { handleDeleteProof(itemToDelete) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF87171),
                        contentColor = Color.White
                    )
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    fullscreenSelection?.let { (selectedItem, selectedBitmap) ->
        FullscreenProofViewerDialog(
            item = selectedItem,
            bitmap = selectedBitmap,
            formattedTime = dateTimeFormatter.format(Date(selectedItem.timestampMillis)),
            onDismiss = { fullscreenSelection = null },
            onShare = {
                shareProofRecord(
                    context = context,
                    item = selectedItem,
                    formattedTime = dateTimeFormatter.format(Date(selectedItem.timestampMillis))
                )
            },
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
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0E1626), Color(0xFF080C14))
                    )
                )
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "PROOF VAULT",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = "Captured Proofs (${displayedProofs.size})",
                        color = Color(0xFFF8FAFC),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp
                    )
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1A2234),
                        contentColor = Color(0xFF38BDF8)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            HorizontalDivider(color = Color(0xFF1F2C42))

            if (displayedProofs.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                ) {
                    Text(
                        text = "No proof photos or videos saved yet.",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(540.dp)
                ) {
                    items(displayedProofs, key = { it.id }) { item ->
                        val bitmap = remember(item.imagePath, item.mediaType) {
                            if (item.mediaType == ProofMediaType.IMAGE) {
                                try {
                                    BitmapFactory.decodeFile(item.imagePath)
                                } catch (_: Exception) {
                                    null
                                }
                            } else {
                                null
                            }
                        }
                        val formattedTime = dateTimeFormatter.format(Date(item.timestampMillis))

                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF121B2C)),
                            border = BorderStroke(1.dp, Color(0xFF28354D)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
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
                                                .background(
                                                    if (item.mediaType == ProofMediaType.VIDEO) Color(0xFFA78BFA)
                                                    else Color(0xFF38BDF8)
                                                )
                                        )
                                        Text(
                                            text = item.taskTitle,
                                            color = Color(0xFFF8FAFC),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            color = if (item.mediaType == ProofMediaType.VIDEO) {
                                                Color(0xFFA78BFA).copy(alpha = 0.16f)
                                            } else {
                                                Color(0xFF34D399).copy(alpha = 0.14f)
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = item.mediaType.label.uppercase(),
                                                color = if (item.mediaType == ProofMediaType.VIDEO) {
                                                    Color(0xFFA78BFA)
                                                } else {
                                                    Color(0xFF34D399)
                                                },
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }

                                        if (!item.grade.isNullOrBlank()) {
                                            Surface(
                                                color = Color(0xFF38BDF8).copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f))
                                            ) {
                                                Text(
                                                    text = item.grade.substringBefore(" -").trim(),
                                                    color = Color(0xFF38BDF8),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (item.mediaType == ProofMediaType.VIDEO) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color(0xFF090E1A))
                                            .border(1.dp, Color(0xFFA78BFA).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                            .clickable { fullscreenSelection = item to null }
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "▶  PLAY RECORDED VIDEO",
                                                color = Color(0xFFA78BFA),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                text = "Tap to watch in fullscreen player",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                } else {
                                    bitmap?.let { bmp ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(235.dp)
                                                .clip(RoundedCornerShape(18.dp))
                                                .border(1.dp, Color(0xFF28354D), RoundedCornerShape(18.dp))
                                                .clickable { fullscreenSelection = item to bmp }
                                        ) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Proof for ${item.taskTitle}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                color = Color(0xFF080C14).copy(alpha = 0.82f),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = "Fullscreen",
                                                    color = Color(0xFF38BDF8),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    color = Color(0xFF0B101B),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1F2C42)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "Alarm: ${item.taskTitle}",
                                            color = Color(0xFFF8FAFC),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "Captured (${item.mediaType.label}): $formattedTime",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                        if (!item.grade.isNullOrBlank()) {
                                            Text(
                                                text = "Status: ${item.grade}",
                                                color = Color(0xFF34D399),
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = { pendingDeleteItem = item },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = Color(0xFFF87171)
                                        ),
                                        border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f)),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(44.dp)
                                    ) {
                                        Text(
                                            text = "Delete",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            shareProofRecord(context, item, formattedTime)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF38BDF8),
                                            contentColor = Color(0xFF06131C)
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1.35f)
                                            .height(44.dp)
                                    ) {
                                        Text(
                                            text = "Share Proof & Details",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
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
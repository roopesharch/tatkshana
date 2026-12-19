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
import android.util.Log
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.roopesh.tatkshana.battery.BatteryMonitorService
import com.roopesh.tatkshana.battery.BatteryMonitorStorage
import com.roopesh.tatkshana.calendar.CalendarSyncMode
import com.roopesh.tatkshana.calendar.GoogleCalendarSync
import com.roopesh.tatkshana.calendar.SyncedCalendarEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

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
    CALENDAR_SYNC,
    BATTERY,
    THEME
}

@Composable
private fun SettingsRowIcon(
    type: SettingIconType,
    tint: Color,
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

            SettingIconType.BATTERY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.14f, size.height * 0.30f),
                    size = Size(size.width * 0.64f, size.height * 0.40f),
                    cornerRadius = CornerRadius(size.minDimension * 0.08f, size.minDimension * 0.08f),
                    style = strokeStyle
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.81f, size.height * 0.42f),
                    size = Size(size.width * 0.07f, size.height * 0.16f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(size.width * 0.22f, size.height * 0.38f),
                    size = Size(size.width * 0.24f, size.height * 0.24f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }

            SettingIconType.THEME -> {
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.32f,
                    center = Offset(size.width * 0.50f, size.height * 0.50f),
                    style = strokeStyle
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.08f,
                    center = Offset(size.width * 0.40f, size.height * 0.40f)
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.08f,
                    center = Offset(size.width * 0.60f, size.height * 0.40f)
                )
                drawCircle(
                    color = tint,
                    radius = size.minDimension * 0.08f,
                    center = Offset(size.width * 0.42f, size.height * 0.60f)
                )
            }
        }
    }
}

@Composable
private fun ThemeOptionSwatchCard(
    mode: AppThemeMode,
    selected: Boolean,
    palette: TatkshanaPalette,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (previewBrush, swatchDots, accentTag) = when (mode) {
        AppThemeMode.LIGHT -> Triple(
            Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEFF4FA))),
            listOf(Color(0xFF0284C7), Color(0xFF059669), Color(0xFFD97706)),
            "Daylight"
        )
        AppThemeMode.DARK -> Triple(
            Brush.linearGradient(listOf(Color(0xFF1A2234), Color(0xFF0B0F17))),
            listOf(Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFFBBF24)),
            "Classic"
        )
        AppThemeMode.COLORFUL -> Triple(
            Brush.linearGradient(listOf(Color(0xFF291848), Color(0xFF13363E), Color(0xFF1B2442))),
            listOf(Color(0xFF38BDF8), Color(0xFFF472B6), Color(0xFFFBBF24)),
            "Dynamic"
        )
    }

    Surface(
        color = if (selected) palette.accentPrimary.copy(alpha = 0.12f) else palette.subtleBoxBg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.accentPrimary else palette.borderSubtleColor,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onSelect)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(previewBrush)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) palette.accentPrimary else Color.White.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    swatchDots.forEach { dotColor ->
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = mode.label,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                    Surface(
                        color = if (selected) palette.accentPrimary.copy(alpha = 0.18f) else palette.cardBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = accentTag,
                            color = if (selected) palette.accentPrimary else palette.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = mode.subtitle,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) palette.accentPrimary else Color.Transparent)
                    .border(
                        width = 1.5.dp,
                        color = if (selected) palette.accentPrimary else palette.textMuted,
                        shape = CircleShape
                    )
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(palette.onAccentPrimary)
                    )
                }
            }
        }
    }
}

@Composable
private fun BatteryThresholdStringKnob(
    percent: Int,
    palette: TatkshanaPalette,
    onPercentChange: (Int) -> Unit,
    onDragFinished: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val padPx = remember(density) { with(density) { 18.dp.toPx() } }

    val clampedPercent = percent.coerceIn(0, 100)
    var isDragging by remember { mutableStateOf(false) }
    var dragWobble by remember { mutableFloatStateOf(0f) }
    var livePercent by remember { mutableIntStateOf(clampedPercent) }
    if (!isDragging) {
        livePercent = clampedPercent
    }

    fun xToPercent(x: Float, width: Float): Int {
        val usableWidth = (width - padPx * 2f).coerceAtLeast(1f)
        val fraction = ((x - padPx) / usableWidth).coerceIn(0f, 1f)
        return (fraction * 100f).roundToInt().coerceIn(0, 100)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Drag string & knob (0–100%)",
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Surface(
                color = palette.accentWarning.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "$livePercent%",
                    color = palette.accentWarning,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .pointerInput(padPx) {
                    detectTapGestures { offset ->
                        val nextPct = xToPercent(offset.x, size.width.toFloat())
                        livePercent = nextPct
                        dragWobble = 0f
                        onPercentChange(nextPct)
                        onDragFinished(nextPct)
                    }
                }
                .pointerInput(padPx) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val nextPct = xToPercent(offset.x, size.width.toFloat())
                            livePercent = nextPct
                            onPercentChange(nextPct)
                        },
                        onDragEnd = {
                            isDragging = false
                            dragWobble = 0f
                            onDragFinished(livePercent)
                        },
                        onDragCancel = {
                            isDragging = false
                            dragWobble = 0f
                            onDragFinished(livePercent)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val nextPct = xToPercent(change.position.x, size.width.toFloat())
                            livePercent = nextPct
                            dragWobble = (dragAmount.y * 0.45f).coerceIn(-12f, 12f)
                            onPercentChange(nextPct)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 18.dp.toPx()
                val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val knobX = pad + (livePercent / 100f) * usableWidth

                listOf(0, 25, 50, 75, 100).forEach { mark ->
                    val mx = pad + (mark / 100f) * usableWidth
                    drawLine(
                        color = palette.textMuted,
                        start = Offset(mx, centerY + 12.dp.toPx()),
                        end = Offset(mx, centerY + 18.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                val stringPath = Path().apply {
                    moveTo(pad, centerY)
                    val segments = 24
                    for (i in 1..segments) {
                        val t = i.toFloat() / segments
                        val sx = pad + t * usableWidth
                        val distRatio = 1f - (abs(sx - knobX) / usableWidth).coerceIn(0f, 1f)
                        val pullOffset = if (isDragging) sin(t * Math.PI).toFloat() * dragWobble * distRatio else 0f
                        val sy = if (abs(sx - knobX) <= usableWidth * 0.18f) {
                            val localPull = 1f - (abs(sx - knobX) / (usableWidth * 0.18f))
                            centerY + (localPull * 2.5.dp.toPx()) + pullOffset
                        } else {
                            centerY + pullOffset
                        }
                        lineTo(sx, sy)
                    }
                }

                drawLine(
                    color = palette.borderColor,
                    start = Offset(pad, centerY),
                    end = Offset(size.width - pad, centerY),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                drawPath(
                    path = stringPath,
                    color = palette.accentWarning,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                drawCircle(color = palette.textMuted, radius = 4.dp.toPx(), center = Offset(pad, centerY))
                drawCircle(color = palette.textMuted, radius = 4.dp.toPx(), center = Offset(size.width - pad, centerY))

                val knobRadius = if (isDragging) 14.dp.toPx() else 12.dp.toPx()
                drawCircle(
                    color = palette.accentWarning.copy(alpha = 0.24f),
                    radius = knobRadius + 5.dp.toPx(),
                    center = Offset(knobX, centerY)
                )
                drawCircle(
                    color = palette.subtleBoxBg,
                    radius = knobRadius,
                    center = Offset(knobX, centerY)
                )
                drawCircle(
                    color = palette.accentWarning,
                    radius = knobRadius,
                    center = Offset(knobX, centerY),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = palette.accentWarning,
                    radius = 4.dp.toPx(),
                    center = Offset(knobX, centerY)
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "0%", color = palette.textSecondary, fontSize = 10.sp)
            Text(text = "25%", color = palette.textSecondary, fontSize = 10.sp)
            Text(text = "50%", color = palette.textSecondary, fontSize = 10.sp)
            Text(text = "75%", color = palette.textSecondary, fontSize = 10.sp)
            Text(text = "100%", color = palette.textSecondary, fontSize = 10.sp)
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

private fun buildSyncDiagnosticSummary(
    synced: List<SyncedCalendarEvent>,
    matchedCalendarCount: Int
): String {
    val now = System.currentTimeMillis()
    val fmt = SimpleDateFormat("dd MMM hh:mm a", Locale.getDefault())
    val upcoming = synced.filter { it.endMillis >= now || it.startMillis >= now }
    val previewSource = upcoming.ifEmpty { synced }
    val sample = previewSource.take(5).joinToString(" | ") { ev ->
        "${ev.title} (${fmt.format(Date(ev.startMillis))})"
    }
    return if (sample.isBlank()) {
        "Synced 0 events across $matchedCalendarCount calendar(s)"
    } else {
        "Synced ${synced.size} (${upcoming.size} upcoming) from $matchedCalendarCount cal(s): $sample"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    themeMode: AppThemeMode = ThemeStorage.loadThemeMode(LocalContext.current),
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    expandCalendarSyncInitially: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = rememberTatkshanaPalette(themeMode)

    var isPermissionsExpanded by remember { mutableStateOf(false) }
    var isCalendarSyncExpanded by remember { mutableStateOf(expandCalendarSyncInitially) }
    var isBatteryMonitorExpanded by remember { mutableStateOf(BatteryMonitorStorage.loadConfig(context).enabled) }
    var isThemeExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(expandCalendarSyncInitially) {
        if (expandCalendarSyncInitially) {
            isCalendarSyncExpanded = true
        }
    }

    var permissionStates by remember { mutableStateOf(readPermissionStates(context)) }
    var hasCalendarPermission by remember { mutableStateOf(GoogleCalendarSync.hasCalendarPermission(context)) }
    var syncConfig by remember { mutableStateOf(GoogleCalendarSync.loadConfig(context)) }
    var deviceAccounts by remember { mutableStateOf(GoogleCalendarSync.getDeviceAccounts(context)) }
    var cachedEventCount by remember { mutableStateOf(GoogleCalendarSync.loadCachedEvents(context).size) }
    var lastDiagnosticText by remember { mutableStateOf<String?>(null) }

    var batteryConfig by remember { mutableStateOf(BatteryMonitorStorage.loadConfig(context)) }
    var liveBatteryStatus by remember { mutableStateOf(BatteryMonitorStorage.readCurrentBatteryStatus(context)) }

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

        batteryConfig = BatteryMonitorStorage.loadConfig(context)
        liveBatteryStatus = BatteryMonitorStorage.readCurrentBatteryStatus(context)
        BatteryMonitorService.syncServiceState(context)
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
                        SettingsRowIcon(type = SettingIconType.BACK, tint = palette.accentPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.topBarBg,
                    titleContentColor = palette.textPrimary,
                    navigationIconContentColor = palette.accentPrimary
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.screenGradientBrush())
                .padding(paddingValues),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "permissions_dropdown_card") {
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.borderColor, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isPermissionsExpanded = !isPermissionsExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(type = SettingIconType.GEAR, tint = palette.accentPrimary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Permissions",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "$allowedPermissionCount of $totalPermissionCount granted • Tap to ${if (isPermissionsExpanded) "collapse" else "view"}",
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsRowIcon(
                                type = if (isPermissionsExpanded) SettingIconType.CHEVRON_UP else SettingIconType.CHEVRON_DOWN,
                                tint = palette.accentPrimary,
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
                                    color = palette.dividerColor
                                )
                                val rows = PermissionSettingRow.entries
                                rows.forEachIndexed { index, row ->
                                    val isAllowed = permissionStates[row] == true
                                    PermissionSwitchRow(
                                        row = row,
                                        checked = isAllowed,
                                        palette = palette,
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
                                            color = palette.dividerColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "google_calendar_sync_card") {
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.borderColor, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isCalendarSyncExpanded = !isCalendarSyncExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(type = SettingIconType.CALENDAR_SYNC, tint = palette.accentPrimary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Calendar Sync",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = if (syncConfig.syncEnabled) {
                                        "On (${syncConfig.syncMode.label}) • $cachedEventCount event(s)"
                                    } else {
                                        "Off • Show meetings & events in calendar"
                                    },
                                    color = if (syncConfig.syncEnabled) palette.accentPositive else palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsRowIcon(
                                type = if (isCalendarSyncExpanded) SettingIconType.CHEVRON_UP else SettingIconType.CHEVRON_DOWN,
                                tint = palette.accentPrimary,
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
                                    color = palette.dividerColor
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Sync Calendar Events & Meetings",
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Includes Google Calendar, Zoom, Teams & Meet events on device",
                                            color = palette.textSecondary,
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
                                                lastDiagnosticText = null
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
                                            checkedThumbColor = palette.switchThumbChecked,
                                            checkedTrackColor = palette.switchTrackChecked,
                                            uncheckedThumbColor = palette.switchThumbUnchecked,
                                            uncheckedTrackColor = palette.switchTrackUnchecked,
                                            uncheckedBorderColor = palette.switchBorderUnchecked
                                        )
                                    )
                                }

                                if (!hasCalendarPermission) {
                                    Surface(
                                        color = palette.subtleBoxBg,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(12.dp))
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
                                                color = palette.textSecondary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    runtimePermissionLauncher.launch(Manifest.permission.READ_CALENDAR)
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = palette.accentPrimary,
                                                    contentColor = palette.onAccentPrimary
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
                                                    selectedContainerColor = palette.accentPrimary.copy(alpha = 0.22f),
                                                    selectedLabelColor = palette.accentPrimary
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
                                            color = palette.subtleBoxBg,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(12.dp))
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Choose Accounts / Calendars on Device",
                                                    color = palette.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )

                                                if (deviceAccounts.isEmpty()) {
                                                    Text(
                                                        text = "No calendar accounts found on this device.",
                                                        color = palette.textSecondary,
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
                                                                    checkedColor = palette.accentPrimary,
                                                                    checkmarkColor = palette.onAccentPrimary,
                                                                    uncheckedColor = palette.textSecondary
                                                                )
                                                            )
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Column(modifier = Modifier.weight(1f)) {
                                                                Text(
                                                                    text = acc.accountName,
                                                                    color = palette.textPrimary,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    fontSize = 12.sp,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                                if (acc.displayName != acc.accountName) {
                                                                    Text(
                                                                        text = acc.displayName,
                                                                        color = palette.textSecondary,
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
                                            color = palette.textSecondary,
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
                                                val accounts = GoogleCalendarSync.getDeviceAccounts(context)
                                                deviceAccounts = accounts
                                                val matchedCount = when (enabledCfg.syncMode) {
                                                    CalendarSyncMode.ALL_ACCOUNTS -> accounts.size
                                                    CalendarSyncMode.CUSTOM_ACCOUNTS -> accounts.count { it.uniqueKey in enabledCfg.selectedAccountKeys }
                                                }
                                                val synced = GoogleCalendarSync.syncEventsNow(context, enabledCfg)
                                                syncConfig = GoogleCalendarSync.loadConfig(context)
                                                cachedEventCount = synced.size

                                                val summary = buildSyncDiagnosticSummary(synced, matchedCount)
                                                lastDiagnosticText = summary
                                                Log.d("TatkshanaCalSync", summary)
                                                synced.forEach { ev ->
                                                    Log.d(
                                                        "TatkshanaCalSync",
                                                        "Event: title=${ev.title}, start=${Date(ev.startMillis)}, acc=${ev.accountName}, cal=${ev.calendarName}"
                                                    )
                                                }
                                                Toast.makeText(
                                                    context,
                                                    summary,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = palette.accentPrimary,
                                                contentColor = palette.onAccentPrimary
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

                                    if (!lastDiagnosticText.isNullOrBlank()) {
                                        Surface(
                                            color = palette.subtleBoxBg,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(10.dp))
                                        ) {
                                            Text(
                                                text = lastDiagnosticText.orEmpty(),
                                                color = palette.accentPrimary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "battery_monitoring_card") {
                val (currentPct, isChargingNow) = liveBatteryStatus
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.borderColor, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isBatteryMonitorExpanded = !isBatteryMonitorExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(
                                type = SettingIconType.BATTERY,
                                tint = if (batteryConfig.enabled) palette.accentWarning else palette.accentPrimary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Battery Monitoring",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = if (batteryConfig.enabled) {
                                        "On • Alert at ${batteryConfig.minPercent}% & every 5% drop"
                                    } else {
                                        "Off • Low-battery reminder alerts"
                                    },
                                    color = if (batteryConfig.enabled) palette.accentPositive else palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = batteryConfig.enabled,
                                onCheckedChange = { enable ->
                                    BatteryMonitorStorage.setEnabled(context, enable)
                                    batteryConfig = BatteryMonitorStorage.loadConfig(context)
                                    BatteryMonitorService.syncServiceState(context)
                                    if (enable) {
                                        isBatteryMonitorExpanded = true
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.switchThumbChecked,
                                    checkedTrackColor = palette.switchTrackChecked,
                                    uncheckedThumbColor = palette.switchThumbUnchecked,
                                    uncheckedTrackColor = palette.switchTrackUnchecked,
                                    uncheckedBorderColor = palette.switchBorderUnchecked
                                )
                            )
                        }

                        AnimatedVisibility(
                            visible = batteryConfig.enabled && isBatteryMonitorExpanded,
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
                                    color = palette.dividerColor
                                )

                                Text(
                                    text = "Minimum Battery % Alert Limit",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )

                                BatteryThresholdStringKnob(
                                    percent = batteryConfig.minPercent,
                                    palette = palette,
                                    onPercentChange = { updatedPct ->
                                        batteryConfig = batteryConfig.copy(minPercent = updatedPct)
                                    },
                                    onDragFinished = { finalPct ->
                                        BatteryMonitorStorage.setMinPercent(context, finalPct)
                                        batteryConfig = BatteryMonitorStorage.loadConfig(context)
                                        BatteryMonitorService.syncServiceState(context)
                                    }
                                )

                                Surface(
                                    color = palette.subtleBoxBg,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.borderSubtleColor, RoundedCornerShape(12.dp))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        val nextDrop = (batteryConfig.minPercent - 5).coerceAtLeast(0)
                                        Text(
                                            text = "How alerts behave:",
                                            color = palette.textPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            text = "• Triggers at ${batteryConfig.minPercent}% and again every 5% drop (e.g. ${batteryConfig.minPercent}%, $nextDrop%, ...).",
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "• Alert pop-up runs for 20 seconds with Stop Battery Monitor and Skip for Now options.",
                                            color = palette.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "• Pauses automatically while plugged in / charging.",
                                            color = palette.accentPositive,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Current battery: $currentPct% (${if (isChargingNow) "Charging — alerts paused" else "On battery"})",
                                            color = if (isChargingNow) palette.accentPositive else palette.accentPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                Button(
                                    onClick = { BatteryMonitorService.triggerTestAlert(context) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.accentWarning,
                                        contentColor = palette.onAccentPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Test Alert Now (20s)",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "theme_selection_card") {
                Surface(
                    color = palette.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, palette.borderColor, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isThemeExpanded = !isThemeExpanded }
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            SettingsRowIcon(type = SettingIconType.THEME, tint = palette.accentPrimary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "App Theme",
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "${themeMode.label} • Tap to ${if (isThemeExpanded) "collapse" else "change theme"}",
                                    color = palette.accentPrimary,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            SettingsRowIcon(
                                type = if (isThemeExpanded) SettingIconType.CHEVRON_UP else SettingIconType.CHEVRON_DOWN,
                                tint = palette.accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = isThemeExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = palette.dividerColor
                                )

                                AppThemeMode.entries.forEach { mode ->
                                    ThemeOptionSwatchCard(
                                        mode = mode,
                                        selected = mode == themeMode,
                                        palette = palette,
                                        onSelect = {
                                            ThemeStorage.saveThemeMode(context, mode)
                                            onThemeModeChange(mode)
                                        }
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

@Composable
private fun PermissionSwitchRow(
    row: PermissionSettingRow,
    checked: Boolean,
    palette: TatkshanaPalette,
    onToggle: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        SettingsRowIcon(type = row.iconType, tint = palette.accentPrimary)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title,
                color = palette.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = row.subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.switchThumbChecked,
                checkedTrackColor = palette.switchTrackChecked,
                uncheckedThumbColor = palette.switchThumbUnchecked,
                uncheckedTrackColor = palette.switchTrackUnchecked,
                uncheckedBorderColor = palette.switchBorderUnchecked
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
package com.roopesh.tatkshana

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun FreeSpinWheel(
    label: String,
    items: List<String>,
    selectedIndex: Int,
    accent: Color,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = items.size
    if (count == 0) return

    val safeIndex = ((selectedIndex % count) + count) % count
    val rowHeight = 36.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    val totalHeight = rowHeight * 5
    val scope = rememberCoroutineScope()

    val wheelPos = remember { Animatable(0f) }

    LaunchedEffect(safeIndex) {
        if (!wheelPos.isRunning) {
            wheelPos.snapTo(0f)
        }
    }

    fun modIdx(raw: Int): Int = ((raw % count) + count) % count

    suspend fun settleToNearest(currentDeltaItems: Float) {
        val roundedSteps = currentDeltaItems.roundToInt()
        val targetDelta = roundedSteps.toFloat()
        wheelPos.animateTo(
            targetValue = targetDelta,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
        val finalIndex = modIdx(safeIndex + roundedSteps)
        wheelPos.snapTo(0f)
        if (finalIndex != safeIndex) {
            onSelectedIndexChange(finalIndex)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF475569)
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFEEF2F6))
                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(16.dp))
                .pointerInput(count, safeIndex) {
                    val velocityTracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            scope.launch { wheelPos.stop() }
                        },
                        onDragEnd = {
                            val velItemsPerSec = velocityTracker.calculateVelocity().y / rowPx
                            val initialItemVel = -velItemsPerSec * 0.45f
                            scope.launch {
                                if (abs(initialItemVel) > 0.6f) {
                                    val decayResult = wheelPos.animateDecay(
                                        initialVelocity = initialItemVel,
                                        animationSpec = exponentialDecay(
                                            frictionMultiplier = 1.15f,
                                            absVelocityThreshold = 0.1f
                                        )
                                    )
                                    settleToNearest(decayResult.endState.value)
                                } else {
                                    settleToNearest(wheelPos.value)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { settleToNearest(wheelPos.value) }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val deltaItems = -dragAmount.y / rowPx
                            scope.launch {
                                wheelPos.snapTo(wheelPos.value + deltaItems)
                            }
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White)
                    .border(1.5.dp, accent, RoundedCornerShape(11.dp))
            )

            val centerFloat = safeIndex.toFloat() + wheelPos.value
            val centerNearest = centerFloat.roundToInt()

            for (offset in -2..2) {
                val itemIdx = modIdx(centerNearest + offset)
                val exactPos = (centerNearest + offset).toFloat() - centerFloat
                val yPx = exactPos * rowPx
                val distFromCenter = abs(exactPos)

                val textColor = when {
                    distFromCenter < 0.55f -> Color(0xFF0F172A)
                    distFromCenter < 1.5f -> Color(0xFF475569)
                    else -> Color(0xFF94A3B8)
                }
                val textSize = when {
                    distFromCenter < 0.55f -> 20.sp
                    distFromCenter < 1.5f -> 15.sp
                    else -> 12.sp
                }
                val fontWeight = if (distFromCenter < 0.55f) FontWeight.ExtraBold else FontWeight.Medium

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset(0, yPx.roundToInt()) }
                        .fillMaxWidth()
                        .height(rowHeight)
                        .clickable {
                            val stepDiff = (centerNearest + offset) - safeIndex
                            scope.launch {
                                val target = stepDiff.toFloat()
                                wheelPos.animateTo(
                                    targetValue = target,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                                val nextIdx = modIdx(safeIndex + stepDiff)
                                wheelPos.snapTo(0f)
                                onSelectedIndexChange(nextIdx)
                            }
                        }
                ) {
                    Text(
                        text = items[itemIdx],
                        fontSize = textSize,
                        fontWeight = fontWeight,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
fun WallClockDisplay(
    hour24: Int,
    minute: Int,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(148.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(2.dp, Color(0xFFCBD5E1), CircleShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 10f

                drawCircle(
                    color = Color(0xFFF1F5F9),
                    radius = radius,
                    center = center
                )
                drawCircle(
                    color = Color(0xFFCBD5E1),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2f)
                )

                for (h in 0 until 12) {
                    val rad = (h * 30.0 - 90.0) * PI / 180.0
                    val isCardinal = h % 3 == 0
                    val inner = if (isCardinal) radius - 12f else radius - 7f
                    drawLine(
                        color = if (isCardinal) Color(0xFF0F172A) else Color(0xFF94A3B8),
                        start = Offset(
                            center.x + (inner * cos(rad)).toFloat(),
                            center.y + (inner * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (radius * cos(rad)).toFloat(),
                            center.y + (radius * sin(rad)).toFloat()
                        ),
                        strokeWidth = if (isCardinal) 3f else 1.8f,
                        cap = StrokeCap.Round
                    )
                }

                val hourVal = (hour24 % 12) + (minute / 60f)
                val hourRad = (hourVal * 30.0 - 90.0) * PI / 180.0
                val hourEnd = Offset(
                    center.x + (radius * 0.50f * cos(hourRad)).toFloat(),
                    center.y + (radius * 0.50f * sin(hourRad)).toFloat()
                )
                drawLine(
                    color = Color(0xFFD97706),
                    start = center,
                    end = hourEnd,
                    strokeWidth = 7f,
                    cap = StrokeCap.Round
                )

                val minRad = (minute * 6.0 - 90.0) * PI / 180.0
                val minEnd = Offset(
                    center.x + (radius * 0.78f * cos(minRad)).toFloat(),
                    center.y + (radius * 0.78f * sin(minRad)).toFloat()
                )
                drawLine(
                    color = Color(0xFF0284C7),
                    start = center,
                    end = minEnd,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )

                drawCircle(color = Color(0xFF0F172A), radius = 5.5f, center = center)
            }
        }

        Text(
            text = "Wall Clock Preview",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF64748B)
        )
    }
}

@Composable
fun FreshTimePickerSheet(
    titleText: String = "Pick Alarm Time",
    initialHour24: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var hour24 by remember { mutableIntStateOf(initialHour24.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    val isPm = hour24 >= 12
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }

    val hourItems = remember { (1..12).map { String.format(Locale.getDefault(), "%02d", it) } }
    val minuteItems = remember { (0..59).map { String.format(Locale.getDefault(), "%02d", it) } }

    fun apply12Hour(h12: Int, pm: Boolean) {
        hour24 = if (pm) {
            if (h12 == 12) 12 else h12 + 12
        } else {
            if (h12 == 12) 0 else h12
        }
    }

    val formattedTime = remember(hour24, minute) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
        }
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(cal.time)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xFFCBD5E1), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = titleText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "Slide wheels freely to set time",
                            fontSize = 11.sp,
                            color = Color(0xFF64748B)
                        )
                    }

                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = formattedTime,
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FreeSpinWheel(
                        label = "HOUR",
                        items = hourItems,
                        selectedIndex = (hour12 - 1).coerceIn(0, 11),
                        accent = Color(0xFFD97706),
                        onSelectedIndexChange = { idx -> apply12Hour(idx + 1, isPm) },
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = ":",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF0F172A),
                        modifier = Modifier.padding(top = 16.dp)
                    )

                    FreeSpinWheel(
                        label = "MINUTE",
                        items = minuteItems,
                        selectedIndex = minute.coerceIn(0, 59),
                        accent = Color(0xFF0284C7),
                        onSelectedIndexChange = { idx -> minute = idx },
                        modifier = Modifier.weight(1f)
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 16.dp)
                    ) {
                        FilterChip(
                            selected = !isPm,
                            onClick = { apply12Hour(hour12, false) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFFEEF2F6),
                                labelColor = Color(0xFF334155),
                                selectedContainerColor = Color(0xFF0F172A),
                                selectedLabelColor = Color.White
                            ),
                            label = { Text("AM", fontWeight = FontWeight.Bold) }
                        )
                        FilterChip(
                            selected = isPm,
                            onClick = { apply12Hour(hour12, true) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFFEEF2F6),
                                labelColor = Color(0xFF334155),
                                selectedContainerColor = Color(0xFF0F172A),
                                selectedLabelColor = Color.White
                            ),
                            label = { Text("PM", fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                WallClockDisplay(
                    hour24 = hour24,
                    minute = minute,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = Color(0xFF475569), fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onConfirm(hour24, minute) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0F172A),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Done", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

data class CalendarDayCell(
    val dayOfMonth: Int?,
    val epochDayKey: Long?
)

@Composable
fun RandomCalendarPatternDialog(
    initialYear: Int,
    initialMonth: Int,
    initialPickedKeys: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit
) {
    var viewYear by remember { mutableIntStateOf(initialYear) }
    var viewMonth by remember { mutableIntStateOf(initialMonth.coerceIn(0, 11)) }
    val pickedKeys = remember {
        mutableStateListOf<Long>().apply { addAll(initialPickedKeys.sorted()) }
    }

    val monthsShort = remember {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
    val weekHeaders = remember { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") }

    fun toDayKey(y: Int, m: Int, d: Int): Long =
        y.toLong() * 10_000L + (m + 1).toLong() * 100L + d.toLong()

    fun formatKey(key: Long): String {
        val y = (key / 10_000L).toInt()
        val m = ((key % 10_000L) / 100L).toInt() - 1
        val d = (key % 100L).toInt()
        val cal = Calendar.getInstance().apply { set(y, m.coerceIn(0, 11), d.coerceIn(1, 31)) }
        return SimpleDateFormat("dd MMM", Locale.getDefault()).format(cal.time)
    }

    val calendarCells = remember(viewYear, viewMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, viewYear)
            set(Calendar.MONTH, viewMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val leadingBlanks = (firstDayOfWeek + 5) % 7
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        buildList {
            repeat(leadingBlanks) {
                add(CalendarDayCell(dayOfMonth = null, epochDayKey = null))
            }
            for (d in 1..daysInMonth) {
                add(CalendarDayCell(dayOfMonth = d, epochDayKey = toDayKey(viewYear, viewMonth, d)))
            }
        }
    }

    fun pickRandomDaysInCurrentMonth(count: Int = 7) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, viewYear)
            set(Calendar.MONTH, viewMonth)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val candidates = (1..maxDay).shuffled(Random(System.nanoTime())).take(count.coerceAtMost(maxDay))
        val newKeys = candidates.map { toDayKey(viewYear, viewMonth, it) }
        newKeys.forEach { key ->
            if (!pickedKeys.contains(key)) pickedKeys.add(key)
        }
        pickedKeys.sort()
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141C2B)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Random & Custom Calendar",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFF8FAFC)
                        )
                        Text(
                            text = "Tap any dates or generate a random pattern",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Surface(
                        color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${pickedKeys.size} picked",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            if (viewMonth == 0) {
                                viewMonth = 11
                                viewYear -= 1
                            } else {
                                viewMonth -= 1
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("◀", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    }

                    Text(
                        text = "${monthsShort[viewMonth]} $viewYear",
                        color = Color(0xFFF8FAFC),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )

                    OutlinedButton(
                        onClick = {
                            if (viewMonth == 11) {
                                viewMonth = 0
                                viewYear += 1
                            } else {
                                viewMonth += 1
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("▶", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { pickRandomDaysInCurrentMonth(7) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFBBF24),
                            contentColor = Color(0xFF1F1602)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("🎲 Random 7 Days", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = { pickedKeys.clear() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(0.7f)
                    ) {
                        Text("Clear", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    weekHeaders.forEach { header ->
                        Text(
                            text = header,
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(7),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                ) {
                    items(calendarCells) { cell ->
                        val key = cell.epochDayKey
                        val day = cell.dayOfMonth
                        if (day == null || key == null) {
                            Box(modifier = Modifier.aspectRatio(1f))
                        } else {
                            val isSelected = pickedKeys.contains(key)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) Color(0xFF38BDF8) else Color(0xFF0F1623)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) Color(0xFF38BDF8) else Color(0xFF233046),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            pickedKeys.remove(key)
                                        } else {
                                            pickedKeys.add(key)
                                            pickedKeys.sort()
                                        }
                                    }
                            ) {
                                Text(
                                    text = day.toString(),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = if (isSelected) Color(0xFF06131C) else Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }

                if (pickedKeys.isNotEmpty()) {
                    val previewText = pickedKeys.sorted().take(8).joinToString(", ") { formatKey(it) }
                    val extra = if (pickedKeys.size > 8) " +${pickedKeys.size - 8} more" else ""
                    Text(
                        text = "Selected: $previewText$extra",
                        color = Color(0xFF34D399),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                    Button(
                        onClick = { onConfirm(pickedKeys.toSet()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF38BDF8),
                            contentColor = Color(0xFF06131C)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Pattern", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}
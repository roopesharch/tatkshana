package com.roopesh.tatkshana

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

enum class HighAlertChallengeType(
    val id: String,
    val label: String,
    val shortHint: String
) {
    RANDOM("RANDOM", "Random Mix", "Picks one of the 6 varieties when the alarm rings"),
    MATH("MATH", "Math Calculation", "Solve an addition puzzle"),
    SLIDE_PUZZLE("SLIDE_PUZZLE", "Slide Tile Puzzle", "Slide tiles 1–8 into order (empty slot last)"),
    CORRECT_PICTURE("CORRECT_PICTURE", "Correct Picture", "Pick the matching target picture card"),
    PATTERN_SEQUENCE("PATTERN_SEQUENCE", "Pattern Sequence", "Complete the next item in the sequence"),
    MEMORY_RECALL("MEMORY_RECALL", "Memory Recall", "Memorize highlighted tiles, then tap them back"),
    COLOR_WORD_MATCH("COLOR_WORD_MATCH", "Color–Word Match", "Match the ink color or word under the rule");

    companion object {
        val selectableVarieties: List<HighAlertChallengeType> = listOf(
            MATH,
            SLIDE_PUZZLE,
            CORRECT_PICTURE,
            PATTERN_SEQUENCE,
            MEMORY_RECALL,
            COLOR_WORD_MATCH
        )

        fun fromId(raw: String?): HighAlertChallengeType {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: MATH
        }
    }
}

object HighAlertChallengeStorage {
    private const val PREFS_NAME = "tatkshana_prefs"
    private const val PREFIX = "high_alert_challenge_"

    fun getChallengeType(context: Context, taskId: String): HighAlertChallengeType {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return HighAlertChallengeType.fromId(prefs.getString(PREFIX + taskId, null))
    }

    fun setChallengeType(context: Context, taskId: String, type: HighAlertChallengeType) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(PREFIX + taskId, type.id).apply()
    }

    fun removeForTask(context: Context, taskId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(PREFIX + taskId).apply()
    }

    fun retainTaskIds(context: Context, activeTaskIds: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val keysToRemove = prefs.all.keys.filter { it.startsWith(PREFIX) }
            .filter { key -> key.removePrefix(PREFIX) !in activeTaskIds }
        if (keysToRemove.isNotEmpty()) {
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.apply()
        }
    }

    fun resolveForRinging(context: Context, taskId: String): HighAlertChallengeType {
        val stored = getChallengeType(context, taskId)
        return if (stored == HighAlertChallengeType.RANDOM) {
            HighAlertChallengeChallengePicker.pickRandom()
        } else {
            stored
        }
    }
}

private object HighAlertChallengeChallengePicker {
    fun pickRandom(): HighAlertChallengeType {
        val list = HighAlertChallengeType.selectableVarieties
        return list[Random.nextInt(list.size)]
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighAlertChallengeSelectorCard(
    selectedType: HighAlertChallengeType,
    palette: TatkshanaPalette,
    onSelect: (HighAlertChallengeType) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.subtleBoxBg)
            .border(1.dp, palette.accentWarning.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Text(
            text = "HIGH ALERT CHALLENGE TYPE",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = palette.accentWarning
        )
        Text(
            text = selectedType.shortHint,
            fontSize = 11.sp,
            color = palette.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            HighAlertChallengeType.entries.forEach { type ->
                val selected = type == selectedType
                Surface(
                    color = if (selected) palette.accentWarning.copy(alpha = 0.22f) else palette.cardBg,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) palette.accentWarning else palette.borderSubtleColor,
                            shape = RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelect(type) }
                ) {
                    Text(
                        text = type.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (selected) palette.accentWarning else palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun HighAlertChallengeGate(
    challengeType: HighAlertChallengeType,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val accent = Color(0xFFFBBF24)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "CHALLENGE: ${challengeType.label.uppercase()}",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = accent,
                letterSpacing = 1.sp
            )
            if (isSolved) {
                Surface(
                    color = Color(0xFF22C55E).copy(alpha = 0.2f),
                    shape = CircleShape
                ) {
                    Text(
                        text = "SOLVED",
                        color = Color(0xFF34D399),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        when (challengeType) {
            HighAlertChallengeType.MATH,
            HighAlertChallengeType.RANDOM -> MathChallengeContent(accent, isSolved, onSolved)

            HighAlertChallengeType.SLIDE_PUZZLE -> SlideTilePuzzleContent(accent, isSolved, onSolved)

            HighAlertChallengeType.CORRECT_PICTURE -> CorrectPictureChallengeContent(accent, isSolved, onSolved)

            HighAlertChallengeType.PATTERN_SEQUENCE -> PatternSequenceChallengeContent(accent, isSolved, onSolved)

            HighAlertChallengeType.MEMORY_RECALL -> MemoryRecallChallengeContent(accent, isSolved, onSolved)

            HighAlertChallengeType.COLOR_WORD_MATCH -> ColorWordChallengeContent(accent, isSolved, onSolved)
        }
    }
}

@Composable
private fun MathChallengeContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val numA = remember { Random.nextInt(12, 39) }
    val numB = remember { Random.nextInt(11, 29) }
    var answer by remember { mutableStateOf("") }

    LaunchedEffect(answer, isSolved) {
        if (!isSolved && answer.trim().toIntOrNull() == numA + numB) {
            onSolved()
        }
    }

    Text(
        text = "Solve $numA + $numB to unlock stop",
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = Color(0xFFF8FAFC)
    )
    OutlinedTextField(
        value = answer,
        onValueChange = { answer = it },
        label = { Text("Enter Answer") },
        singleLine = true,
        enabled = !isSolved,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent,
            unfocusedBorderColor = Color(0xFF2B3A52),
            focusedLabelColor = accent,
            unfocusedLabelColor = Color(0xFF94A3B8),
            focusedTextColor = Color(0xFFF8FAFC),
            unfocusedTextColor = Color(0xFFF1F5F9),
            cursorColor = accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SlideTilePuzzleContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val goal = listOf(1, 2, 3, 4, 5, 6, 7, 8, 0)
    val tiles = remember {
        mutableStateListOf<Int>().apply {
            val board = goal.toMutableList()
            var blank = 8
            var prevBlank = -1
            repeat(18) {
                val r = blank / 3
                val c = blank % 3
                val neighbors = buildList {
                    if (r > 0) add((r - 1) * 3 + c)
                    if (r < 2) add((r + 1) * 3 + c)
                    if (c > 0) add(r * 3 + (c - 1))
                    if (c < 2) add(r * 3 + (c + 1))
                }.filter { it != prevBlank }
                val next = neighbors[Random.nextInt(neighbors.size)]
                board[blank] = board[next]
                board[next] = 0
                prevBlank = blank
                blank = next
            }
            if (board == goal) {
                board[6] = 0
                board[8] = 7
            }
            addAll(board)
        }
    }

    fun tryMove(index: Int) {
        if (isSolved) return
        val blankIndex = tiles.indexOf(0)
        val r1 = index / 3
        val c1 = index % 3
        val r2 = blankIndex / 3
        val c2 = blankIndex % 3
        val adjacent = (r1 == r2 && kotlin.math.abs(c1 - c2) == 1) ||
                (c1 == c2 && kotlin.math.abs(r1 - r2) == 1)
        if (!adjacent) return
        val tmp = tiles[index]
        tiles[index] = 0
        tiles[blankIndex] = tmp
        if (tiles.toList() == goal) {
            onSolved()
        }
    }

    Text(
        text = "Slide tiles into 1–8 order (blank bottom-right)",
        fontSize = 13.sp,
        color = Color(0xFFE2E8F0)
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until 3) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 3) {
                    val idx = row * 3 + col
                    val value = tiles[idx]
                    val isBlank = value == 0
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.25f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isBlank) Color(0xFF0E131D) else Color(0xFF272219))
                            .border(
                                BorderStroke(1.dp, if (isBlank) Color(0xFF222B3A) else accent.copy(alpha = 0.65f)),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !isBlank && !isSolved) { tryMove(idx) }
                    ) {
                        if (!isBlank) {
                            Text(
                                text = value.toString(),
                                color = Color(0xFFF8FAFC),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }

    OutlinedButton(
        onClick = { onSolved() },
        enabled = !isSolved,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Skip Slide Puzzle (Verify)", color = accent, fontSize = 12.sp)
    }
}

private data class PictureOption(
    val id: String,
    val glyph: String,
    val name: String,
    val tint: Color
)

@Composable
private fun CorrectPictureChallengeContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val catalog = remember {
        listOf(
            PictureOption("rocket", "🚀", "Rocket", Color(0xFF38BDF8)),
            PictureOption("key", "🔑", "Key", Color(0xFFFBBF24)),
            PictureOption("sun", "☀️", "Sun", Color(0xFFF97316)),
            PictureOption("leaf", "🍃", "Leaf", Color(0xFF34D399)),
            PictureOption("bell", "🔔", "Bell", Color(0xFFA78BFA)),
            PictureOption("anchor", "⚓", "Anchor", Color(0xFF60A5FA))
        )
    }
    val options = remember { catalog.shuffled().take(4) }
    val target = remember { options[Random.nextInt(options.size)] }
    var wrongTapId by remember { mutableStateOf<String?>(null) }

    Text(
        text = "Tap the picture of: ${target.name}",
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = Color(0xFFF8FAFC)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        options.forEach { option ->
            val isWrong = wrongTapId == option.id
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(0.95f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        when {
                            isSolved && option.id == target.id -> Color(0xFF143324)
                            isWrong -> Color(0xFF3A161A)
                            else -> Color(0xFF141B29)
                        }
                    )
                    .border(
                        1.5.dp,
                        when {
                            isSolved && option.id == target.id -> Color(0xFF34D399)
                            isWrong -> Color(0xFFF87171)
                            else -> accent.copy(alpha = 0.4f)
                        },
                        RoundedCornerShape(14.dp)
                    )
                    .clickable(enabled = !isSolved) {
                        if (option.id == target.id) {
                            wrongTapId = null
                            onSolved()
                        } else {
                            wrongTapId = option.id
                        }
                    }
                    .padding(6.dp)
            ) {
                Text(text = option.glyph, fontSize = 28.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = option.name,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE2E8F0),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PatternSequenceChallengeContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val start = remember { Random.nextInt(2, 10) }
    val step = remember { Random.nextInt(2, 5) }
    val sequence = listOf(start, start + step, start + step * 2, start + step * 3)
    val correct = start + step * 4
    val choices = remember {
        (setOf(correct, correct + step, (correct - step).coerceAtLeast(1), correct + 1))
            .toList()
            .shuffled()
    }
    var wrongChoice by remember { mutableStateOf<Int?>(null) }

    Text(
        text = "Complete the pattern: ${sequence.joinToString("  →  ")}  →  ?",
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = Color(0xFFF8FAFC)
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        choices.forEach { value ->
            val isWrong = wrongChoice == value
            Button(
                onClick = {
                    if (value == correct) {
                        wrongChoice = null
                        onSolved()
                    } else {
                        wrongChoice = value
                    }
                },
                enabled = !isSolved,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isWrong) Color(0xFF7F1D1D) else Color(0xFF1E293B),
                    contentColor = Color(0xFFF8FAFC)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(text = value.toString(), fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun MemoryRecallChallengeContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val targetIndices = remember {
        (0..8).shuffled().take(3).toSet()
    }
    var showingHint by remember { mutableStateOf(true) }
    val picked = remember { mutableStateListOf<Int>() }

    LaunchedEffect(Unit) {
        delay(2200L)
        showingHint = false
    }

    Text(
        text = if (showingHint) {
            "Memorize the 3 highlighted tiles..."
        } else {
            "Tap the 3 tiles that were highlighted (${picked.size}/3)"
        },
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = Color(0xFFF8FAFC)
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until 3) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (col in 0 until 3) {
                    val idx = row * 3 + col
                    val highlighted = (showingHint && idx in targetIndices) || (!showingHint && idx in picked)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.4f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (highlighted) accent.copy(alpha = 0.35f) else Color(0xFF141B29))
                            .border(
                                1.5.dp,
                                if (highlighted) accent else Color(0xFF283548),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !showingHint && !isSolved) {
                                if (idx in targetIndices) {
                                    if (idx !in picked) picked.add(idx)
                                    if (picked.size == targetIndices.size) onSolved()
                                } else {
                                    picked.clear()
                                    showingHint = true
                                }
                            }
                    ) {
                        if (!showingHint && idx in picked) {
                            Text("✓", color = Color(0xFF34D399), fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(showingHint) {
        if (showingHint && picked.isEmpty()) {
            delay(1800L)
            showingHint = false
        }
    }
}

private data class ColorChoice(val label: String, val color: Color)

@Composable
private fun ColorWordChallengeContent(
    accent: Color,
    isSolved: Boolean,
    onSolved: () -> Unit
) {
    val paletteChoices = remember {
        listOf(
            ColorChoice("RED", Color(0xFFEF4444)),
            ColorChoice("BLUE", Color(0xFF3B82F6)),
            ColorChoice("GREEN", Color(0xFF22C55E)),
            ColorChoice("YELLOW", Color(0xFFEAB308))
        )
    }
    val wordChoice = remember { paletteChoices[Random.nextInt(paletteChoices.size)] }
    val inkChoice = remember {
        paletteChoices.filter { it.label != wordChoice.label }
            .let { it[Random.nextInt(it.size)] }
    }
    var wrongLabel by remember { mutableStateOf<String?>(null) }

    Text(
        text = "Tap the INK COLOR (not the word):",
        fontSize = 13.sp,
        color = Color(0xFFCBD5E1)
    )
    Text(
        text = wordChoice.label,
        color = inkChoice.color,
        fontSize = 28.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        paletteChoices.forEach { choice ->
            val isWrong = wrongLabel == choice.label
            Button(
                onClick = {
                    if (choice.label == inkChoice.label) {
                        wrongLabel = null
                        onSolved()
                    } else {
                        wrongLabel = choice.label
                    }
                },
                enabled = !isSolved,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isWrong) Color(0xFF7F1D1D) else Color(0xFF1E293B),
                    contentColor = choice.color
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(choice.label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
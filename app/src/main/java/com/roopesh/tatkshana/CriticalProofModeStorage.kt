package com.roopesh.tatkshana

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class CriticalProofMode(
    val id: String,
    val label: String,
    val shortHint: String
) {
    PHOTO("PHOTO", "Photo", "Capture a stamped photo to dismiss"),
    VIDEO("VIDEO", "Video", "Record a video to dismiss"),
    VOICE_RECORD("VOICE_RECORD", "Voice Record", "Record a voice note (asks for microphone access)"),
    PHOTO_AND_NOTE("PHOTO_AND_NOTE", "Photo + Note", "Stamped photo plus a short completion note"),
    PHOTO_OR_VOICE_CHECKLIST(
        "PHOTO_OR_VOICE_CHECKLIST",
        "Photo/Voice + Checklist",
        "All checklist items + photo or voice note"
    );

    companion object {
        fun fromId(raw: String?): CriticalProofMode {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: PHOTO
        }
    }
}

object CriticalProofModeStorage {
    private const val PREFS_NAME = "tatkshana_prefs"
    private const val PREFIX = "critical_proof_mode_"

    fun getMode(context: Context, taskId: String): CriticalProofMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return CriticalProofMode.fromId(prefs.getString(PREFIX + taskId, null))
    }

    fun setMode(context: Context, taskId: String, mode: CriticalProofMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(PREFIX + taskId, mode.id).apply()
    }

    fun removeForTask(context: Context, taskId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(PREFIX + taskId).apply()
    }

    fun retainTaskIds(context: Context, activeTaskIds: Set<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val keysToRemove = prefs.all.keys
            .filter { it.startsWith(PREFIX) }
            .filter { key -> key.removePrefix(PREFIX) !in activeTaskIds }
        if (keysToRemove.isNotEmpty()) {
            val editor = prefs.edit()
            keysToRemove.forEach { editor.remove(it) }
            editor.apply()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CriticalProofModeSelectorCard(
    selectedMode: CriticalProofMode,
    palette: TatkshanaPalette,
    onSelect: (CriticalProofMode) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.subtleBoxBg)
            .border(1.dp, palette.accentDanger.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Text(
            text = "CRITICAL PROOF REQUIREMENT",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            color = palette.accentDanger
        )
        Text(
            text = selectedMode.shortHint,
            fontSize = 11.sp,
            color = palette.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            CriticalProofMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                Surface(
                    color = if (selected) palette.accentDanger.copy(alpha = 0.20f) else palette.cardBg,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) palette.accentDanger else palette.borderSubtleColor,
                            shape = RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelect(mode) }
                ) {
                    Text(
                        text = mode.label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (selected) palette.accentDanger else palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
package com.roopesh.tatkshana

import android.content.Context
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(
    val id: String,
    val label: String,
    val subtitle: String
) {
    LIGHT(
        id = "LIGHT",
        label = "Light",
        subtitle = "Crisp daylight surfaces with clear dark typography"
    ),
    DARK(
        id = "DARK",
        label = "Dark",
        subtitle = "Deep slate surfaces with calm cyan highlights"
    ),
    COLORFUL(
        id = "COLORFUL",
        label = "Colorful",
        subtitle = "Alive, smoothly shifting vibrant hues across screens"
    );

    companion object {
        fun fromId(raw: String?): AppThemeMode {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LIGHT
        }
    }
}

data class TatkshanaPalette(
    val mode: AppThemeMode,
    val isLight: Boolean,
    val screenBg: Color,
    val screenGradientTop: Color,
    val screenGradientBottom: Color,
    val topBarBg: Color,
    val cardBg: Color,
    val cardInactiveBg: Color,
    val elevatedSurfaceBg: Color,
    val subtleBoxBg: Color,
    val chipUnselectedBg: Color,
    val borderColor: Color,
    val borderSubtleColor: Color,
    val dividerColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentPrimary: Color,
    val onAccentPrimary: Color,
    val accentSecondary: Color,
    val accentPositive: Color,
    val accentWarning: Color,
    val accentDanger: Color,
    val ringingBannerBg: Color,
    val switchThumbChecked: Color,
    val switchTrackChecked: Color,
    val switchThumbUnchecked: Color,
    val switchTrackUnchecked: Color,
    val switchBorderUnchecked: Color
) {
    fun screenGradientBrush(): Brush = Brush.verticalGradient(
        colors = listOf(screenGradientTop, screenGradientBottom)
    )
}

object ThemeStorage {
    private const val PREFS_NAME = "tatkshana_theme_prefs"
    private const val KEY_THEME_MODE = "app_theme_mode"

    fun loadThemeMode(context: Context): AppThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppThemeMode.fromId(prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.id))
    }

    fun saveThemeMode(context: Context, mode: AppThemeMode) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode.id).apply()
    }
}

@Composable
fun rememberTatkshanaPalette(themeMode: AppThemeMode): TatkshanaPalette {
    val cycleProgress by if (themeMode == AppThemeMode.COLORFUL) {
        val transition = rememberInfiniteTransition(label = "colorful_theme_shift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "colorful_theme_progress"
        )
    } else {
        remember(themeMode) { mutableStateOf(0f) }
    }

    val colorfulPrimary by if (themeMode == AppThemeMode.COLORFUL) {
        val transition = rememberInfiniteTransition(label = "colorful_primary_anim")
        transition.animateColor(
            initialValue = Color(0xFF38BDF8),
            targetValue = Color(0xFFF472B6),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "colorful_primary_color"
        )
    } else {
        remember(themeMode) { mutableStateOf(Color(0xFF38BDF8)) }
    }

    val colorfulSecondary by if (themeMode == AppThemeMode.COLORFUL) {
        val transition = rememberInfiniteTransition(label = "colorful_secondary_anim")
        transition.animateColor(
            initialValue = Color(0xFFFBBF24),
            targetValue = Color(0xFF34D399),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "colorful_secondary_color"
        )
    } else {
        remember(themeMode) { mutableStateOf(Color(0xFFFBBF24)) }
    }

    return remember(themeMode, cycleProgress, colorfulPrimary, colorfulSecondary) {
        when (themeMode) {
            AppThemeMode.DARK -> TatkshanaPalette(
                mode = AppThemeMode.DARK,
                isLight = false,
                screenBg = Color(0xFF0B0F17),
                screenGradientTop = Color(0xFF0B0F17),
                screenGradientBottom = Color(0xFF101827),
                topBarBg = Color(0xFF111827),
                cardBg = Color(0xFF1A2234),
                cardInactiveBg = Color(0xFF141B29),
                elevatedSurfaceBg = Color(0xFF1A2234),
                subtleBoxBg = Color(0xFF0F1623),
                chipUnselectedBg = Color(0xFF1A2234),
                borderColor = Color(0xFF334155).copy(alpha = 0.55f),
                borderSubtleColor = Color(0xFF263248),
                dividerColor = Color(0xFF263248),
                textPrimary = Color(0xFFF8FAFC),
                textSecondary = Color(0xFF94A3B8),
                textMuted = Color(0xFF64748B),
                accentPrimary = Color(0xFF38BDF8),
                onAccentPrimary = Color(0xFF06131C),
                accentSecondary = Color(0xFFFBBF24),
                accentPositive = Color(0xFF34D399),
                accentWarning = Color(0xFFFBBF24),
                accentDanger = Color(0xFFF87171),
                ringingBannerBg = Color(0xFF3A1219),
                switchThumbChecked = Color(0xFF06131C),
                switchTrackChecked = Color(0xFF38BDF8),
                switchThumbUnchecked = Color(0xFF94A3B8),
                switchTrackUnchecked = Color(0xFF0F1623),
                switchBorderUnchecked = Color(0xFF334155)
            )

            AppThemeMode.LIGHT -> TatkshanaPalette(
                mode = AppThemeMode.LIGHT,
                isLight = true,
                screenBg = Color(0xFFF4F7FB),
                screenGradientTop = Color(0xFFF8FAFC),
                screenGradientBottom = Color(0xFFEFF4FA),
                topBarBg = Color(0xFFFFFFFF),
                cardBg = Color(0xFFFFFFFF),
                cardInactiveBg = Color(0xFFF1F5F9),
                elevatedSurfaceBg = Color(0xFFF1F5F9),
                subtleBoxBg = Color(0xFFF8FAFC),
                chipUnselectedBg = Color(0xFFF1F5F9),
                borderColor = Color(0xFFCBD5E1),
                borderSubtleColor = Color(0xFFE2E8F0),
                dividerColor = Color(0xFFE2E8F0),
                textPrimary = Color(0xFF0F172A),
                textSecondary = Color(0xFF475569),
                textMuted = Color(0xFF64748B),
                accentPrimary = Color(0xFF0284C7),
                onAccentPrimary = Color(0xFFFFFFFF),
                accentSecondary = Color(0xFFD97706),
                accentPositive = Color(0xFF059669),
                accentWarning = Color(0xFFD97706),
                accentDanger = Color(0xFFDC2626),
                ringingBannerBg = Color(0xFFFEE2E2),
                switchThumbChecked = Color(0xFFFFFFFF),
                switchTrackChecked = Color(0xFF0284C7),
                switchThumbUnchecked = Color(0xFF475569),
                switchTrackUnchecked = Color(0xFFE2E8F0),
                switchBorderUnchecked = Color(0xFFCBD5E1)
            )

            AppThemeMode.COLORFUL -> {
                val shift = cycleProgress % 1f
                val bgTop = when ((cycleProgress.toInt()) % 3) {
                    0 -> androidx.compose.ui.graphics.lerp(Color(0xFF0D1326), Color(0xFF1B1035), shift)
                    1 -> androidx.compose.ui.graphics.lerp(Color(0xFF1B1035), Color(0xFF0B2529), shift)
                    else -> androidx.compose.ui.graphics.lerp(Color(0xFF0B2529), Color(0xFF0D1326), shift)
                }
                val bgBottom = when ((cycleProgress.toInt()) % 3) {
                    0 -> androidx.compose.ui.graphics.lerp(Color(0xFF171E3B), Color(0xFF2B1445), shift)
                    1 -> androidx.compose.ui.graphics.lerp(Color(0xFF2B1445), Color(0xFF10343B), shift)
                    else -> androidx.compose.ui.graphics.lerp(Color(0xFF10343B), Color(0xFF171E3B), shift)
                }
                val cardSurface = when ((cycleProgress.toInt()) % 3) {
                    0 -> androidx.compose.ui.graphics.lerp(Color(0xFF1B2442), Color(0xFF291848), shift)
                    1 -> androidx.compose.ui.graphics.lerp(Color(0xFF291848), Color(0xFF13363E), shift)
                    else -> androidx.compose.ui.graphics.lerp(Color(0xFF13363E), Color(0xFF1B2442), shift)
                }
                val subtleSurface = when ((cycleProgress.toInt()) % 3) {
                    0 -> androidx.compose.ui.graphics.lerp(Color(0xFF12182E), Color(0xFF1D1036), shift)
                    1 -> androidx.compose.ui.graphics.lerp(Color(0xFF1D1036), Color(0xFF0D262C), shift)
                    else -> androidx.compose.ui.graphics.lerp(Color(0xFF0D262C), Color(0xFF12182E), shift)
                }

                TatkshanaPalette(
                    mode = AppThemeMode.COLORFUL,
                    isLight = false,
                    screenBg = bgTop,
                    screenGradientTop = bgTop,
                    screenGradientBottom = bgBottom,
                    topBarBg = cardSurface,
                    cardBg = cardSurface,
                    cardInactiveBg = subtleSurface,
                    elevatedSurfaceBg = cardSurface,
                    subtleBoxBg = subtleSurface,
                    chipUnselectedBg = subtleSurface,
                    borderColor = colorfulPrimary.copy(alpha = 0.50f),
                    borderSubtleColor = colorfulSecondary.copy(alpha = 0.30f),
                    dividerColor = colorfulPrimary.copy(alpha = 0.25f),
                    textPrimary = Color(0xFFF8FAFC),
                    textSecondary = Color(0xFFCBD5E1),
                    textMuted = Color(0xFF94A3B8),
                    accentPrimary = colorfulPrimary,
                    onAccentPrimary = Color(0xFF06131C),
                    accentSecondary = colorfulSecondary,
                    accentPositive = Color(0xFF34D399),
                    accentWarning = colorfulSecondary,
                    accentDanger = Color(0xFFFB7185),
                    ringingBannerBg = Color(0xFF431328),
                    switchThumbChecked = Color(0xFF06131C),
                    switchTrackChecked = colorfulPrimary,
                    switchThumbUnchecked = Color(0xFFCBD5E1),
                    switchTrackUnchecked = subtleSurface,
                    switchBorderUnchecked = colorfulPrimary.copy(alpha = 0.40f)
                )
            }
        }
    }
}
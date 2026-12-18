package com.heartbeatstudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.heartbeatstudio.music.Mood

val HbBg = Color(0xFF0E0B1A)
val HbSurface = Color(0xFF1B1530)
val HbSurfaceHigh = Color(0xFF261E42)
val HbText = Color(0xFFF4F0FF)
val HbTextDim = Color(0xFFB9B0D6)   // ≥ 7:1 on HbBg
val HbHeart = Color(0xFFFF5C8A)
val HbGold = Color(0xFFFFD27A)
val HbCool = Color(0xFF7FA8FF)
val HbLive = Color(0xFFFF4D4D)

/** Bright (major) = warm colours, moody (minor) = cool colours. */
fun moodColors(mood: Mood): Pair<Color, Color> = when (mood) {
    Mood.MAJOR -> Color(0xFFFF8A5C) to Color(0xFFFF5C8A)
    Mood.MINOR -> Color(0xFF5C7CFF) to Color(0xFF9A6BFF)
}

fun moodLabel(mood: Mood) = if (mood == Mood.MAJOR) "Bright (major key)" else "Moody (minor key)"

@Composable
fun HeartbeatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = HbHeart,
            onPrimary = Color(0xFF2A0614),
            secondary = HbGold,
            onSecondary = Color(0xFF2A1B00),
            background = HbBg,
            onBackground = HbText,
            surface = HbSurface,
            onSurface = HbText,
            surfaceVariant = HbSurfaceHigh,
            onSurfaceVariant = HbTextDim,
            outline = Color(0xFF6F6494),
        ),
        content = content,
    )
}

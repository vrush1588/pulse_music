package com.heartbeatstudio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.heartbeatstudio.music.Mood
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

val HbBg = Color(0xFF0E0B1A)
val HbSurface = Color(0xFF1B1530)
val HbSurfaceHigh = Color(0xFF261E42)
val HbText = Color(0xFFF4F0FF)
val HbTextDim = Color(0xFFB9B0D6)   // ≥ 7:1 on HbBg
val HbHeart = Color(0xFFFF5C8A)
val HbGold = Color(0xFFFFD27A)
val HbCool = Color(0xFF7FA8FF)
val HbLive = Color(0xFFFF4D4D)
val HbMint = Color(0xFF5CF2C2)

/** Glass surface: translucent so the aurora shows through, still dark enough for 7:1 text. */
val HbGlass = Color(0xCC1B1530)

/** Bright (major) = warm colours, moody (minor) = cool colours. */
fun moodColors(mood: Mood): Pair<Color, Color> = when (mood) {
    Mood.MAJOR -> Color(0xFFFF8A5C) to Color(0xFFFF5C8A)
    Mood.MINOR -> Color(0xFF5C7CFF) to Color(0xFF9A6BFF)
}

fun moodLabel(mood: Mood) = if (mood == Mood.MAJOR) "Bright (major key)" else "Moody (minor key)"

/** The brand gradient: heart pink → warm orange → gold. */
val HbBrandBrush = Brush.linearGradient(listOf(HbHeart, Color(0xFFFF8A5C), HbGold))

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

/**
 * A slowly drifting "aurora" of mood-coloured light behind every screen. Warm for Bright, cool
 * for Moody, cross-fading when the key changes. Kept dim so text contrast stays high.
 */
@Composable
fun AuroraBackground(mood: Mood, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val (warm, deep) = moodColors(mood)
    val c1 by animateColorAsState(warm, tween(1800), label = "aurora1")
    val c2 by animateColorAsState(deep, tween(1800), label = "aurora2")
    val t by rememberInfiniteTransition(label = "aurora").animateFloat(
        initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "auroraT",
    )
    Box(modifier.fillMaxSize().background(HbBg)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = max(w, h)
            fun blob(color: Color, cx: Float, cy: Float, radius: Float, a: Float) = drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), Offset(cx, cy), radius),
                radius, Offset(cx, cy),
            )
            blob(c2, w * (0.15f + 0.20f * sin(t)), h * (0.12f + 0.08f * cos(t)), r * 0.55f, 0.38f)
            blob(c1, w * (0.90f + 0.12f * cos(t * 2)), h * (0.45f + 0.12f * sin(t)), r * 0.45f, 0.26f)
            blob(HbGold, w * (0.30f + 0.25f * cos(t)), h * (0.95f + 0.05f * sin(t * 2)), r * 0.40f, 0.12f)
        }
        content()
    }
}

/** Translucent card with a thin gradient rim. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .clip(shape)
            .background(HbGlass)
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f))),
                shape,
            )
            .padding(18.dp),
        content = content,
    )
}

/** Pill button filled with a gradient. Dark text on the bright fill for contrast. */
@Composable
fun GradientButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    brush: Brush = HbBrandBrush,
    height: Int = 58,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .height(height.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(brush)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color(0xFF1A0B14), fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** Big headline painted with the brand gradient. */
val GradientHeadline = TextStyle(
    brush = HbBrandBrush,
    fontSize = 40.sp,
    fontWeight = FontWeight.Black,
    letterSpacing = (-0.5).sp,
)

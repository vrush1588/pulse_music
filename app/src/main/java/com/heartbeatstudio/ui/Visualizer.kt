package com.heartbeatstudio.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.heartbeatstudio.music.HeartbeatMusicEngine
import com.heartbeatstudio.music.Mood
import com.heartbeatstudio.music.layersFor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The on-screen half of the jam. Everything here is driven by live signals:
 *  - the orb grows as you breathe in and shrinks as you breathe out (breath phase)
 *  - it thumps "lub-dub" on every beat, in time with the audio (engine playback position)
 *  - one ring per playing layer ripples out each beat (energy from your pulse)
 *  - sparks orbit faster/more when the melody is more varied (HRV)
 *  - warm colours = major key, cool = minor key (expression or manual choice)
 *  - a white flash on a cymbal crash (surprise face or Crash button)
 */
@Composable
fun Visualizer(
    engine: HeartbeatMusicEngine?,
    breath: Float?,
    mood: Mood,
    energy: Float,
    modifier: Modifier = Modifier,
) {
    var pos by remember { mutableStateOf<HeartbeatMusicEngine.Position?>(null) }
    var timeSec by remember { mutableStateOf(0f) }
    LaunchedEffect(engine) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeSec = (now - start) / 1e9f
                pos = engine?.position()
            }
        }
    }

    // Spring = low-pass filter: the SDK trace arrives in small batches, this keeps motion smooth.
    val smoothBreath by animateFloatAsState(
        targetValue = breath ?: 0.5f,
        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessVeryLow),
        label = "breath",
    )
    val (warm, deep) = moodColors(mood)
    val c1 by animateColorAsState(warm, tween(1500), label = "c1")
    val c2 by animateColorAsState(deep, tween(1500), label = "c2")

    val layers = layersFor(energy)
    val description = buildString {
        append("Music visualizer. ")
        append(if (mood == Mood.MAJOR) "Bright key. " else "Moody key. ")
        append("${layers.size} layers playing. ")
        if (breath == null) append("No breathing signal yet.") else append("Orb follows your breathing.")
    }

    Canvas(modifier.semantics { contentDescription = description }) {
        val center = Offset(size.width / 2, size.height / 2)
        val maxR = min(size.width, size.height) / 2

        val p = pos
        val frac = p?.fraction ?: 0f
        val variety = p?.params?.variety ?: 0.3f
        val e = p?.params?.energy ?: energy

        // Background glow.
        drawRect(
            Brush.radialGradient(
                listOf(c2.copy(alpha = 0.35f), Color.Transparent),
                center = center, radius = maxR * 1.4f,
            )
        )

        // Rings: one per layer, rippling outward over the beat.
        if (p != null) {
            val n = layersFor(e).size
            for (k in 0 until n) {
                val t = ((frac + k.toFloat() / n) % 1f)
                val r = maxR * (0.45f + 0.55f * t)
                drawCircle(
                    color = (if (k % 2 == 0) c1 else c2).copy(alpha = (1f - t) * 0.5f),
                    radius = r, center = center, style = Stroke(width = 3f + 5f * (1f - t)),
                )
            }
        }

        // Heartbeat thump: big "lub" at the beat, smaller "dub" a quarter-beat later.
        val lub = exp(-frac * 14f)
        val dub = if (frac >= 0.25f) exp(-(frac - 0.25f) * 14f) * 0.5f else 0f
        val thump = if (p != null) (lub + dub) * 0.10f else 0f

        // Breath orb.
        val orbR = maxR * (0.28f + 0.20f * smoothBreath) * (1f + thump)
        drawCircle(
            Brush.radialGradient(listOf(c1, c2, c2.copy(alpha = 0.0f)), center = center, radius = orbR * 1.25f),
            radius = orbR * 1.25f, center = center,
        )
        drawCircle(Color.White.copy(alpha = 0.18f + 0.25f * smoothBreath), radius = orbR * 0.35f, center = center)

        // Melody sparks: more and faster with higher variety (HRV).
        val sparks = 4 + (variety * 10).toInt()
        for (i in 0 until sparks) {
            val a = timeSec * (0.4f + variety) + i * (2 * PI.toFloat() / sparks)
            val r = orbR * 1.5f + maxR * 0.08f * sin(timeSec * 2f + i)
            drawCircle(
                HbGold.copy(alpha = 0.7f), radius = 4f + 3f * variety,
                center = Offset(center.x + r * cos(a), center.y + r * sin(a)),
            )
        }

        // Crash flash.
        if (p?.crash == true && frac < 0.35f) {
            drawRect(Color.White.copy(alpha = (0.35f - frac) * 1.2f))
        }
    }
}

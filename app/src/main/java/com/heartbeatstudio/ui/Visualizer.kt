package com.heartbeatstudio.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.heartbeatstudio.music.HeartbeatMusicEngine
import com.heartbeatstudio.music.Mood
import com.heartbeatstudio.music.layersFor
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The on-screen half of the jam. Everything here is driven by live signals:
 *  - the pulse wave: your real pulse waveform from the camera (SDK arterial pressure trace),
 *    plotted live and auto-scaled like Pause Pal's breathing waves
 *  - the breathing wave: your real belly (or chest) motion trace, under it
 *  - warm colours = major key, cool = minor key (expression or manual choice)
 *  - the mascot hops on every kick and jumps with arms up on a cymbal crash, with a white flash
 */
@Composable
fun Visualizer(
    engine: HeartbeatMusicEngine?,
    pulseTrace: List<Float>,
    breathTrace: List<Float>,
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

    val textMeasurer = rememberTextMeasurer()
    val (warm, deep) = moodColors(mood)
    val c1 by animateColorAsState(warm, tween(1500), label = "c1")
    val c2 by animateColorAsState(deep, tween(1500), label = "c2")

    val layers = layersFor(energy)
    val description = buildString {
        append("Music visualizer. ")
        append(if (mood == Mood.MAJOR) "Bright key. " else "Moody key. ")
        append("${layers.size} layers playing. ")
        append(if (pulseTrace.size < 2) "Waiting for your pulse wave. " else "Showing your live pulse wave. ")
        if (breathTrace.size < 2) append("No breathing wave yet.") else append("Showing your live breathing wave.")
    }

    Canvas(modifier.semantics { contentDescription = description }) {
        val w = size.width
        val h = size.height
        val p = pos
        val frac = p?.fraction ?: 0f
        val kick = p?.kick == true
        val crash = p?.crash == true

        // Background glow.
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, c2.copy(alpha = 0.30f), Color.Transparent))
        )

        // Faint monitor grid behind both waves.
        val grid = HbSurfaceHigh.copy(alpha = 0.6f)
        for (i in 1 until 8) drawLine(grid, Offset(w * i / 8f, h * 0.06f), Offset(w * i / 8f, h * 0.66f), 1f)
        for (i in 0..4) {
            val y = h * 0.06f + h * 0.60f * i / 4f
            drawLine(grid, Offset(0f, y), Offset(w, y), 1f)
        }

        // Real waveforms from the SDK, drawn like Pause Pal: soft glow under a crisp line.
        val label = TextStyle(color = HbTextDim, fontSize = 12.sp)
        drawLiveWave(
            pulseTrace, "Pulse wave", "Waiting for your pulse wave…",
            top = h * 0.08f, height = h * 0.36f, c1 = c1, c2 = c2,
            textMeasurer = textMeasurer, labelStyle = label,
        )
        drawLiveWave(
            breathTrace, "Breathing", "Waiting for your breathing…",
            top = h * 0.48f, height = h * 0.16f, c1 = HbCool, c2 = c2,
            textMeasurer = textMeasurer, labelStyle = label,
        )

        // Beat rings: every kick sends a ring out from the mascot, every crash a big gold one.
        val ringC = Offset(w / 2, h * 0.80f)
        val baseR = min(w, h) * 0.10f
        if (kick || crash) {
            val reach = if (crash) 4.5f else 2.6f
            val ringR = baseR * (1.1f + frac * reach)
            val a = (1f - frac).coerceIn(0f, 1f)
            drawCircle(
                (if (crash) HbGold else c1).copy(alpha = 0.55f * a), ringR, ringC,
                style = Stroke(width = (if (crash) 5.dp else 3.dp).toPx() * a + 1f),
            )
            drawCircle(c2.copy(alpha = 0.18f * a), ringR * 0.7f, ringC)
        }
        // Energy glow under the stage: grows as more layers join.
        drawCircle(
            Brush.radialGradient(listOf(c1.copy(alpha = 0.10f + 0.25f * energy.coerceIn(0f, 1f)), Color.Transparent), ringC, baseR * 4f),
            baseR * 4f, ringC,
        )

        // Mascot near the bottom: hops on kicks, jumps on crashes.
        drawMascot(
            center = Offset(w / 2, h * 0.80f),
            r = min(w, h) * 0.10f,
            frac = frac, kick = kick, crash = crash,
            mood = mood, c1 = c1, c2 = c2, timeSec = timeSec,
        )

        // Crash flash.
        if (crash && frac < 0.35f) {
            drawRect(Color.White.copy(alpha = (0.35f - frac) * 1.2f))
        }
    }
}

/**
 * One live trace, auto-scaled to the samples on screen (same method as Pause Pal's WaveChart).
 * Older samples fade out to the left, and a glowing dot marks the newest one.
 */
private fun DrawScope.drawLiveWave(
    samples: List<Float>, title: String, waiting: String,
    top: Float, height: Float, c1: Color, c2: Color,
    textMeasurer: TextMeasurer, labelStyle: TextStyle,
) {
    val w = size.width
    drawText(textMeasurer, title, Offset(8.dp.toPx(), top - 4.dp.toPx()), labelStyle)
    if (samples.size < 2) {
        val y = top + height / 2
        drawLine(HbSurfaceHigh, Offset(0f, y), Offset(w, y), strokeWidth = 2f)
        val m = textMeasurer.measure(waiting, labelStyle)
        drawText(m, topLeft = Offset((w - m.size.width) / 2, y - m.size.height - 6.dp.toPx()))
        return
    }
    var min = Float.MAX_VALUE
    var max = -Float.MAX_VALUE
    for (v in samples) { if (v < min) min = v; if (v > max) max = v }
    val range = (max - min).takeIf { it > 1e-6f } ?: 1f
    val pad = height * 0.12f
    val inner = height - pad * 2
    val headX = w * 0.94f
    val step = headX / (samples.size - 1)
    val path = Path()
    var head = Offset.Zero
    samples.forEachIndexed { i, v ->
        val p = Offset(i * step, top + pad + inner - (v - min) / range * inner)
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        head = p
    }
    drawPath(
        path, Brush.horizontalGradient(listOf(Color.Transparent, c1.copy(alpha = 0.22f)), 0f, headX),
        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path, Brush.horizontalGradient(listOf(c2.copy(alpha = 0.15f), c2, c1), 0f, headX),
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    val dotR = 4.dp.toPx()
    drawCircle(c1.copy(alpha = 0.30f), dotR * 2.4f, head)
    drawCircle(Color.White, dotR, head)
}

/** A round little drummer blob. All motion comes from the beat position. */
private fun DrawScope.drawMascot(
    center: Offset, r: Float, frac: Float, kick: Boolean, crash: Boolean,
    mood: Mood, c1: Color, c2: Color, timeSec: Float,
) {
    // Jump height: big arc on a crash, small hop on a kick, gentle idle bob otherwise.
    val hop = when {
        crash -> sin(frac * PI.toFloat()) * r * 1.6f
        kick -> sin((frac / 0.35f).coerceAtMost(1f) * PI.toFloat()) * r * 0.45f
        else -> (sin(timeSec * 3f) * 0.5f + 0.5f) * r * 0.08f
    }
    // Squash when landing on a kick, stretch in the air on a crash.
    val squash = if (kick && !crash) 1f - 0.18f * exp(-frac * 18f) else 1f
    val stretch = if (crash) 1f + 0.12f * sin(frac * PI.toFloat()) else 1f
    val bw = r * 2f / squash.coerceAtLeast(0.7f) / stretch
    val bh = r * 2f * squash * stretch
    val c = Offset(center.x, center.y - hop - (bh - r * 2f) / 2f)

    // Shadow shrinks as it rises.
    val shadowW = r * 1.8f * (1f - 0.4f * hop / (r * 1.6f))
    drawOval(Color.Black.copy(alpha = 0.30f), Offset(center.x - shadowW / 2, center.y + r * 0.95f), Size(shadowW, r * 0.30f))

    // Feet.
    val footY = c.y + bh / 2f - r * 0.12f
    for (s in listOf(-1f, 1f)) {
        drawOval(c2, Offset(c.x + s * r * 0.45f - r * 0.28f, footY), Size(r * 0.56f, r * 0.30f))
    }

    // Arms: straight up during a crash, swinging like drumsticks otherwise.
    val armLen = r * 0.85f
    for (s in listOf(-1f, 1f)) {
        val shoulder = Offset(c.x + s * bw * 0.45f, c.y)
        val swing = if (kick) exp(-frac * 10f) else 0f
        val end = if (crash) Offset(shoulder.x + s * armLen * 0.35f, shoulder.y - armLen)
        else Offset(shoulder.x + s * armLen * 0.75f, shoulder.y + armLen * (0.45f - 0.9f * swing))
        drawLine(c1, shoulder, end, strokeWidth = r * 0.16f, cap = StrokeCap.Round)
        drawCircle(Color.White, r * 0.12f, end)
    }

    // Body.
    drawOval(
        Brush.verticalGradient(listOf(c1, c2), startY = c.y - bh / 2, endY = c.y + bh / 2),
        Offset(c.x - bw / 2, c.y - bh / 2), Size(bw, bh),
    )
    drawOval(Color.White.copy(alpha = 0.18f), Offset(c.x - bw * 0.30f, c.y - bh * 0.40f), Size(bw * 0.32f, bh * 0.22f))

    // Eyes: blink now and then, wide open on a crash.
    val eyeY = c.y - bh * 0.10f
    val blink = (timeSec % 4f) < 0.12f && !crash
    val eyeR = r * (if (crash) 0.24f else 0.19f)
    for (s in listOf(-1f, 1f)) {
        val eye = Offset(c.x + s * r * 0.38f, eyeY)
        if (blink) {
            drawLine(HbBg, Offset(eye.x - eyeR, eye.y), Offset(eye.x + eyeR, eye.y), strokeWidth = r * 0.08f, cap = StrokeCap.Round)
        } else {
            drawCircle(Color.White, eyeR, eye)
            drawCircle(HbBg, eyeR * 0.5f, Offset(eye.x, eye.y + eyeR * 0.15f))
        }
    }

    // Mouth: "O" on a crash, smile when bright, small frown when moody.
    val mouthY = c.y + bh * 0.20f
    when {
        crash -> drawOval(HbBg, Offset(c.x - r * 0.16f, mouthY - r * 0.12f), Size(r * 0.32f, r * 0.36f))
        mood == Mood.MAJOR -> drawArc(
            HbBg, 15f, 150f, false,
            Offset(c.x - r * 0.35f, mouthY - r * 0.30f), Size(r * 0.70f, r * 0.45f),
            style = Stroke(r * 0.10f, cap = StrokeCap.Round),
        )
        else -> drawArc(
            HbBg, 200f, 140f, false,
            Offset(c.x - r * 0.28f, mouthY), Size(r * 0.56f, r * 0.35f),
            style = Stroke(r * 0.10f, cap = StrokeCap.Round),
        )
    }
}

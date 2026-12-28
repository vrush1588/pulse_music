package com.heartbeatstudio.ui

import android.media.MediaPlayer
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.heartbeatstudio.music.HeartbeatViewModel
import com.heartbeatstudio.music.JamLength
import com.heartbeatstudio.music.Mood
import com.heartbeatstudio.music.layersFor
import com.heartbeatstudio.presage.PresageSession
import kotlinx.coroutines.delay
import java.io.File

// ============================================================================================
//  Shared pieces
// ============================================================================================

@Composable
private fun Title(text: String, sub: String? = null) {
    Text(text, fontSize = 32.sp, fontWeight = FontWeight.Black, color = HbText, modifier = Modifier.semantics { heading() })
    if (sub != null) Text(sub, fontSize = 16.sp, color = HbTextDim)
}

/** A glass card with an emoji in front of each line instead of plain bullets. */
@Composable
private fun InfoCard(title: String, lines: List<Pair<String, String>>) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = HbText,
            modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lines.forEach { (icon, line) ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(HbSurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) { Text(icon, fontSize = 15.sp) }
                    Spacer(Modifier.width(12.dp))
                    Text(line, fontSize = 15.sp, color = HbTextDim, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = HbText, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = HbTextDim, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = HbHeart, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    GradientButton(text, Modifier.fillMaxWidth(), enabled = enabled, onClick = onClick)
}

/** Secondary pill: glass fill with a thin rim. */
@Composable
private fun GlassButton(text: String, modifier: Modifier = Modifier, color: Color = HbText, height: Int = 52, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.height(height.dp).clip(shape).background(HbGlass)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

/** A big selectable tile: gradient when chosen, glass when not. */
@Composable
private fun ChoiceTile(
    selected: Boolean,
    onClick: () -> Unit,
    brush: Brush,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val scale by animateFloatAsState(if (selected) 1f else 0.96f, spring(dampingRatio = 0.5f), label = "tile")
    Box(
        modifier.scale(scale).clip(shape)
            .then(if (selected) Modifier.background(brush) else Modifier.background(HbGlass))
            .border(if (selected) 2.dp else 1.dp, if (selected) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.12f), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ============================================================================================
//  1. Consent
// ============================================================================================

/** Beating heart (lub-dub) with a scrolling ECG line underneath. Decorative. */
@Composable
private fun HeartHero(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "hero")
    val beat by transition.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 1000
            1f at 0; 1.14f at 110; 1f at 220; 1.08f at 330; 1f at 480; 1f at 1000
        }),
        label = "beat",
    )
    val phase by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "ecg",
    )
    Canvas(modifier.fillMaxWidth().height(170.dp)) {
        val w = size.width
        val h = size.height
        val hs = h * 0.62f * beat
        val cx = w / 2
        val cy = h * 0.40f

        // Glow behind the heart, swelling with each beat.
        val glowR = cy   // stays inside the canvas, so no hard edge at the top
        drawCircle(
            Brush.radialGradient(listOf(HbHeart.copy(alpha = 0.55f * (beat - 0.6f)), Color.Transparent), Offset(cx, cy), glowR),
            glowR, Offset(cx, cy),
        )

        // ECG line across the whole width, scrolling left.
        val ecg = listOf(
            0f to 0f, 0.30f to 0f, 0.35f to -0.12f, 0.40f to 0f, 0.45f to 0.10f, 0.50f to -1f,
            0.55f to 0.35f, 0.60f to 0f, 0.74f to -0.18f, 0.84f to 0f, 1f to 0f,
        )
        val period = w * 0.55f
        val base = h * 0.82f
        val amp = h * 0.26f
        val path = Path()
        var first = true
        var k = -1
        while (k * period < w + period) {
            ecg.forEach { (u, v) ->
                val x = (k + u - phase) * period
                val y = base + v * amp
                if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
            }
            k++
        }
        clipRect {
            drawPath(path, Brush.horizontalGradient(listOf(Color.Transparent, HbHeart.copy(alpha = 0.35f), HbGold.copy(alpha = 0.35f), Color.Transparent)),
                style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, Brush.horizontalGradient(listOf(Color.Transparent, HbHeart, HbGold, Color.Transparent)),
                style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // The heart.
        val heart = Path().apply {
            fun p(x: Float, y: Float) = Offset(cx - hs / 2 + x * hs, cy - hs / 2 + y * hs)
            val s = p(0.5f, 0.92f); moveTo(s.x, s.y)
            fun c(a: Offset, b: Offset, e: Offset) = cubicTo(a.x, a.y, b.x, b.y, e.x, e.y)
            c(p(0.12f, 0.66f), p(0.0f, 0.42f), p(0.12f, 0.22f))
            c(p(0.24f, 0.04f), p(0.44f, 0.08f), p(0.5f, 0.26f))
            c(p(0.56f, 0.08f), p(0.76f, 0.04f), p(0.88f, 0.22f))
            c(p(1.0f, 0.42f), p(0.88f, 0.66f), p(0.5f, 0.92f))
            close()
        }
        drawPath(heart, Brush.linearGradient(listOf(Color(0xFFFF8A5C), HbHeart, Color(0xFFB84DFF)),
            Offset(cx - hs / 2, cy - hs / 2), Offset(cx + hs / 2, cy + hs / 2)))
        // Shine.
        translate(cx - hs * 0.22f, cy - hs * 0.22f) {
            drawCircle(Color.White.copy(alpha = 0.35f), hs * 0.07f, Offset.Zero)
        }
        // A little music note riding the heart.
        drawCircle(Color.White, hs * 0.075f, Offset(cx - hs * 0.04f, cy + hs * 0.16f))
        drawLine(Color.White, Offset(cx + hs * 0.03f, cy + hs * 0.16f), Offset(cx + hs * 0.03f, cy - hs * 0.12f),
            hs * 0.035f, StrokeCap.Round)
        drawLine(Color.White, Offset(cx + hs * 0.03f, cy - hs * 0.12f), Offset(cx + hs * 0.15f, cy - hs * 0.06f),
            hs * 0.035f, StrokeCap.Round)
    }
}

@Composable
fun ConsentScreen(vm: HeartbeatViewModel, onContinue: () -> Unit, onSimulated: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeartHero()
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Pulse Music", style = GradientHeadline, modifier = Modifier.semantics { heading() })
            Text(
                "Your body writes the music.\nNo hands, no instrument skills.",
                color = HbTextDim, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 22.sp,
            )
        }
        InfoCard(
            "How it works",
            listOf(
                "📷" to "The front camera reads your pulse and breathing on this phone with Presage SmartSpectra.",
                "🥁" to "Pulse sets the tempo. Rising above your resting pulse adds drums and bass.",
                "🌬️" to "Breathing in swells and brightens the chords; breathing out softens them.",
                "🎶" to "Heart-rate variability makes the melody more adventurous.",
                "😄" to "Optional: a smile switches to a bright key, a surprised face crashes a cymbal.",
            ),
        )
        InfoCard(
            "Your data",
            listOf(
                "📱" to "Camera frames are analysed on the phone. The app never receives images and records no video.",
                "🧠" to "Live readings stay in memory and are erased when the jam ends. They are never saved or logged.",
                "💾" to "Saved: only the music track (.wav), in this app's private storage. Its tempo follows your pulse, so a track shows how your heart rate changed.",
                "🔒" to "Tracks are never backed up to the cloud and only leave the phone if you tap Share. Delete them anytime.",
                "🔑" to "The SDK connects to Presage only to check the app key and download its models.",
                "🚫" to "No accounts, ads or analytics. This is a creative toy, not a medical device.",
            ),
        )
        GlassCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Checkbox) { vm.cameraConsent = !vm.cameraConsent }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = vm.cameraConsent, onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = HbHeart, checkmarkColor = Color.White),
                )
                Spacer(Modifier.width(10.dp))
                Text("I agree to use my camera for this jam", color = HbText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            ToggleRow(
                "Facial expressions change the key",
                "Optional. Off: choose the key yourself with a button.",
                vm.expressionsOptIn,
            ) { vm.expressionsOptIn = it }
            ToggleRow(
                "Share SDK diagnostics with Presage",
                "Optional. Performance data only: no video, no readings.",
                vm.telemetryOptIn,
            ) { vm.telemetryOptIn = it }
        }
        BigButton("Continue", enabled = vm.cameraConsent, onClick = onContinue)
        TextButton(onClick = onSimulated, modifier = Modifier.fillMaxWidth()) {
            Text("✨ Try simulated mode (no camera)", color = HbGold, fontSize = 15.sp)
        }
    }
}

// ============================================================================================
//  2. Ready
// ============================================================================================

@Composable
fun ReadyScreen(vm: HeartbeatViewModel, onStart: () -> Unit, onSimulated: () -> Unit, onBack: () -> Unit) {
    var confirmDelete by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Title("Ready to jam 🎧", "The first ~15 s learn your resting pulse.")

        Text("How long?", color = HbText, fontWeight = FontWeight.Bold, fontSize = 17.sp,
            modifier = Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JamLength.entries.forEach { l ->
                val selected = vm.length == l
                ChoiceTile(selected, { vm.length = l }, HbBrandBrush, Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(l.label.substringBefore(' '), fontSize = 30.sp, fontWeight = FontWeight.Black,
                            color = if (selected) Color(0xFF1A0B14) else HbText)
                        Text("min", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color(0xFF1A0B14) else HbTextDim)
                    }
                }
            }
        }

        Text("Starting mood", color = HbText, fontWeight = FontWeight.Bold, fontSize = 17.sp,
            modifier = Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Mood.MAJOR, Mood.MINOR).forEach { m ->
                val (a, b) = moodColors(m)
                val selected = vm.startMood == m
                ChoiceTile(selected, { vm.startMood = m }, Brush.linearGradient(listOf(a, b)), Modifier.weight(1f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (m == Mood.MAJOR) "😊" else "😔", fontSize = 38.sp)
                        Text(if (m == Mood.MAJOR) "Bright" else "Moody", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else HbText)
                        Text(if (m == Mood.MAJOR) "major · warm" else "minor · cool", fontSize = 12.sp,
                            color = if (selected) Color.White else HbTextDim)
                    }
                }
            }
        }

        InfoCard(
            "For a good signal",
            listOf(
                "📐" to "Prop the phone up. Face and upper chest in view, soft even light.",
                "🧘" to "Sit still and don't talk while the pulse settles.",
                "🏋️" to "Want the drums to kick in? Do 10–15 squats, sit back down: tempo and energy rise over 10–20 s.",
                "🎧" to "Headphones or a speaker make it much better.",
            ),
        )
        vm.permissionMessage?.let { Text(it, color = HbGold, fontSize = 14.sp) }
        BigButton("▶  Start jam", enabled = vm.cameraConsent, onClick = onStart)
        GlassButton("Simulated jam (no camera)", Modifier.fillMaxWidth(), onClick = onSimulated)
        if (vm.trackCount > 0) {
            Text("🎵 ${vm.trackCount} saved track${if (vm.trackCount == 1) "" else "s"} on this phone", color = HbTextDim)
            if (!confirmDelete) {
                TextButton(onClick = { confirmDelete = true }) { Text("Delete all my tracks", color = HbHeart) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Delete all tracks?", color = HbText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                    TextButton(onClick = { vm.deleteAllTracks(); confirmDelete = false }) { Text("Delete", color = HbHeart) }
                }
            }
        }
        TextButton(onClick = onBack) { Text("Back to consent and privacy", color = HbTextDim) }
    }
}

// ============================================================================================
//  3. Jam
// ============================================================================================

@Composable
fun JamScreen(vm: HeartbeatViewModel, previewView: PreviewView, onStop: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Top: camera badge, then the big timer and the mood smiley.
        LiveBadge(vm.simulated)
        Row(verticalAlignment = Alignment.CenterVertically) {
            JamTimer(vm.secondsLeft, vm.length.seconds, Modifier.weight(1f))
            if (!vm.manualMood) {
                Spacer(Modifier.width(12.dp))
                ExpressionSmiley(vm.liveExpression)
            }
            Spacer(Modifier.width(12.dp))
            MoodSmiley(vm.mood)
        }

        // Visualizer, with the (optional) camera preview in the corner. The PreviewView stays
        // attached even when hidden so the SDK always has a surface.
        val stage = RoundedCornerShape(28.dp)
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(stage).background(Color(0x80120D22))
                .border(1.dp, Color.White.copy(alpha = 0.10f), stage),
        ) {
            Visualizer(
                vm.engine, vm.pulseTrace, vm.bellyTrace.ifEmpty { vm.chestTrace },
                vm.mood, vm.energy, Modifier.fillMaxSize(),
            )
            if (!vm.simulated) {
                AndroidView(
                    factory = { previewView },
                    modifier = if (vm.showCamera)
                        Modifier.align(Alignment.TopEnd).padding(10.dp).size(96.dp, 128.dp).clip(RoundedCornerShape(16.dp))
                    else Modifier.align(Alignment.TopEnd).size(1.dp).alpha(0f),
                )
            }
        }

        // Status line.
        val statusText = when {
            vm.error != null -> vm.error!!
            vm.simulated -> "Simulated pulse and breathing, so you can try the music."
            vm.hint != null -> vm.hint!!
            vm.status == PresageSession.Status.Starting -> "Starting the camera…"
            vm.liveBpm == null -> "Finding your pulse… sit still for a few seconds."
            !vm.baselineReady -> "Learning your resting pulse…"
            else -> "Listening to your body."
        }
        Text(statusText, color = if (vm.error != null || vm.hint != null) HbGold else HbTextDim, fontSize = 14.sp)

        // Live numbers -> what they do.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("❤️", "Tempo", vm.liveBpm?.let { "${it.toInt()}" } ?: "–", "bpm · pulse", HbHeart, Modifier.weight(1f))
            Stat("🌬️", "Breath", vm.liveBreathRate?.let { "%.0f".format(it) } ?: "–", "/min · pads", HbCool, Modifier.weight(1f))
            Stat("✨", "Variety", vm.liveHrv?.let { "${it.toInt()}" } ?: "…", if (vm.liveHrv == null) "after 60 s" else "ms · HRV", HbMint, Modifier.weight(1f))
        }
        LayerPills(vm.mood, vm.energy)
        if (!vm.manualMood) {
            Text("Smile = bright · surprise = crash 💥", color = HbTextDim, fontSize = 13.sp)
        }

        // Manual controls: key + crash (when expressions are off or simulated).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.manualMood) {
                MoodPill(Mood.MAJOR, vm.mood == Mood.MAJOR) { vm.setManualMood(Mood.MAJOR) }
                MoodPill(Mood.MINOR, vm.mood == Mood.MINOR) { vm.setManualMood(Mood.MINOR) }
                GlassButton("💥 Crash", color = HbGold, height = 44, modifier = Modifier.width(104.dp), onClick = vm::crash)
            }
            Spacer(Modifier.weight(1f))
            if (!vm.simulated) {
                TextButton(
                    onClick = { vm.showCamera = !vm.showCamera },
                    modifier = Modifier.semantics { stateDescription = if (vm.showCamera) "Preview shown" else "Preview hidden" },
                ) { Text(if (vm.showCamera) "Hide camera" else "Show camera", color = HbTextDim) }
            }
        }
        GlassButton("■  Stop and save track", Modifier.fillMaxWidth(), height = 56, onClick = onStop)
    }
}

/** "Camera on" badge with a pulsing red dot. */
@Composable
private fun LiveBadge(simulated: Boolean) {
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(800), androidx.compose.animation.core.RepeatMode.Reverse), label = "dot",
    )
    val c = if (simulated) HbGold else HbLive
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(HbGlass).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).alpha(pulse).clip(CircleShape).background(c))
        Spacer(Modifier.width(8.dp))
        Text(if (simulated) "SIMULATED" else "LIVE · camera on", color = HbText, fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** The instrument layers playing right now, as little coloured pills. */
@Composable
private fun LayerPills(mood: Mood, energy: Float) {
    val (a, b) = moodColors(mood)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(a, b)))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) { Text(moodLabel(mood), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        layersFor(energy).forEach { layer ->
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(HbGlass)
                    .border(1.dp, a.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) { Text(layer, color = HbText, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun MoodPill(mood: Mood, selected: Boolean, onClick: () -> Unit) {
    val (a, b) = moodColors(mood)
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.height(44.dp).clip(shape)
            .then(if (selected) Modifier.background(Brush.horizontalGradient(listOf(a, b))) else Modifier.background(HbGlass))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.15f), shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (mood == Mood.MAJOR) "😊 Bright" else "😔 Moody", color = if (selected) Color.White else HbText,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Big countdown with a gradient bar that empties as the jam runs. */
@Composable
private fun JamTimer(secondsLeft: Int, totalSeconds: Int, modifier: Modifier = Modifier) {
    val m = secondsLeft / 60
    val s = secondsLeft % 60
    val fraction by animateFloatAsState(
        targetValue = secondsLeft.toFloat() / totalSeconds.coerceAtLeast(1),
        animationSpec = tween(durationMillis = 900, easing = LinearEasing),
        label = "timer",
    )
    Column(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = "$m minutes $s seconds left"
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "%d:%02d".format(m, s),
                style = if (secondsLeft <= 10) GradientHeadline.copy(fontSize = 48.sp)
                else androidx.compose.ui.text.TextStyle(color = HbText, fontSize = 48.sp, fontWeight = FontWeight.Black),
            )
            Spacer(Modifier.width(8.dp))
            Text("left", color = HbTextDim, fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp))
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(HbSurfaceHigh)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(HbBrandBrush))
        }
    }
}

/** Emoji for an SDK expression label ("Happy", "Surprise", "Sad", ...). */
private fun expressionEmoji(label: String): String {
    val l = label.lowercase()
    return when {
        "happ" in l -> "😄"
        "surpris" in l -> "😮"
        "sad" in l -> "😢"
        "ang" in l -> "😠"
        "fear" in l -> "😨"
        "disgust" in l -> "🤢"
        "contempt" in l -> "😒"
        "neutral" in l -> "😐"
        else -> "🙂"
    }
}

/** Your face as the camera reads it right now. Pops when the expression changes. */
@Composable
private fun ExpressionSmiley(expression: String?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Your expression: ${expression ?: "not detected yet"}"
        },
    ) {
        AnimatedContent(
            targetState = expression,
            transitionSpec = {
                (scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = 0.45f)) + fadeIn()) togetherWith
                    (scaleOut(targetScale = 0.4f) + fadeOut())
            },
            label = "expression",
        ) { ex ->
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(HbGlass)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(ex?.let(::expressionEmoji) ?: "👀", fontSize = 30.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(expression ?: "Looking…", color = HbTextDim, fontSize = 13.sp)
    }
}

/** Smiley that shows the current musical mood and pops when it changes. */
@Composable
private fun MoodSmiley(mood: Mood) {
    val c1 by animateColorAsState(moodColors(mood).first, tween(600), label = "moodLabel")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = "Mood: ${if (mood == Mood.MAJOR) "bright" else "moody"}"
        },
    ) {
        AnimatedContent(
            targetState = mood,
            transitionSpec = {
                (scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = 0.45f)) + fadeIn()) togetherWith
                    (scaleOut(targetScale = 0.4f) + fadeOut())
            },
            label = "smiley",
        ) { m ->
            val (a, b) = moodColors(m)
            Box(contentAlignment = Alignment.Center) {
                // Soft halo in the mood colour.
                Box(Modifier.size(84.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(a.copy(alpha = 0.55f), Color.Transparent))))
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(Brush.linearGradient(listOf(a, b)))
                        .border(2.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (m == Mood.MAJOR) "😊" else "😔", fontSize = 38.sp)
                }
            }
        }
        Text(if (mood == Mood.MAJOR) "Bright" else "Moody", color = c1, fontSize = 13.sp,
            fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Stat(icon: String, label: String, value: String, drives: String, accent: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.clip(shape)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), HbGlass)))
            .border(1.dp, accent.copy(alpha = 0.35f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 13.sp)
            Spacer(Modifier.width(4.dp))
            Text(label, color = HbTextDim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Text(value, color = HbText, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text(drives, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ============================================================================================
//  4. Track
// ============================================================================================

@Composable
fun TrackScreen(vm: HeartbeatViewModel, onShare: (File) -> Unit) {
    val summary = vm.lastSummary
    val track = vm.lastTrack
    var confirmDelete by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Title("Your track 🎶", if (vm.lastWasSimulated) "Made from simulated signals." else "Written by your heartbeat and breath.")
        if (summary == null || track == null || !track.exists()) {
            Text("No track was saved.", color = HbTextDim)
        } else {
            TrackPlayer(track, summary.mainMood)
            // Headline numbers as three big chips.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("⏱️", "Length", "%d:%02d".format(summary.durationSec / 60, summary.durationSec % 60), "min:sec", HbGold, Modifier.weight(1f))
                Stat("❤️", "Avg tempo", "${summary.avgBpm}", "bpm", HbHeart, Modifier.weight(1f))
                Stat(if (summary.mainMood == Mood.MAJOR) "😊" else "😔", "Mood",
                    if (summary.mainMood == Mood.MAJOR) "Bright" else "Moody",
                    if (summary.mainMood == Mood.MAJOR) "major key" else "minor key", moodColors(summary.mainMood).first, Modifier.weight(1f))
            }
            InfoCard(
                "How your body shaped it",
                buildList {
                    add("🥁" to "Tempo moved between ${summary.minBpm} and ${summary.maxBpm} bpm, following your pulse.")
                    add("🔥" to "Peak intensity ${(summary.peakEnergy * 100).toInt()}%: ${layersFor(summary.peakEnergy).size} layers at once.")
                    add((if (summary.mainMood == Mood.MAJOR) "😊" else "😔") to
                        "Mostly in a ${if (summary.mainMood == Mood.MAJOR) "bright major" else "moody minor"} key.")
                    if (summary.breathShaped) add("🌬️" to "Your breathing swelled and softened the chords.")
                    if (summary.crashes > 0) add("💥" to "${summary.crashes} cymbal crash${if (summary.crashes == 1) "" else "es"}.")
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton("↗  Share…", Modifier.weight(1f), onClick = { onShare(track) })
                GlassButton("Delete track", Modifier.weight(1f), color = HbHeart, onClick = { confirmDelete = true })
            }
            if (confirmDelete) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Delete this track?", color = HbText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                    TextButton(onClick = { vm.deleteLastTrack(); confirmDelete = false }) { Text("Delete", color = HbHeart) }
                }
            }
            Text(
                "🔒 Saved only on this phone, in the app's private storage. Not backed up. " +
                    "The live readings are already erased.",
                color = HbTextDim, fontSize = 13.sp,
            )
        }
        BigButton("New jam", onClick = vm::newJam)
    }
}

/** A spinning record (it turns while the track plays) with a big play button over it. */
@Composable
private fun TrackPlayer(file: File, mood: Mood) {
    var playing by remember(file) { mutableStateOf(false) }
    var progress by remember(file) { mutableFloatStateOf(0f) }
    var angle by remember(file) { mutableFloatStateOf(0f) }
    val player = remember(file) {
        runCatching { MediaPlayer().apply { setDataSource(file.absolutePath); prepare() } }.getOrNull()
    }
    DisposableEffect(player) {
        player?.setOnCompletionListener { playing = false; progress = 0f; it.seekTo(0) }
        onDispose { player?.release() }
    }
    // Pause when the app goes to the background: nothing keeps playing behind the user's back.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && playing) { player?.pause(); playing = false }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playing) {
        while (playing && player != null) {
            progress = player.currentPosition.toFloat() / player.duration.coerceAtLeast(1)
            delay(200)
        }
    }
    LaunchedEffect(playing) {
        var last = 0L
        while (playing) {
            withFrameNanos { now ->
                if (last != 0L) angle = (angle + (now - last) / 1e9f * 120f) % 360f   // ~33 rpm
                last = now
            }
        }
    }
    if (player == null) {
        Text("This track can't be played.", color = HbTextDim)
        return
    }
    val (a, b) = moodColors(mood)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(contentAlignment = Alignment.Center) {
            // Mood glow.
            Box(Modifier.size(260.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(a.copy(alpha = 0.45f), Color.Transparent))))
            // The record.
            Canvas(Modifier.size(220.dp).rotate(angle)) {
                val r = size.minDimension / 2
                drawCircle(Color(0xFF0A0812), r)
                for (i in 1..9) {
                    drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.10f else 0.05f), r * (0.60f + i * 0.042f), style = Stroke(1f))
                }
                // Sheen that shows the spin.
                drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.14f), Color.Transparent)),
                    -60f, 60f, true)
                drawCircle(Brush.linearGradient(listOf(a, b)), r * 0.54f)
                drawCircle(Color.White.copy(alpha = 0.25f), r * 0.54f, style = Stroke(2f))
            }
            // Play / pause.
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Color.White)
                    .clickable(role = Role.Button) {
                        if (playing) player.pause() else player.start()
                        playing = !playing
                    }
                    .semantics { contentDescription = if (playing) "Pause your track" else "Play your track" },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (playing) "❚❚" else "▶", color = HbBg, fontSize = if (playing) 22.sp else 30.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = if (playing) 0.dp else 4.dp))
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = a, trackColor = HbSurfaceHigh,
        )
    }
}

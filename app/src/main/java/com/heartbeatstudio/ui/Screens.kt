package com.heartbeatstudio.ui

import android.media.MediaPlayer
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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
    Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = HbText, modifier = Modifier.semantics { heading() })
    if (sub != null) Text(sub, fontSize = 16.sp, color = HbTextDim)
}

@Composable
private fun InfoCard(title: String, lines: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HbSurface),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = HbText,
                modifier = Modifier.semantics { heading() })
            lines.forEach { Text("•  $it", fontSize = 15.sp, color = HbTextDim, lineHeight = 21.sp) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = HbText, fontSize = 16.sp)
            Text(detail, color = HbTextDim, fontSize = 13.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(28.dp),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

// ============================================================================================
//  1. Consent
// ============================================================================================

@Composable
fun ConsentScreen(vm: HeartbeatViewModel, onContinue: () -> Unit, onSimulated: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Title("Pulse Music", "Your body writes the music. No hands, no instrument skills.")
        InfoCard(
            "How it works",
            listOf(
                "The front camera reads your pulse and breathing on this phone with Presage SmartSpectra.",
                "Pulse sets the tempo. Rising above your resting pulse adds drums and bass.",
                "Breathing in swells and brightens the chords; breathing out softens them.",
                "Heart-rate variability makes the melody more adventurous.",
                "Optional: a smile switches to a bright key, a surprised face crashes a cymbal.",
            ),
        )
        InfoCard(
            "Your data",
            listOf(
                "Camera frames are analysed on the phone. The app never receives images and records no video.",
                "Live readings stay in memory and are erased when the jam ends. They are never saved or logged.",
                "Saved: only the music track (.wav), in this app's private storage. Its tempo follows your pulse, so a track shows how your heart rate changed.",
                "Tracks are never backed up to the cloud and only leave the phone if you tap Share. Delete them anytime.",
                "The SDK connects to Presage only to check the app key and download its models.",
                "No accounts, ads or analytics. This is a creative toy, not a medical device.",
            ),
        )
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Checkbox) { vm.cameraConsent = !vm.cameraConsent }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = vm.cameraConsent, onCheckedChange = null)
            Spacer(Modifier.width(8.dp))
            Text("I agree to use my camera for this jam", color = HbText, fontSize = 16.sp)
        }
        ToggleRow(
            "Facial expressions change the key",
            "Optional. Off: choose the key yourself with a button.",
            vm.expressionsOptIn,
        ) { vm.expressionsOptIn = it }
        ToggleRow(
            "Anonymous SDK diagnostics",
            "Optional. Performance data only: no video, no readings.",
            vm.telemetryOptIn,
        ) { vm.telemetryOptIn = it }
        BigButton("Continue", enabled = vm.cameraConsent, onClick = onContinue)
        TextButton(onClick = onSimulated, modifier = Modifier.fillMaxWidth()) {
            Text("Try simulated mode (no camera)", color = HbGold, fontSize = 15.sp)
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Title("Ready to jam", "The first ~15 s learn your resting pulse.")
        Text("Length", color = HbText, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            JamLength.entries.forEach { l ->
                FilterChip(selected = vm.length == l, onClick = { vm.length = l }, label = { Text(l.label) })
            }
        }
        Text("Starting key", color = HbText, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = vm.startMood == Mood.MAJOR, onClick = { vm.startMood = Mood.MAJOR }, label = { Text("Bright") })
            FilterChip(selected = vm.startMood == Mood.MINOR, onClick = { vm.startMood = Mood.MINOR }, label = { Text("Moody") })
        }
        InfoCard(
            "For a good signal",
            listOf(
                "Prop the phone up. Face and upper chest in view, soft even light.",
                "Sit still and don't talk while the pulse settles.",
                "Want the drums to kick in? Do 10–15 squats, sit back down: tempo and energy rise over 10–20 s.",
                "Headphones or a speaker make it much better.",
            ),
        )
        vm.permissionMessage?.let { Text(it, color = HbGold, fontSize = 14.sp) }
        BigButton("Start jam", enabled = vm.cameraConsent, onClick = onStart)
        OutlinedButton(onClick = onSimulated, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text("Simulated jam (no camera)")
        }
        if (vm.trackCount > 0) {
            Text("${vm.trackCount} saved track${if (vm.trackCount == 1) "" else "s"} on this phone", color = HbTextDim)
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (vm.simulated) HbGold else HbLive))
            Spacer(Modifier.width(8.dp))
            Text(if (vm.simulated) "Simulated signals" else "Camera on", color = HbText, fontSize = 15.sp)
        }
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
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Visualizer(
                vm.engine, vm.pulseTrace, vm.bellyTrace.ifEmpty { vm.chestTrace },
                vm.mood, vm.energy, Modifier.fillMaxSize(),
            )
            if (!vm.simulated) {
                AndroidView(
                    factory = { previewView },
                    modifier = if (vm.showCamera)
                        Modifier.align(Alignment.TopEnd).size(96.dp, 128.dp).clip(RoundedCornerShape(12.dp))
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
            Stat("Tempo", vm.liveBpm?.let { "${it.toInt()} bpm" } ?: "–", "pulse", Modifier.weight(1f))
            Stat("Breath", vm.liveBreathRate?.let { "%.0f /min".format(it) } ?: "–", "pad swell", Modifier.weight(1f))
            Stat("Variety", vm.liveHrv?.let { "${it.toInt()} ms" } ?: "after 60 s", "HRV", Modifier.weight(1f))
        }
        Text(
            "${moodLabel(vm.mood)}  ·  " + layersFor(vm.energy).joinToString(" · "),
            color = HbText, fontSize = 13.sp,
        )
        if (!vm.manualMood) {
            Text("Expression: ${vm.liveExpression?.let { "${expressionEmoji(it)} $it" } ?: "–"}  (smile = bright, surprise = crash)", color = HbTextDim, fontSize = 13.sp)
        }

        // Manual controls: key + crash (when expressions are off or simulated).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.manualMood) {
                FilterChip(selected = vm.mood == Mood.MAJOR, onClick = { vm.setManualMood(Mood.MAJOR) }, label = { Text("Bright") })
                FilterChip(selected = vm.mood == Mood.MINOR, onClick = { vm.setManualMood(Mood.MINOR) }, label = { Text("Moody") })
                OutlinedButton(onClick = vm::crash) { Text("Crash") }
            }
            Spacer(Modifier.weight(1f))
            if (!vm.simulated) {
                TextButton(
                    onClick = { vm.showCamera = !vm.showCamera },
                    modifier = Modifier.semantics { stateDescription = if (vm.showCamera) "Preview shown" else "Preview hidden" },
                ) { Text(if (vm.showCamera) "Hide camera" else "Show camera", color = HbTextDim) }
            }
        }
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HbSurfaceHigh, contentColor = HbText),
        ) { Text("Stop and save track", fontSize = 17.sp) }
    }
}

/** Big countdown with a bar that empties as the jam runs. */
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
                color = if (secondsLeft <= 10) HbGold else HbText,
                fontSize = 44.sp, fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Text("left", color = HbTextDim, fontSize = 16.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = HbGold,
            trackColor = HbSurfaceHigh,
        )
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
                Modifier.size(56.dp).clip(CircleShape).background(HbSurfaceHigh),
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
    val c1 = moodColors(mood).first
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
            Box(
                Modifier.size(72.dp).clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(a, b))),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (m == Mood.MAJOR) "😊" else "😔", fontSize = 40.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(if (mood == Mood.MAJOR) "Bright" else "Moody", color = c1, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Stat(label: String, value: String, drives: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(HbSurface).padding(10.dp),
    ) {
        Text(label, color = HbTextDim, fontSize = 12.sp)
        Text(value, color = HbText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("→ $drives", color = HbGold, fontSize = 11.sp)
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
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Title("Your track", if (vm.lastWasSimulated) "Made from simulated signals." else "Written by your heartbeat and breath.")
        if (summary == null || track == null || !track.exists()) {
            Text("No track was saved.", color = HbTextDim)
        } else {
            val (c1, c2) = moodColors(summary.mainMood)
            Box(
                Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(20.dp))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(c1, c2))),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "%d:%02d · %d bpm · %s".format(
                        summary.durationSec / 60, summary.durationSec % 60, summary.avgBpm,
                        if (summary.mainMood == Mood.MAJOR) "Bright" else "Moody",
                    ),
                    color = androidx.compose.ui.graphics.Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                )
            }
            InfoCard(
                "How your body shaped it",
                buildList {
                    add("Tempo moved between ${summary.minBpm} and ${summary.maxBpm} bpm, following your pulse.")
                    add("Peak intensity ${(summary.peakEnergy * 100).toInt()}%: ${layersFor(summary.peakEnergy).size} layers at once.")
                    add("Mostly in a ${if (summary.mainMood == Mood.MAJOR) "bright major" else "moody minor"} key.")
                    if (summary.breathShaped) add("Your breathing swelled and softened the chords.")
                    if (summary.crashes > 0) add("${summary.crashes} cymbal crash${if (summary.crashes == 1) "" else "es"}.")
                },
            )
            TrackPlayer(track)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onShare(track) }, modifier = Modifier.weight(1f)) { Text("Share…") }
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f)) {
                    Text("Delete track", color = HbHeart)
                }
            }
            if (confirmDelete) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Delete this track?", color = HbText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
                    TextButton(onClick = { vm.deleteLastTrack(); confirmDelete = false }) { Text("Delete", color = HbHeart) }
                }
            }
            Text(
                "Saved only on this phone, in the app's private storage. Not backed up. " +
                    "The live readings are already erased.",
                color = HbTextDim, fontSize = 13.sp,
            )
        }
        BigButton("New jam", onClick = vm::newJam)
    }
}

@Composable
private fun TrackPlayer(file: File) {
    var playing by remember(file) { mutableStateOf(false) }
    var progress by remember(file) { mutableFloatStateOf(0f) }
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
    if (player == null) {
        Text("This track can't be played.", color = HbTextDim)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                if (playing) player.pause() else player.start()
                playing = !playing
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HbGold, contentColor = HbBg),
        ) { Text(if (playing) "Pause" else "Play your track", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    }
}

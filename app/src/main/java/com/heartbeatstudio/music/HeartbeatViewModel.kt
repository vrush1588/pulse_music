package com.heartbeatstudio.music

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.heartbeatstudio.presage.PresageSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

enum class Screen { Consent, Ready, Jam, Track }

enum class JamLength(val seconds: Int, val label: String) {
    One(60, "1 min"), Three(180, "3 min"), Five(300, "5 min")
}

/**
 * App state + the bridge from PresageSession (SDK callbacks) to the music engine.
 *
 * Data handling:
 *  - Live readings (pulse, breathing, HRV, expression) live only in memory, here, and are cleared
 *    when a jam ends. They are never written to disk or logged.
 *  - The ONLY thing saved is the generated .wav track, in app-private storage (filesDir/tracks).
 *  - Consent choices are memory-only too: closing the app resets them.
 */
class HeartbeatViewModel(app: Application) : AndroidViewModel(app), PresageSession.Listener {

    val presage = PresageSession(this)

    // ---------------- Navigation + consent (memory only) ----------------
    var screen by mutableStateOf(Screen.Consent)
    var cameraConsent by mutableStateOf(false)
    var expressionsOptIn by mutableStateOf(false)
    var telemetryOptIn by mutableStateOf(false)
    var permissionMessage by mutableStateOf<String?>(null)

    // ---------------- Jam setup ----------------
    var length by mutableStateOf(JamLength.Three)
    var startMood by mutableStateOf(Mood.MAJOR)
    var showCamera by mutableStateOf(false)

    // ---------------- Live jam state ----------------
    var active by mutableStateOf(false); private set
    var simulated by mutableStateOf(false); private set
    var secondsLeft by mutableIntStateOf(0); private set
    var status by mutableStateOf(PresageSession.Status.Idle); private set
    var hint by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var liveBpm by mutableStateOf<Float?>(null); private set
    var liveBreathRate by mutableStateOf<Float?>(null); private set
    var liveHrv by mutableStateOf<Double?>(null); private set
    var liveExpression by mutableStateOf<String?>(null); private set
    var mood by mutableStateOf(Mood.MAJOR); private set
    var energy by mutableStateOf(0.35f); private set
    var baselineReady by mutableStateOf(false); private set

    /** Raw breath phase 0..1 from the newest trace sample (the UI smooths it), null = no signal. */
    var breath by mutableStateOf<Float?>(null); private set

    /** Live waveforms for the visualizer, straight from the SDK (memory only, cleared each jam). */
    var pulseTrace by mutableStateOf<List<Float>>(emptyList()); private set
    var chestTrace by mutableStateOf<List<Float>>(emptyList()); private set
    var bellyTrace by mutableStateOf<List<Float>>(emptyList()); private set

    // ---------------- Result ----------------
    var lastSummary by mutableStateOf<SessionSummary?>(null); private set
    var lastTrack by mutableStateOf<File?>(null); private set
    var lastWasSimulated by mutableStateOf(false); private set
    var trackCount by mutableIntStateOf(0); private set

    private var mapper = SignalMapper()
    var engine: HeartbeatMusicEngine? = null; private set
    private var fakeJob: Job? = null

    init { refreshTrackCount() }

    /** Manual controls shown when expressions are off or in simulated mode. */
    val manualMood: Boolean get() = simulated || !expressionsOptIn

    // ---------------- PresageSession.Listener ----------------
    override fun onStatus(status: PresageSession.Status) { this.status = status }
    override fun onValidation(code: String?, hint: String) { this.hint = code?.let { hint.ifBlank { it } } }
    override fun onError(message: String) { error = message }

    override fun onPulse(bpm: Float) {
        if (!active) return
        liveBpm = bpm
        mapper.onPulse(bpm)                           // -> tempo + energy
        baselineReady = mapper.hasBaseline()
    }

    override fun onHrv(rmssdMs: Double) {
        if (!active) return
        liveHrv = rmssdMs
        mapper.onHrv(rmssdMs)                         // -> melody variety
    }

    override fun onExpression(label: String) {
        if (!active) return
        liveExpression = label
        mapper.onExpression(label)                    // -> key + crash
        mood = mapper.current().mood
    }

    override fun onPulseTrace(samples: List<Float>) {
        if (active) pulseTrace = samples
    }

    override fun onBreathing(perMinute: Float) {
        if (active) liveBreathRate = perMinute
    }

    override fun onTraces(chest: List<Float>, belly: List<Float>) {
        if (!active) return
        chestTrace = chest; bellyTrace = belly
        // Belly wave first (bigger, cleaner motion), chest as a fallback.
        val phase = breathPhase(belly) ?: breathPhase(chest)
        mapper.setBreath(phase)                       // -> pad swell + filter
        breath = phase
    }

    // ---------------- Jam control ----------------

    /** Starts the music. For a camera jam, MainActivity starts PresageSession right after. */
    fun beginJam(simulated: Boolean) {
        if (active) return
        clearLive()
        this.simulated = simulated
        mapper = SignalMapper(initialMood = startMood)
        mood = startMood
        val e = HeartbeatMusicEngine(mapper)
        engine = e
        e.start(viewModelScope, newTrackFile(), maxSeconds = length.seconds + 5)
        secondsLeft = length.seconds
        active = true
        screen = Screen.Jam
        if (simulated) startSimulation()
    }

    /** Called every second while the jam runs. Returns true when time is up. */
    fun tick(): Boolean {
        if (!active) return false
        secondsLeft = (secondsLeft - 1).coerceAtLeast(0)
        val p = mapper.current()
        energy = p.energy
        mood = p.mood
        return secondsLeft == 0
    }

    /** Stops the music, finishes the track file and shows the track screen. */
    suspend fun endJam() {
        if (!active) return
        active = false
        fakeJob?.cancel(); fakeJob = null
        val e = engine ?: return
        val summary = e.stop()
        engine = null
        lastWasSimulated = simulated
        val file = lastRecordedFile
        if (summary.durationSec < 1) {
            // Nothing useful was recorded: don't keep an empty file.
            file?.delete(); lastTrack = null; lastSummary = null
        } else {
            lastTrack = file; lastSummary = summary
        }
        clearLive()
        refreshTrackCount()
        screen = Screen.Track
    }

    fun setManualMood(m: Mood) {
        mapper.setMood(m)
        mood = m
    }

    fun crash() = mapper.onSurprise()

    fun newJam() {
        lastSummary = null
        lastTrack = null
        screen = Screen.Ready
    }

    // ---------------- Tracks (the only saved data) ----------------
    private val tracksDir: File get() = File(getApplication<Application>().filesDir, "tracks")
    private var lastRecordedFile: File? = null

    private fun newTrackFile(): File {
        tracksDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(tracksDir, "heartbeat_$stamp.wav").also { lastRecordedFile = it }
    }

    fun deleteLastTrack() {
        lastTrack?.delete()
        lastTrack = null
        lastSummary = null
        refreshTrackCount()
    }

    /** "Delete all my tracks". */
    fun deleteAllTracks() {
        if (active) return
        tracksDir.deleteRecursively()
        lastTrack = null
        lastSummary = null
        refreshTrackCount()
    }

    private fun refreshTrackCount() {
        trackCount = tracksDir.listFiles { f -> f.extension == "wav" }?.size ?: 0
    }

    // ---------------- Simulated mode (no camera) ----------------

    /**
     * Fake signals for trying the app without a camera (and for testing the music): pulse that
     * drifts between 65 and 120 bpm, and a breathing wave at ~7 breaths/min.
     */
    private fun startSimulation() {
        fakeJob?.cancel()
        fakeJob = viewModelScope.launch {
            var bpm = 70f
            var t = 0.0
            val belly = ArrayDeque<Float>()
            val wave = ArrayDeque<Float>()
            var beatPhase = 0.0
            var nextPulse = 0
            while (isActive) {
                // Pulse waveform: 30 samples/s, a fast upstroke and a slower fall with a small
                // second bump, like a real pulse wave.
                repeat(3) {
                    beatPhase = (beatPhase + bpm / 60.0 / 30.0) % 1.0
                    val up = if (beatPhase < 0.15) beatPhase / 0.15 else exp(-(beatPhase - 0.15) * 4.5)
                    val notch = 0.18 * exp(-((beatPhase - 0.45) * (beatPhase - 0.45)) / 0.003)
                    wave.addLast((up + notch + Random.nextDouble(-0.03, 0.03)).toFloat())
                }
                while (wave.size > 180) wave.removeFirst()
                onPulseTrace(wave.toList())

                // Breathing trace: 10 samples/s.
                t += 0.1
                belly.addLast((sin(2 * PI * t * 7.0 / 60.0) + Random.nextDouble(-0.05, 0.05)).toFloat())
                while (belly.size > 300) belly.removeFirst()
                onTraces(emptyList(), belly.toList())
                if (--nextPulse <= 0) {
                    nextPulse = 10 // 1 reading/s
                    onPulse(bpm)
                    onBreathing(7f)
                    bpm = (bpm + Random.nextFloat() * 4f - 1.5f).coerceIn(65f, 120f)
                }
                delay(100)
            }
        }
    }

    private fun clearLive() {
        status = PresageSession.Status.Idle
        hint = null; error = null
        liveBpm = null; liveBreathRate = null; liveHrv = null; liveExpression = null
        breath = null; energy = 0.35f; baselineReady = false
        pulseTrace = emptyList(); chestTrace = emptyList(); bellyTrace = emptyList()
    }

    override fun onCleared() {
        fakeJob?.cancel()
        engine?.stopNow()
        engine = null
        super.onCleared()
    }
}

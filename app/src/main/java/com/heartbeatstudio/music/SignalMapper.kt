package com.heartbeatstudio.music

/*
 * Heartbeat Studio: live body signals -> musical parameters.
 *
 * Pure Kotlin (no Android), so it is unit tested in SignalMapperTest.
 *
 *   pulse (bpm)        -> tempo, and "energy" (how far above your own resting pulse you are)
 *   belly breathing    -> 0..1 breath phase -> pad swell + filter (the music breathes with you)
 *   HRV (RMSSD)        -> melody variety
 *   expression         -> Happy = major key, Sad/Angry/... = minor, Neutral = no change,
 *                         Surprise = cymbal crash (with a cooldown)
 */

const val SAMPLE_RATE = 44_100

enum class Mood { MAJOR, MINOR }

/** What the composer needs to know right now. */
data class MusicParams(
    val bpm: Float,           // tempo = your heart rate (clamped 60..140)
    val energy: Float,        // 0..1, how many layers play
    val mood: Mood,           // major = bright, minor = moody
    val variety: Float,       // 0..1 from HRV: how adventurous the melody is
    val breath: Float?,       // 0..1 breath phase (1 = fully in), null = no breathing signal
)

/** The instrument layers that play at a given energy (same thresholds as HeartbeatComposer). */
fun layersFor(energy: Float): List<String> = buildList {
    add("Heartbeat kick")
    add("Breath pad")
    if (energy > 0.15f) add("Melody")
    if (energy > 0.25f) add(if (energy > 0.7f) "Fast hats" else "Hats")
    if (energy > 0.35f) add("Bass")
    if (energy > 0.45f) add("Snare")
}

class SignalMapper(
    initialMood: Mood = Mood.MAJOR,
    private val smoothing: Float = 0.15f,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private var smoothedPulse: Float? = null
    private var baseline: Float? = null
    private val baselineSamples = mutableListOf<Float>()
    private var smile = if (initialMood == Mood.MAJOR) 1f else 0f
    private var mood = initialMood
    private var variety = DEFAULT_VARIETY
    private var breath: Float? = null
    private var fx = false
    private var lastFxMs = Long.MIN_VALUE / 2

    /** Every pulse reading from SmartSpectra (bpm). The SDK value is already a ~12 s average. */
    @Synchronized
    fun onPulse(bpm: Float) {
        if (bpm !in 40f..200f) return // ignore glitchy readings
        val prev = smoothedPulse
        smoothedPulse = if (prev == null) bpm else prev + smoothing * (bpm - prev)
        // The first readings become "your resting pulse" for this jam.
        if (baseline == null) {
            baselineSamples += bpm
            if (baselineSamples.size >= BASELINE_READINGS) baseline = baselineSamples.average().toFloat()
        }
    }

    /** True once the resting-pulse baseline is learned (energy is relative to it). */
    @Synchronized
    fun hasBaseline(): Boolean = baseline != null

    /**
     * Top expression label from PresageSession ("Happy", "Neutral", "Surprise", "Sad", ...).
     * Neutral leaves the key alone: a resting face should not make the music sad.
     */
    fun onExpression(label: String) {
        val l = label.lowercase()
        when {
            "surpris" in l -> onSurprise()
            "happ" in l -> onSmile(1f)
            "neutral" in l -> Unit
            else -> onSmile(0f) // sad, angry, fear, disgust, contempt
        }
    }

    @Synchronized
    private fun onSmile(score: Float) {
        smile += 0.3f * (score.coerceIn(0f, 1f) - smile)
        // Hysteresis so the key doesn't flicker back and forth.
        mood = when {
            smile > 0.55f -> Mood.MAJOR
            smile < 0.35f -> Mood.MINOR
            else -> mood
        }
    }

    /** HRV RMSSD in ms (the SDK needs ~60 s before the first value). Higher -> livelier melody. */
    @Synchronized
    fun onHrv(rmssdMs: Double) {
        variety = (rmssdMs / 80.0).toFloat().coerceIn(0.1f, 1f)
    }

    /** Belly (or chest) breathing trace from the SDK; the newest sample sets the breath phase. */
    @Synchronized
    fun onBreathTrace(trace: List<Float>) {
        breath = breathPhase(trace)
    }

    /** For simulated mode / tests: set the breath phase directly (null = no signal). */
    @Synchronized
    fun setBreath(phase: Float?) {
        breath = phase?.coerceIn(0f, 1f)
    }

    /** Manual key choice (used when expressions are off, or in simulated mode). */
    @Synchronized
    fun setMood(m: Mood) {
        mood = m
        smile = if (m == Mood.MAJOR) 1f else 0f
    }

    /** Surprise face (or the "Crash" button) -> cymbal crash on the next bar, at most every few s. */
    @Synchronized
    fun onSurprise() {
        val now = nowMs()
        if (now - lastFxMs >= FX_COOLDOWN_MS) {
            fx = true
            lastFxMs = now
        }
    }

    @Synchronized
    fun consumeFx(): Boolean {
        val f = fx
        fx = false
        return f
    }

    @Synchronized
    fun current(): MusicParams {
        val pulse = smoothedPulse ?: DEFAULT_BPM
        val base = baseline ?: pulse
        // At resting pulse energy = 0.35; +20 bpm above resting = full energy.
        val energy = (0.35f + (pulse - base) / 20f).coerceIn(0f, 1f)
        return MusicParams(
            bpm = pulse.coerceIn(60f, 140f),
            energy = energy,
            mood = mood,
            variety = variety,
            breath = breath,
        )
    }

    companion object {
        const val DEFAULT_BPM = 72f
        const val DEFAULT_VARIETY = 0.3f
        const val BASELINE_READINGS = 10
        const val FX_COOLDOWN_MS = 4_000L
    }
}

/**
 * Where the newest sample of a breathing trace sits between the recent min and max, as 0..1
 * (0 = most "out", 1 = most "in"; the SDK traces go up on inhale). Null if there is not enough
 * data or the trace is flat.
 */
fun breathPhase(trace: List<Float>, minSamples: Int = 20): Float? {
    if (trace.size < minSamples) return null
    var lo = Float.POSITIVE_INFINITY
    var hi = Float.NEGATIVE_INFINITY
    for (v in trace) {
        if (v < lo) lo = v
        if (v > hi) hi = v
    }
    val range = hi - lo
    if (!range.isFinite() || range < 1e-6f) return null
    return ((trace.last() - lo) / range).coerceIn(0f, 1f)
}

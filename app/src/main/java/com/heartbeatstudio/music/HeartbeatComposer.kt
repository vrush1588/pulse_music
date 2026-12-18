package com.heartbeatstudio.music

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * HeartbeatComposer: writes the music one beat at a time. Pure Kotlin (no Android).
 *
 * Every drum and note is synthesized in code (no sound files), so the same samples are played
 * live AND saved to the .wav track.
 *
 * Two mix buses that live for the whole jam (no per-beat allocation of big buffers):
 *  - main: drums, bass, melody. Notes that ring past the beat simply stay in the bus.
 *  - pad:  the chord pad. It is rendered a bar ahead, but its volume and brightness are applied
 *          only when each beat is mixed, using the breath phase of THAT moment. So the pad swells
 *          and opens as you breathe in and softens as you breathe out, with about one beat of delay.
 */
class HeartbeatComposer(seed: Long = System.nanoTime()) {

    /** One rendered beat. [crash] = a cymbal crash starts on this beat. */
    class Beat(val samples: FloatArray, val index: Int, val params: MusicParams, val crash: Boolean, val kick: Boolean)

    private val rnd = Random(seed)
    private var beatIndex = 0
    private var melodyDegree = 9
    private var pendingCrash = false

    private val main = FloatArray(BUS_LEN)
    private val pad = FloatArray(BUS_LEN)
    private var padLowPass = 0f
    private var lastBreath = NEUTRAL_BREATH

    private val keyRoot = 57 // A3
    private val majorScale = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val minorScale = intArrayOf(0, 2, 3, 5, 7, 8, 10)
    private val majorProg = intArrayOf(0, 4, 5, 3) // I  - V  - vi  - IV
    private val minorProg = intArrayOf(0, 5, 2, 6) // i  - VI - III - VII

    /** Scale degree -> MIDI note, so every note is always "in key". */
    private fun note(degree: Int, mood: Mood): Int {
        val scale = if (mood == Mood.MAJOR) majorScale else minorScale
        val octave = Math.floorDiv(degree, 7)
        return keyRoot + 12 * octave + scale[Math.floorMod(degree, 7)]
    }

    /** Renders exactly one beat of audio (length depends on the tempo). */
    fun renderBeat(p: MusicParams, fx: Boolean): Beat {
        val bpm = p.bpm.coerceIn(60f, 140f)
        val beatLen = (60.0 / bpm * SAMPLE_RATE).toInt()
        val step = beatLen / 4
        if (fx) pendingCrash = true

        val beatInBar = beatIndex % 4
        val bar = beatIndex / 4
        val prog = if (p.mood == Mood.MAJOR) majorProg else minorProg
        val chordDeg = prog[bar % 4]
        val e = p.energy

        // Pad chord: always on, changes every bar.
        if (beatInBar == 0) {
            for (d in intArrayOf(0, 2, 4)) Synth.pad(pad, 0, beatLen * 4, note(chordDeg + d, p.mood), 0.05f)
        }

        // Crash on the very next beat after a surprise (so it feels like a reaction, not a delay).
        val crash = pendingCrash
        if (crash) {
            Synth.crash(main, 0, 0.35f, rnd)
            pendingCrash = false
        }

        // Kick as a heartbeat "lub-dub". Calm = beats 1 & 3, excited = every beat.
        val kick = beatInBar % 2 == 0 || e > 0.6f
        if (kick) {
            Synth.kick(main, 0, 0.9f)
            Synth.kick(main, step, 0.45f)
        }

        // Snare on 2 & 4 once energy builds.
        if (e > 0.45f && beatInBar % 2 == 1) Synth.snare(main, 0, 0.35f, rnd)

        // Hi-hats: 8ths, then 16ths when very energetic.
        if (e > 0.25f) {
            val hits = if (e > 0.7f) 4 else 2
            for (h in 0 until hits) Synth.hat(main, h * beatLen / hits, if (h == 0) 0.18f else 0.12f, rnd)
        }

        // Bass on the chord root.
        if (e > 0.35f && beatInBar % 2 == 0) {
            Synth.pluck(main, 0, beatLen * 2, note(chordDeg - 7, p.mood), 0.30f, bright = false)
        }

        // Melody: more notes when energy is higher.
        if (e > 0.15f) {
            for (s in 0 until 2) {
                if (rnd.nextFloat() < 0.25f + 0.5f * e) {
                    melodyDegree = nextMelodyDegree(chordDeg, p.variety)
                    Synth.pluck(
                        main, s * beatLen / 2, beatLen, note(melodyDegree, p.mood),
                        0.22f, bright = p.mood == Mood.MAJOR
                    )
                }
            }
        }

        val out = mixBeat(beatLen, p.breath ?: NEUTRAL_BREATH)
        val beat = Beat(out, beatIndex, p, crash, kick)
        beatIndex++
        return beat
    }

    /** main + breath-shaped pad for the next [len] samples, then advances both buses. */
    private fun mixBeat(len: Int, targetBreath: Float): FloatArray {
        val out = FloatArray(len)
        val from = lastBreath
        for (i in 0 until len) {
            val b = from + (targetBreath - from) * i / len   // glide, no clicks
            // In-breath opens a low-pass filter (brighter) and raises the volume.
            val cutoffHz = 300f + 2700f * b
            val a = 1f - exp(-2f * PI.toFloat() * cutoffHz / SAMPLE_RATE)
            padLowPass += a * (pad[i] - padLowPass)
            out[i] = main[i] + padLowPass * (0.45f + 0.95f * b)
        }
        lastBreath = targetBreath
        shift(main, len)
        shift(pad, len)
        return out
    }

    private fun shift(bus: FloatArray, by: Int) {
        System.arraycopy(bus, by, bus, 0, bus.size - by)
        bus.fill(0f, bus.size - by, bus.size)
    }

    /** Mostly steps to the nearest chord tone, sometimes a neighbour note: smooth, singable line. */
    private fun nextMelodyDegree(chordDeg: Int, variety: Float): Int {
        // Low HRV/variety: sticks to chord tones. High: more passing notes and jumps.
        val target = if (rnd.nextFloat() < 0.85f - 0.4f * variety) {
            intArrayOf(0, 2, 4)
                .map { chordDeg + it + 7 }
                .minByOrNull { abs(it - melodyDegree) + rnd.nextInt(3) }!!
        } else {
            val jump = if (rnd.nextFloat() < variety * 0.5f) 2 + rnd.nextInt(2) else 1
            melodyDegree + if (rnd.nextBoolean()) jump else -jump
        }
        return target.coerceIn(5, 14)
    }

    companion object {
        /** 8 s: longer than one bar at the slowest tempo (4 s) plus the longest tail. */
        const val BUS_LEN = 8 * SAMPLE_RATE
        const val NEUTRAL_BREATH = 0.5f
    }
}

/* ------------------------------------------------------------------ */
/*  Synth: tiny instruments made from maths                            */
/* ------------------------------------------------------------------ */

/** Sine lookup table: much cheaper than Math.sin for the many pad/pluck partials. */
private object Sine {
    private const val N = 4096
    private val table = FloatArray(N + 1) { sin(2 * PI * it / N).toFloat() }

    /** sin(2π · cycles) */
    fun at(cycles: Double): Float {
        val x = (cycles - floor(cycles)) * N
        val i = x.toInt()
        val f = (x - i).toFloat()
        return table[i] + f * (table[i + 1] - table[i])
    }
}

private object Synth {
    private fun hz(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

    fun kick(out: FloatArray, at: Int, gain: Float) {
        val len = (0.3 * SAMPLE_RATE).toInt()
        var cycles = 0.0
        for (i in 0 until len) {
            val idx = at + i; if (idx >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            cycles += (45 + 90 * exp(-t * 35)) / SAMPLE_RATE // pitch drops = "thump"
            out[idx] += (Sine.at(cycles) * exp(-t * 9) * gain).toFloat()
        }
    }

    fun snare(out: FloatArray, at: Int, gain: Float, rnd: Random) {
        val len = (0.18 * SAMPLE_RATE).toInt()
        for (i in 0 until len) {
            val idx = at + i; if (idx >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val tone = Sine.at(190 * t) * exp(-t * 30) * 0.4
            val noise = (rnd.nextDouble() * 2 - 1) * exp(-t * 22) * 0.7
            out[idx] += ((tone + noise) * gain).toFloat()
        }
    }

    fun hat(out: FloatArray, at: Int, gain: Float, rnd: Random) =
        brightNoise(out, at, 0.06, 70.0, gain * 0.5f, rnd)

    fun crash(out: FloatArray, at: Int, gain: Float, rnd: Random) =
        brightNoise(out, at, 1.5, 2.5, gain, rnd)

    private fun brightNoise(out: FloatArray, at: Int, seconds: Double, decay: Double, gain: Float, rnd: Random) {
        val len = (seconds * SAMPLE_RATE).toInt()
        var prev = 0.0
        for (i in 0 until len) {
            val idx = at + i; if (idx >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            val n = rnd.nextDouble() * 2 - 1
            val highPassed = n - prev; prev = n
            out[idx] += (highPassed * exp(-t * decay) * gain).toFloat()
        }
    }

    /** Plucked/piano-like note: a few harmonics with a fast attack and decay. */
    fun pluck(out: FloatArray, at: Int, len: Int, midi: Int, gain: Float, bright: Boolean) {
        val f = hz(midi)
        val tilt = if (bright) 1.2 else 2.0
        val amps = DoubleArray(4) { h -> 1.0 / (h + 1.0).pow(tilt) }
        for (i in 0 until len) {
            val idx = at + i; if (idx >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            var s = 0.0
            for (h in 0 until 4) s += Sine.at(f * (h + 1) * t) * amps[h]
            val env = min(1.0, t / 0.005) * exp(-t * 4)
            out[idx] += (s * env * gain).toFloat()
        }
    }

    /**
     * Soft, slowly swelling chord note: three slightly detuned voices with a few harmonics, so the
     * breath-controlled low-pass filter has something to open and close.
     */
    fun pad(out: FloatArray, at: Int, len: Int, midi: Int, gain: Float) {
        val f = hz(midi)
        val release = 0.5 * SAMPLE_RATE
        val detune = doubleArrayOf(1.0, 1.004, 0.996)
        for (i in 0 until len) {
            val idx = at + i; if (idx >= out.size) break
            val t = i.toDouble() / SAMPLE_RATE
            var s = 0.0
            for (d in detune) {
                val base = f * d * t
                s += Sine.at(base) + Sine.at(2 * base) * 0.5 + Sine.at(3 * base) * 0.33 + Sine.at(4 * base) * 0.25
            }
            val env = min(1.0, t / 0.4) * min(1.0, (len - i) / release)
            out[idx] += (s / 3 * env * gain).toFloat()
        }
    }
}

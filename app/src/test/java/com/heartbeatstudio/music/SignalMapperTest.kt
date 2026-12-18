package com.heartbeatstudio.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SignalMapperTest {

    @Test fun neutralFaceDoesNotChangeKey() {
        val m = SignalMapper(initialMood = Mood.MAJOR)
        repeat(20) { m.onExpression("Neutral") }
        assertEquals(Mood.MAJOR, m.current().mood)
    }

    @Test fun sadFaceTurnsMinorAndSmileTurnsMajorAgain() {
        val m = SignalMapper(initialMood = Mood.MAJOR)
        repeat(10) { m.onExpression("Sad") }
        assertEquals(Mood.MINOR, m.current().mood)
        repeat(10) { m.onExpression("Happy") }
        assertEquals(Mood.MAJOR, m.current().mood)
    }

    @Test fun crashHasCooldown() {
        var now = 0L
        val m = SignalMapper(nowMs = { now })
        m.onExpression("Surprise")
        assertTrue(m.consumeFx())
        now = 1_000; m.onExpression("Surprise")
        assertFalse(m.consumeFx())
        now = 5_000; m.onExpression("Surprise")
        assertTrue(m.consumeFx())
    }

    @Test fun energyRisesAbovePersonalBaseline() {
        val m = SignalMapper(smoothing = 1f)
        repeat(SignalMapper.BASELINE_READINGS) { m.onPulse(70f) }
        assertEquals(0.35f, m.current().energy, 0.01f)
        m.onPulse(80f)
        assertEquals(0.85f, m.current().energy, 0.01f)
        assertEquals(80f, m.current().bpm, 0.01f)
    }

    @Test fun glitchyPulseIgnored() {
        val m = SignalMapper()
        m.onPulse(250f)
        assertEquals(SignalMapper.DEFAULT_BPM, m.current().bpm, 0.01f)
    }

    @Test fun breathPhaseFollowsTrace() {
        val rising = List(30) { it.toFloat() }
        assertEquals(1f, breathPhase(rising)!!, 1e-6f)
        assertNull(breathPhase(List(30) { 1f }))  // flat
        assertNull(breathPhase(List(5) { it.toFloat() })) // too short
    }

    @Test fun composerBeatLengthFollowsTempoAndStaysFinite() {
        val c = HeartbeatComposer(seed = 1)
        val p = MusicParams(bpm = 120f, energy = 1f, mood = Mood.MINOR, variety = 1f, breath = 1f)
        repeat(16) {
            val beat = c.renderBeat(p, fx = it == 3)
            assertEquals(SAMPLE_RATE / 2, beat.samples.size)
            assertTrue(beat.samples.all { s -> s.isFinite() })
            assertEquals(it == 3, beat.crash)
        }
    }

    @Test fun wavHeaderHasCorrectSizes() {
        val f = File.createTempFile("hbtest", ".wav")
        try {
            WavWriter(f).use { it.write(ShortArray(1000)); it.write(ShortArray(500)) }
            assertEquals(44L + 3000L, f.length())
            val bytes = f.readBytes()
            val dataSize = (bytes[40].toInt() and 0xFF) or ((bytes[41].toInt() and 0xFF) shl 8)
            assertEquals(3000, dataSize)
        } finally {
            f.delete()
        }
    }
}

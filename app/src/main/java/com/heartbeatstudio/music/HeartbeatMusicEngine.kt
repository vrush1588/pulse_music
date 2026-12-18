package com.heartbeatstudio.music

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.tanh

/** Numbers for the "track card" at the end of a jam. */
data class SessionSummary(
    val durationSec: Int,
    val avgBpm: Int,
    val minBpm: Int,
    val maxBpm: Int,
    val mainMood: Mood,
    val peakEnergy: Float,
    val crashes: Int,
    val breathShaped: Boolean, // did a breathing signal shape the pad at some point?
)

/**
 * Plays the music live and streams it into a .wav file at the same time.
 *
 *   SignalMapper.current() -> HeartbeatComposer.renderBeat() -> AudioTrack (+ WavWriter)
 *
 * Design choices (fixes over the first draft):
 *  - ~1 s AudioTrack buffer: rendering a beat never has to beat a 40-80 ms deadline, so no clicks.
 *    The extra delay doesn't matter: pulse is a ~12 s average anyway.
 *  - Non-blocking writes + delay(): the loop is always cancellable, so stop() can never hang.
 *  - The track streams to disk as it plays: memory use stays flat however long the jam is.
 */
class HeartbeatMusicEngine(private val mapper: SignalMapper) {

    /** Where playback is right now (for visuals that stay in time with what you hear). */
    data class Position(val beatIndex: Int, val fraction: Float, val params: MusicParams, val crash: Boolean, val kick: Boolean)

    private class Mark(val startFrame: Long, val frames: Int, val beat: HeartbeatComposer.Beat)

    private val composer = HeartbeatComposer()
    private val lock = Any()
    private val marks = ArrayDeque<Mark>()
    private val history = mutableListOf<MusicParams>()
    private var crashes = 0
    private var framesRendered = 0L
    private var writer: WavWriter? = null

    @Volatile private var track: AudioTrack? = null
    private var job: Job? = null

    val isRunning: Boolean get() = job?.isActive == true

    /**
     * @param outFile where to stream the track (null = play only)
     * @param maxSeconds hard cap on how much music is generated
     */
    fun start(scope: CoroutineScope, outFile: File?, maxSeconds: Int) {
        if (job != null) return
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuf * 2, SAMPLE_RATE * 2)) // ≈1 s of 16-bit mono
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t

        synchronized(lock) {
            marks.clear(); history.clear(); crashes = 0; framesRendered = 0
            writer = outFile?.let { WavWriter(it) }
        }
        t.play()

        val maxFrames = maxSeconds.toLong() * SAMPLE_RATE
        job = scope.launch(Dispatchers.Default) {
            while (isActive && framesRendered < maxFrames) {
                val beat = composer.renderBeat(mapper.current(), mapper.consumeFx())
                val pcm = toPcm16(beat.samples)
                synchronized(lock) {
                    marks.addLast(Mark(framesRendered, pcm.size, beat))
                    while (marks.size > 64) marks.removeFirst()
                    history += beat.params
                    if (beat.crash) crashes++
                    framesRendered += pcm.size
                    writer?.write(pcm)
                }
                var off = 0
                while (off < pcm.size && isActive) {
                    val n = t.write(pcm, off, pcm.size - off, AudioTrack.WRITE_NON_BLOCKING)
                    if (n < 0) return@launch // track released / error
                    off += n
                    if (n == 0) delay(15)    // buffer full: wait, cancellably
                }
            }
        }
    }

    /** Playback position for the visualizer, or null when not playing. */
    fun position(): Position? {
        val t = track ?: return null
        val played = runCatching { t.playbackHeadPosition.toLong() and 0xFFFF_FFFFL }.getOrNull() ?: return null
        synchronized(lock) {
            val m = marks.lastOrNull { it.startFrame <= played } ?: return null
            val frac = ((played - m.startFrame).toFloat() / m.frames).coerceIn(0f, 1f)
            return Position(m.beat.index, frac, m.beat.params, m.beat.crash, m.beat.kick)
        }
    }

    /** Stops playback, finishes the .wav file and returns the track numbers. */
    suspend fun stop(): SessionSummary {
        job?.cancelAndJoin()
        job = null
        releaseTrack()
        synchronized(lock) { writer?.close(); writer = null }
        return summary()
    }

    /** Non-suspending stop for ViewModel.onCleared(). Also finishes the file so it stays valid. */
    fun stopNow() {
        job?.cancel()
        job = null
        releaseTrack()
        synchronized(lock) { writer?.close(); writer = null }
    }

    private fun releaseTrack() {
        val t = track ?: return
        track = null
        runCatching { t.pause(); t.flush(); t.stop() }
        t.release()
    }

    fun summary(): SessionSummary = synchronized(lock) {
        val h = history
        if (h.isEmpty()) return SessionSummary(0, 0, 0, 0, Mood.MAJOR, 0f, 0, false)
        val bpms = h.map { it.bpm }
        SessionSummary(
            durationSec = (framesRendered / SAMPLE_RATE).toInt(),
            avgBpm = bpms.average().toInt(),
            minBpm = bpms.min().toInt(),
            maxBpm = bpms.max().toInt(),
            mainMood = if (h.count { it.mood == Mood.MAJOR } * 2 >= h.size) Mood.MAJOR else Mood.MINOR,
            peakEnergy = h.maxOf { it.energy },
            crashes = crashes,
            breathShaped = h.any { it.breath != null },
        )
    }

    private fun toPcm16(x: FloatArray) = ShortArray(x.size) { i ->
        (tanh(x[i] * 1.2f) * 0.9f * Short.MAX_VALUE).toInt().toShort() // soft-clip, no harsh distortion
    }
}

/** Streams 16-bit mono PCM to a .wav file; the header sizes are filled in on close(). */
class WavWriter(private val file: File) : Closeable {
    private val out = BufferedOutputStream(FileOutputStream(file), 64 * 1024)
    private var dataBytes = 0L
    private var closed = false

    init { out.write(ByteArray(44)) } // placeholder header

    fun write(pcm: ShortArray) {
        if (closed) return
        val b = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.asShortBuffer().put(pcm)
        out.write(b.array())
        dataBytes += pcm.size * 2L
    }

    override fun close() {
        if (closed) return
        closed = true
        out.close()
        RandomAccessFile(file, "rw").use { it.seek(0); it.write(header(dataBytes)) }
    }

    private fun header(dataBytes: Long): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt((36 + dataBytes).toInt()); h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()); h.putInt(16)
        h.putShort(1)                 // PCM
        h.putShort(1)                 // mono
        h.putInt(SAMPLE_RATE); h.putInt(SAMPLE_RATE * 2)
        h.putShort(2); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(dataBytes.toInt())
        return h.array()
    }
}

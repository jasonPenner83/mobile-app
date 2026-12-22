package io.music_assistant.client.ui.compose.home.players.playscreen

import io.music_assistant.sendspin.api.AudioSink
import io.music_assistant.sendspin.api.MonotonicClock
import io.music_assistant.sendspin.api.SinkFormat
import io.music_assistant.sendspin.api.SinkHandle
import io.music_assistant.sendspin.api.SinkPosition
import kotlin.concurrent.Volatile

/** The sound that this device plays right now, as loudness bands. */
interface SpectrumSource {
    /** Fills [bands] (bass first, 0 to 1). False while this device plays nothing. Call it from one thread. */
    fun read(bands: FloatArray): Boolean
}

/**
 * Passes the audio of the built-in player on to [delegate] and keeps the last moments of it for the
 * visualizer. The sink buffers audio before it is heard, so [read] looks at the part that the device
 * plays now and not at the part written last. It copies samples only while something reads them.
 */
class SpectrumTapSink(
    private val delegate: AudioSink,
    private val clock: MonotonicClock,
) : AudioSink, SpectrumSource {
    @Volatile
    private var active: Tap? = null

    @Volatile
    private var lastReadMicros: Long? = null

    private val analyzers = mutableMapOf<Int, Pair<SpectrumAnalyzer, FloatArray>>()

    override fun open(format: SinkFormat): SinkHandle {
        val handle = delegate.open(format)
        return if (format.isPcm) Tap(handle, format).also { active = it } else handle
    }

    override fun read(bands: FloatArray): Boolean {
        val now = clock.nowMicros()
        lastReadMicros = now
        val tap = active ?: return false
        // The same time span at every rate, so the bass keeps its resolution.
        var size = BASE_WINDOW
        while (size * BASE_RATE < BASE_WINDOW * tap.format.sampleRate) size *= 2
        val (analyzer, window) = analyzers.getOrPut(size) { SpectrumAnalyzer(size) to FloatArray(size) }
        if (!tap.copyHeard(window, now)) return false
        analyzer.analyze(window, tap.format.sampleRate, bands)
        return true
    }

    private fun isWatched() = lastReadMicros?.let { clock.nowMicros() - it < WATCH_TIMEOUT_MICROS } == true

    private inner class Tap(private val handle: SinkHandle, val format: SinkFormat) : SinkHandle by handle {
        // Written by the audio thread and read by the UI. A torn read only bends one frame of the picture.
        private val ring = FloatArray(RING_FRAMES)

        /** Frames since the last flush, like the position of the sink. */
        @Volatile
        private var written = 0L

        /** The first frame of the run that is in [ring]. */
        @Volatile
        private var ringStart = 0L

        @Volatile
        private var position: SinkPosition? = null

        override fun write(pcm: ByteArray, offset: Int, length: Int): Int {
            val accepted = handle.write(pcm, offset, length)
            if (accepted > 0) capture(pcm, offset, accepted / format.bytesPerFrame)
            return accepted
        }

        private fun capture(pcm: ByteArray, offset: Int, frames: Int) {
            val start = written
            if (isWatched()) {
                val bytesPerSample = format.bitDepth / BITS_PER_BYTE
                for (frame in 0 until frames) {
                    var sum = 0f
                    for (channel in 0 until format.channels) {
                        val at = offset + frame * format.bytesPerFrame + channel * bytesPerSample
                        sum += sample(pcm, at + bytesPerSample - 1)
                    }
                    ring[((start + frame) % RING_FRAMES).toInt()] = sum / format.channels
                }
            } else {
                ringStart = start + frames
            }
            written = start + frames
        }

        /** The top 16 bits of a little-endian sample whose last byte is at [last]. */
        private fun sample(pcm: ByteArray, last: Int): Float =
            ((pcm[last].toInt() shl BITS_PER_BYTE) or (pcm[last - 1].toInt() and BYTE_MASK)) / SAMPLE_SCALE

        /** Copies the samples that end at the frame that plays at [now]. False if they are not there. */
        fun copyHeard(window: FloatArray, now: Long): Boolean {
            val at = position ?: return false
            val end = written
            val heard = at.framesPlayed + (now - at.atMicros) * format.sampleRate / MICROS_PER_SECOND
            // Far past the last sample: the stream stopped.
            if (heard > end + format.sampleRate / STOPPED_PART) return false
            val from = minOf(heard, end) - window.size
            if (from < ringStart || end - from > RING_FRAMES) return false
            for (i in window.indices) window[i] = ring[((from + i) % RING_FRAMES).toInt()]
            return true
        }

        override fun position(): SinkPosition? = handle.position().also { position = it }

        override fun flush() {
            handle.flush()
            position = null
            written = 0L
            ringStart = 0L
        }

        override fun close() {
            if (active === this) active = null
            handle.close()
        }
    }

    private companion object {
        const val BASE_WINDOW = 2048
        const val BASE_RATE = 48_000

        /** 2.7 s at 48 kHz and 0.7 s at 192 kHz, more than the sink holds. */
        const val RING_FRAMES = 1 shl 17
        const val STOPPED_PART = 4
        const val WATCH_TIMEOUT_MICROS = 1_000_000L
        const val MICROS_PER_SECOND = 1_000_000L
        const val BITS_PER_BYTE = 8
        const val BYTE_MASK = 0xFF
        const val SAMPLE_SCALE = 32_768f
    }
}

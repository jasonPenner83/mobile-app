package io.music_assistant.client.ui.compose.home.players.playscreen

import io.music_assistant.sendspin.api.AudioSink
import io.music_assistant.sendspin.api.SinkEvent
import io.music_assistant.sendspin.api.SinkFormat
import io.music_assistant.sendspin.api.SinkHandle
import io.music_assistant.sendspin.api.SinkPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpectrumTest {
    private var now = 0L
    private val device = FakeSink()
    private val tap = SpectrumTapSink(device) { now }
    private val bands = FloatArray(VisualizerState.BANDS)

    @Test
    fun `a low tone fills the low bands and a high tone the high bands`() {
        val analyzer = SpectrumAnalyzer(2048)
        val loudest = listOf(80, 1_000, 10_000).map { hz ->
            analyzer.analyze(FloatArray(2048) { tone(hz, it) }, RATE, bands)
            bands.indices.maxBy { bands[it] }
        }
        assertEquals(loudest.sorted(), loudest)
        assertTrue(loudest.first() < 10 && loudest.last() > 38, "Loudest bands: $loudest")
    }

    @Test
    fun `silence gives no level`() {
        SpectrumAnalyzer(2048).analyze(FloatArray(2048), RATE, bands)
        assertTrue(bands.all { it == 0f })
    }

    @Test
    fun `shows the sound that plays and not the sound that waits in the buffer`() {
        listOf(16, 24).forEach { bitDepth ->
            val handle = open(bitDepth)
            handle.write(pcm(80, RATE / 2, bitDepth))
            handle.write(pcm(10_000, RATE / 2, bitDepth))

            device.played = RATE / 4L
            handle.position()
            assertTrue(tap.read(bands))
            assertTrue(bands.indices.maxBy { bands[it] } < 10, "The low tone plays")

            // The position is a quarter of a second old, so the device has moved on since.
            device.played = RATE / 2L
            handle.position()
            now += 250_000
            assertTrue(tap.read(bands))
            assertTrue(bands.indices.maxBy { bands[it] } > 38, "The high tone plays")
        }
    }

    @Test
    fun `has no sound before the device plays and after the stream ends`() {
        val handle = open(bitDepth = 16)
        assertFalse(tap.read(bands))
        handle.write(pcm(80, RATE / 2, 16))
        assertFalse(tap.read(bands))

        device.played = RATE / 4L
        handle.position()
        assertTrue(tap.read(bands))
        now += 2_000_000
        assertFalse(tap.read(bands), "Nothing was written for two seconds")

        handle.flush()
        assertFalse(tap.read(bands))
        handle.close()
        assertFalse(tap.read(bands))
    }

    @Test
    fun `passes on what the device accepts`() {
        val handle = open(bitDepth = 16)
        device.accepts = 400
        assertEquals(400, handle.write(pcm(80, 1_000, 16)))
        device.accepts = -1
        assertEquals(-1, handle.write(pcm(80, 1_000, 16)))
    }

    @Test
    fun `the picture moves with the music and rests after it`() {
        val state = VisualizerState()
        val silent = object : SpectrumSource {
            override fun read(bands: FloatArray) = false
        }
        repeat(30) { state.advance(0.033f, playing = true, silent) { 1f } }
        assertTrue(state.energy > 0.2f && !state.isStill)
        assertTrue(state.levels.all { it in 0f..1f })
        repeat(150) { state.advance(0.033f, playing = false, silent) { 1f } }
        assertTrue(state.isStill)
    }

    @Test
    fun `finds the beats and forgets them`() {
        val state = VisualizerState()
        var step = 0
        val drum = object : SpectrumSource {
            // Two beats a second, over a steady tone.
            override fun read(bands: FloatArray): Boolean {
                for (i in bands.indices) bands[i] = if (i < 9 && step % 15 < 3) 1f else 0.4f
                step++
                return true
            }
        }
        val beats = mutableSetOf<Int>()
        repeat(150) {
            state.advance(1 / 30f, playing = true, drum) { 1f }
            beats += state.bursts.map { it.number }
        }
        assertTrue(beats.size in 9..11, "Beats in five seconds: ${beats.size}")
        repeat(150) { state.advance(1 / 30f, playing = false, drum) { 1f } }
        assertTrue(state.bursts.isEmpty() && state.isStill)
    }

    @Test
    fun `keeps the sound of the last seconds in rows`() {
        val state = VisualizerState()
        val full = object : SpectrumSource {
            override fun read(bands: FloatArray): Boolean = true.also { bands.fill(1f) }
        }
        repeat(30) { state.advance(1 / 30f, playing = true, full) { 1f } }
        assertTrue(state.row(0).all { it > 0.9f })
        assertTrue(state.row(VisualizerState.ROWS - 1).all { it == 0f }, "One second does not reach the oldest row")
        assertTrue(state.rowPart in 0f..1f)
    }

    @Test
    fun `the loudness of a track follows its position`() {
        val waveform = listOf(0.1f, 0.5f)
        assertEquals(0.2f, trackLoudness(waveform, position = 10.0, duration = 100.0))
        assertEquals(1f, trackLoudness(waveform, position = 60.0, duration = 100.0))
        assertEquals(1f, trackLoudness(waveform, position = 100.0, duration = 100.0))
        assertTrue(abs(trackLoudness(null, position = 1.0, duration = 100.0) - 0.5f) < 0.2f)
    }

    @Test
    fun `the sound of the server plays at its time on the clock of the server`() {
        listOf(48_000, 96_000).forEach { rate ->
            val waves = WaveTimeline()
            val ahead = 7_000_000L
            val spacing = 1_024 * 1_000_000L / rate
            val count = (rate / 1_024)
            for (i in 0 until count) {
                val hz = if (i < count / 2) 80 else 10_000
                waves.add(wave(ahead + (i + 1) * spacing, hz, rate, i))
            }
            assertFalse(waves.read(200_000, bands), "The clock of the server is not known yet")
            waves.setClock(sentMicros = 0, serverMicros = ahead + 5_000, receivedMicros = 10_000)

            assertTrue(waves.read(300_000, bands))
            assertTrue(bands.indices.maxBy { bands[it] } < 10, "The low tone plays at $rate Hz")
            assertTrue(waves.read(800_000, bands))
            assertTrue(bands.indices.maxBy { bands[it] } > 38, "The high tone plays at $rate Hz")
            assertFalse(waves.read(1_500_000, bands), "The sound is over")
        }
    }

    private fun wave(endMicros: Long, hz: Int, rate: Int, part: Int) = ByteArray(9 + 1_024) { i ->
        when {
            i == 0 -> 22
            i < 9 -> (endMicros shr (8 * (8 - i))).toByte()
            else -> (128 + 127 * 0.5 * sin(2 * PI * hz * (part * 1_024 + i - 9) / rate)).toInt().toByte()
        }
    }

    /** Opens a stream that the visualizer already watches. */
    private fun open(bitDepth: Int): SinkHandle {
        val handle = tap.open(SinkFormat(RATE, channels = 2, bitDepth))
        tap.read(bands)
        return handle
    }

    private fun SinkHandle.write(pcm: ByteArray) = write(pcm, 0, pcm.size)

    private fun tone(hz: Int, frame: Int) = sin(2 * PI * hz * frame / RATE).toFloat() * 0.5f

    private fun pcm(hz: Int, frames: Int, bitDepth: Int): ByteArray {
        val bytes = bitDepth / 8
        return ByteArray(frames * 2 * bytes) { i ->
            val value = (tone(hz, i / (2 * bytes)) * (1 shl (bitDepth - 1))).toInt()
            (value shr (8 * (i % bytes))).toByte()
        }
    }

    private inner class FakeSink : AudioSink {
        var played = 0L
        var accepts: Int? = null

        override fun open(format: SinkFormat) = object : SinkHandle {
            override val latencyMicros: Long? = null
            override val events: Flow<SinkEvent> = emptyFlow()
            override fun write(pcm: ByteArray, offset: Int, length: Int) = accepts ?: length
            override fun pause() = Unit
            override fun resume() = Unit
            override fun flush() = Unit
            override fun position() = SinkPosition(played, now)
            override fun underrunCount() = 0
            override fun close() = Unit
        }
    }

    private companion object {
        const val RATE = 48_000
    }
}

package io.music_assistant.client.ui.compose.home.players.playscreen

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Splits a window of audio into loudness bands from bass to treble, each 0 to 1. The bands are spaced
 * by pitch, so an octave gets the same number of bands everywhere. Not thread safe: it reuses its buffers.
 */
internal class SpectrumAnalyzer(private val windowSize: Int) {
    private val real = FloatArray(windowSize)
    private val imaginary = FloatArray(windowSize)
    private val magnitude = FloatArray(windowSize / 2)
    private val hann = FloatArray(windowSize) { (0.5 - 0.5 * cos(2 * PI * it / (windowSize - 1))).toFloat() }
    private val cosines = FloatArray(windowSize / 2) { cos(2 * PI * it / windowSize).toFloat() }
    private val sines = FloatArray(windowSize / 2) { sin(2 * PI * it / windowSize).toFloat() }

    init {
        require(windowSize.countOneBits() == 1) { "The window must be a power of two, got $windowSize" }
    }

    /** Analyzes [samples] (mono, -1 to 1, [windowSize] long) into [bands]. */
    fun analyze(samples: FloatArray, sampleRate: Int, bands: FloatArray) {
        for (i in 0 until windowSize) {
            real[i] = samples[i] * hann[i]
            imaginary[i] = 0f
        }
        transform()
        // A full-scale tone reads 1: the FFT halves it, and so does the Hann window.
        val scale = FULL_SCALE / windowSize
        for (i in magnitude.indices) {
            magnitude[i] = sqrt(real[i] * real[i] + imaginary[i] * imaginary[i]) * scale
        }
        val top = minOf(MAX_HZ, sampleRate / 2f)
        val binsPerHz = windowSize.toFloat() / sampleRate
        val octaves = log2(top / MIN_HZ)
        for (band in bands.indices) {
            val low = MIN_HZ * 2f.pow(octaves * band / bands.size)
            val high = MIN_HZ * 2f.pow(octaves * (band + 1) / bands.size)
            val db = DB_PER_DECADE * log10(peak(low * binsPerHz, high * binsPerHz) + SILENCE)
            // Music gets quieter with the pitch, so the treble would never move without a lift.
            val lift = TREBLE_LIFT_DB * log2(sqrt(low * high) / LIFT_CENTER_HZ)
            bands[band] = ((db + lift + RANGE_DB) / RANGE_DB).coerceIn(0f, 1f)
        }
    }

    /** The loudest bin of a band, or the value between two bins where the band is narrower than one. */
    private fun peak(from: Float, to: Float): Float {
        val first = floor(from).toInt() + 1
        val last = floor(to).toInt().coerceAtMost(magnitude.lastIndex)
        var peak = between((from + to) / 2)
        for (i in first..last) peak = maxOf(peak, magnitude[i])
        return peak
    }

    private fun between(position: Float): Float {
        val index = position.toInt().coerceIn(0, magnitude.lastIndex - 1)
        val part = (position - index).coerceIn(0f, 1f)
        return magnitude[index] * (1 - part) + magnitude[index + 1] * part
    }

    /** In-place radix-2 FFT. */
    private fun transform() {
        var target = 0
        for (i in 1 until windowSize) {
            var bit = windowSize shr 1
            while (target and bit != 0) {
                target = target xor bit
                bit = bit shr 1
            }
            target = target xor bit
            if (i < target) {
                real[i] = real[target].also { real[target] = real[i] }
                imaginary[i] = imaginary[target].also { imaginary[target] = imaginary[i] }
            }
        }
        var length = 2
        while (length <= windowSize) {
            val half = length / 2
            val step = windowSize / length
            for (start in 0 until windowSize step length) {
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val c = cosines[k * step]
                    val s = sines[k * step]
                    val re = real[b] * c + imaginary[b] * s
                    val im = imaginary[b] * c - real[b] * s
                    real[b] = real[a] - re
                    imaginary[b] = imaginary[a] - im
                    real[a] += re
                    imaginary[a] += im
                }
            }
            length *= 2
        }
    }

    private companion object {
        const val MIN_HZ = 45f
        const val MAX_HZ = 14_000f
        const val FULL_SCALE = 4f
        const val DB_PER_DECADE = 20f
        const val SILENCE = 1e-7f
        const val RANGE_DB = 60f
        const val TREBLE_LIFT_DB = 3f
        const val LIFT_CENTER_HZ = 500f
    }
}

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * What the visualizer draws, moved on one step for each frame. The bands jump up with a beat and fall
 * slowly, and the picture scales itself to the loudness of the track.
 */
@Stable
internal class VisualizerState {
    /** Loudness of each band, bass first, 0 to 1. */
    val levels = FloatArray(BANDS)

    /** The markers that hang above the bars and fall after them. */
    val peaks = FloatArray(BANDS)

    /** 0 to 1, moves with the kick drum. */
    var bass = 0f
        private set

    /** Overall loudness, 0 to 1. */
    var energy = 0f
        private set

    /** Jumps to 1 with a beat, and fades. */
    var beat = 0f
        private set

    /** How far the picture has flown. It runs with the music and faster on a beat. */
    var travel = 0f
        private set

    /** The last beats, oldest first. */
    val bursts: List<Burst> get() = recentBursts

    /** Seconds of motion. It stands still with the music. */
    var time = 0f
        private set

    /** Changes with each step. Read it in the draw phase to redraw. */
    var frame by mutableLongStateOf(0L)
        private set

    private val target = FloatArray(BANDS)
    private val recentBursts = ArrayDeque<Burst>()
    private var beats = 0
    private var averageBass = 0f
    private var sinceBeat = 0f

    private val rows = Array(ROWS) { FloatArray(BANDS) }
    private var newestRow = 0

    /** How far the next row is, 0 to 1. The rows move by this between two steps. */
    var rowPart = 0f
        private set
    private var ceiling = START_CEILING

    /** The [levels] of the last seconds, one row for each [ROW_SECONDS]. [age] 0 is the newest. */
    fun row(age: Int): FloatArray = rows[(newestRow + age) % ROWS]

    val isStill: Boolean get() = levels.all { it < STILL } && peaks.all { it < STILL }

    /**
     * Moves on by [seconds]. [spectrum] gives the sound of this device. While it has none, the music
     * plays on another speaker, and [loudness] (0 to 1) of the track drives a made-up spectrum.
     */
    fun advance(seconds: Float, playing: Boolean, spectrum: SpectrumSource, loudness: () -> Float) {
        time += seconds * (REST_SPEED + energy)
        when {
            !playing -> target.fill(0f)
            spectrum.read(target) -> fitToLoudness(seconds)
            else -> imagine(loudness())
        }
        val rise = 1 - exp(-seconds / RISE_SECONDS)
        val fall = 1 - exp(-seconds / FALL_SECONDS)
        for (i in levels.indices) {
            levels[i] += (target[i] - levels[i]) * if (target[i] > levels[i]) rise else fall
            peaks[i] = max(levels[i], peaks[i] - seconds * PEAK_FALL_PER_SECOND).coerceAtLeast(0f)
        }
        bass = levels.average(0, BASS_BANDS)
        energy = levels.average(0, BANDS)
        findBeat(seconds, playing)
        travel += seconds * (REST_TRAVEL + energy + BEAT_TRAVEL * beat)
        keepRow(seconds)
        frame++
    }

    /** A quiet track fills the screen too: the loudest band of the last seconds is the top. */
    private fun fitToLoudness(seconds: Float) {
        ceiling = max(target.max(), ceiling - seconds * CEILING_FALL_PER_SECOND).coerceAtLeast(MIN_CEILING)
        // The square makes the difference between a beat and the rest larger.
        for (i in target.indices) target[i] = (target[i] / ceiling).let { it * it }
    }

    /** A beat is bass that is clearly louder than the bass of the last half second. */
    private fun findBeat(seconds: Float, playing: Boolean) {
        beat *= exp(-seconds / BEAT_FADE_SECONDS)
        sinceBeat += seconds
        recentBursts.forEach { it.age += seconds }
        while (recentBursts.firstOrNull()?.let { it.age > BURST_SECONDS } == true) recentBursts.removeFirst()
        val now = target.average(0, BEAT_BANDS)
        if (playing && sinceBeat > MIN_BEAT_SECONDS && now > averageBass * BEAT_RATIO + BEAT_MARGIN) {
            sinceBeat = 0f
            beat = 1f
            recentBursts.addLast(Burst(beats++))
            if (recentBursts.size > MAX_BURSTS) recentBursts.removeFirst()
        }
        averageBass += (now - averageBass) * (1 - exp(-seconds / AVERAGE_SECONDS))
    }

    private fun keepRow(seconds: Float) {
        rowPart += seconds / ROW_SECONDS
        // A late frame moves on by more than one row.
        while (rowPart >= 1) {
            rowPart--
            newestRow = (newestRow + ROWS - 1) % ROWS
            levels.copyInto(rows[newestRow])
        }
    }

    private fun imagine(loudness: Float) {
        for (i in target.indices) {
            val slow = sin(time * SLOW_WAVE + i * SLOW_STEP)
            val quick = sin(time * QUICK_WAVE + i * QUICK_STEP + slow)
            val slope = 1 - TREBLE_DROP * i / BANDS
            target[i] = (loudness * slope * (IMAGINED_BASE + IMAGINED_SWING * slow * quick)).coerceIn(0f, 1f)
        }
    }

    /** One beat, [age] seconds ago. The [number] makes its look, so each frame draws the same one. */
    class Burst(val number: Int) {
        var age = 0f
            internal set
    }

    companion object {
        const val BANDS = 48
        const val ROWS = 24
        const val ROW_SECONDS = 0.09f
        const val BURST_SECONDS = 1.9f
        private const val MAX_BURSTS = 7
        private const val BEAT_BANDS = 6
        private const val BEAT_RATIO = 1.25f
        private const val BEAT_MARGIN = 0.05f
        private const val MIN_BEAT_SECONDS = 0.24f
        private const val BEAT_FADE_SECONDS = 0.22f
        private const val AVERAGE_SECONDS = 0.5f
        private const val REST_TRAVEL = 0.15f
        private const val BEAT_TRAVEL = 0.6f
        private const val BASS_BANDS = 9
        private const val START_CEILING = 0.8f
        private const val MIN_CEILING = 0.35f
        private const val CEILING_FALL_PER_SECOND = 0.04f
        private const val RISE_SECONDS = 0.025f
        private const val FALL_SECONDS = 0.16f
        private const val PEAK_FALL_PER_SECOND = 0.45f
        private const val REST_SPEED = 0.25f
        private const val STILL = 0.004f
        private const val SLOW_WAVE = 2.1f
        private const val SLOW_STEP = 0.31f
        private const val QUICK_WAVE = 5.3f
        private const val QUICK_STEP = (PI * 0.37).toFloat()
        private const val IMAGINED_BASE = 0.6f
        private const val IMAGINED_SWING = 0.4f
        private const val TREBLE_DROP = 0.45f
    }
}

/** The average of the bands [from] until [to]. */
internal fun FloatArray.average(from: Int, to: Int): Float {
    var sum = 0f
    for (i in from until to) sum += this[i]
    return sum / (to - from)
}

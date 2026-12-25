// Shapes, alphas and speeds of the picture are visual design tokens.
@file:Suppress("MagicNumber")

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.music_assistant.client.settings.VisualizerStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The moving background of the play screen. It reads [state] in the draw phase only, so a frame does
 * not recompose anything. [artCenter] and [artRadius] place the ring around the artwork.
 */
@Composable
internal fun Visualizer(
    state: VisualizerState,
    style: VisualizerStyle,
    palette: VisualizerPalette,
    artCenter: Offset,
    artRadius: Float,
    modifier: Modifier = Modifier,
) {
    val path = remember { Path() }
    Spacer(
        modifier.drawBehind {
            // Reading the frame number makes this block run again with the next step.
            state.frame
            drawRect(Brush.verticalGradient(listOf(palette.backdropTop, palette.backdropBottom)))
            drawGlow(state, palette, artCenter)
            when (style) {
                VisualizerStyle.RING -> drawRing(state, palette, artCenter, artRadius)
                VisualizerStyle.BARS -> drawBars(state, palette, reach = size.height * 0.62f)
                VisualizerStyle.WAVES -> drawWaves(state, palette, path)
                VisualizerStyle.TUNNEL -> drawTunnel(state, palette, artCenter, artRadius, path)
                VisualizerStyle.STARS -> drawStars(state, palette, artCenter, artRadius)
                VisualizerStyle.KALEIDOSCOPE -> drawKaleidoscope(state, palette, artCenter, artRadius, path)
                VisualizerStyle.MOUNTAINS -> drawMountains(state, palette, path)
                VisualizerStyle.AURORA -> drawAurora(state, palette)
                VisualizerStyle.FIREWORKS -> {
                    drawBars(state, palette, reach = size.height * 0.2f)
                    drawFireworks(state, palette)
                }
                VisualizerStyle.ORBS -> drawOrbs(state, palette)
            }
        },
    )
}

/** Two soft lights that drift, and swell with the bass. */
private fun DrawScope.drawGlow(state: VisualizerState, palette: VisualizerPalette, artCenter: Offset) {
    val artGlow = size.height * (0.62f + 0.22f * state.bass)
    drawCircle(
        Brush.radialGradient(
            listOf(palette.low.copy(alpha = 0.28f + 0.3f * state.bass), palette.low.copy(alpha = 0f)),
            center = artCenter,
            radius = artGlow,
        ),
        radius = artGlow,
        center = artCenter,
    )
    val drift = Offset(
        size.width * (0.78f + 0.12f * sin(state.time * 0.35f)),
        size.height * (0.25f + 0.2f * cos(state.time * 0.27f)),
    )
    val driftGlow = size.height * (0.7f + 0.2f * state.energy)
    drawCircle(
        Brush.radialGradient(
            listOf(palette.glow.copy(alpha = 0.16f + 0.2f * state.energy), palette.glow.copy(alpha = 0f)),
            center = drift,
            radius = driftGlow,
        ),
        radius = driftGlow,
        center = drift,
    )
}

/** Bass at the bottom, treble at the top, the same on both sides. */
private fun DrawScope.drawRing(state: VisualizerState, palette: VisualizerPalette, center: Offset, artRadius: Float) {
    val bands = state.levels.size
    val inner = artRadius * (1.07f + 0.04f * state.bass)
    val reach = artRadius * 0.5f
    val barWidth = (PI * inner / bands * 0.6).toFloat()
    for (band in 0 until bands) {
        val angle = PI * (band + 0.5) / bands
        val across = sin(angle).toFloat()
        val down = cos(angle).toFloat()
        val color = lerp(palette.low, palette.high, band / (bands - 1f))
        val length = barWidth * 0.2f + reach * state.levels[band]
        val peak = inner + barWidth * 1.4f + reach * state.peaks[band]
        for (side in intArrayOf(-1, 1)) {
            val direction = Offset(across * side, down)
            drawLine(
                color,
                start = center + direction * inner,
                end = center + direction * (inner + length),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
            drawCircle(color.copy(alpha = 0.55f), barWidth * 0.28f, center + direction * peak)
        }
    }
}

private fun DrawScope.drawBars(state: VisualizerState, palette: VisualizerPalette, reach: Float) {
    val bands = state.levels.size
    val pitch = size.width / bands
    val barWidth = pitch * 0.68f
    val corner = CornerRadius(barWidth / 3)
    for (band in 0 until bands) {
        val color = lerp(palette.low, palette.high, band / (bands - 1f))
        val height = 3.dp.toPx() + reach * state.levels[band]
        val left = band * pitch + (pitch - barWidth) / 2
        drawRoundRect(
            Brush.verticalGradient(
                listOf(color.copy(alpha = 0.75f), color.copy(alpha = 0.12f)),
                startY = size.height - height,
                endY = size.height,
            ),
            topLeft = Offset(left, size.height - height),
            size = Size(barWidth, height + corner.y),
            cornerRadius = corner,
        )
        drawRoundRect(
            color.copy(alpha = 0.8f),
            topLeft = Offset(left, size.height - 9.dp.toPx() - reach * state.peaks[band]),
            size = Size(barWidth, 3.dp.toPx()),
            cornerRadius = corner,
        )
    }
}

/** Each wave follows its own part of the sound: the slow one the bass, the quick one the treble. */
private fun DrawScope.drawWaves(state: VisualizerState, palette: VisualizerPalette, path: Path) {
    val bandsPerWave = state.levels.size / WAVES
    for (wave in 0 until WAVES) {
        var loudness = 0f
        for (i in 0 until bandsPerWave) loudness += state.levels[wave * bandsPerWave + i]
        loudness /= bandsPerWave
        val color = lerp(palette.low, palette.high, wave / (WAVES - 1f))
        val middle = size.height * (0.62f + 0.07f * wave)
        val swing = size.height * (0.03f + 0.3f * loudness)
        val turns = 1.3f + 0.55f * wave
        val speed = (0.9f + 0.35f * wave) * if (wave % 2 == 0) 1 else -1
        path.rewind()
        for (step in 0..WAVE_STEPS) {
            val part = step / WAVE_STEPS.toFloat()
            val angle = (2 * PI * turns * part).toFloat() + state.time * speed
            // The second sine makes the wave uneven, and the envelope calms its ends.
            val shape = (sin(angle) + 0.45f * sin(angle * 2.3f + state.time)) * (0.45f + 0.55f * sin(PI * part).toFloat())
            val y = middle - swing * shape
            if (step == 0) path.moveTo(0f, y) else path.lineTo(size.width * part, y)
        }
        drawPath(path, color.copy(alpha = 0.85f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        drawPath(
            path,
            Brush.verticalGradient(
                listOf(color.copy(alpha = 0.26f), color.copy(alpha = 0f)),
                startY = middle - swing,
                endY = size.height,
            ),
        )
    }
}

private const val WAVES = 4
private const val WAVE_STEPS = 80

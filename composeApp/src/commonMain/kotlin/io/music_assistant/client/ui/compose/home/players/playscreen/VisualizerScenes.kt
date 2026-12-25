// Shapes, alphas and speeds of the picture are visual design tokens.
@file:Suppress("MagicNumber")

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Each ring keeps the sound of its start, so a beat runs outwards. */
internal fun DrawScope.drawTunnel(
    state: VisualizerState,
    palette: VisualizerPalette,
    center: Offset,
    artRadius: Float,
    path: Path,
) {
    val farthest = hypot(size.width - center.x, size.height / 2)
    val growth = (farthest / artRadius).pow(1f / TUNNEL_RINGS)
    for (ring in TUNNEL_RINGS downTo 0) {
        val age = ring + state.rowPart
        val part = (age / TUNNEL_RINGS).coerceAtMost(1f)
        val row = state.row(ring)
        val radius = artRadius * 1.03f * growth.pow(age)
        val turn = 0.05f * age + 0.12f * state.time
        path.rewind()
        for (step in 0..RING_STEPS) {
            val angle = 2 * PI.toFloat() * step / RING_STEPS
            // Bass at the bottom, treble at the top, the same on both sides.
            val band = (abs(1 - 2f * step / RING_STEPS) * (row.size - 1)).toInt()
            val reach = radius * (1 + 0.32f * row[row.lastIndex - band])
            val point = center + Offset(-sin(angle + turn), -cos(angle + turn)) * reach
            if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        path.close()
        val loud = row.average(0, row.size)
        // A new ring fades in at the artwork, and an old one goes at the edge of the screen.
        val alpha = (0.25f + 1.1f * loud) * (1 - part) * age.coerceAtMost(1f)
        drawPath(
            path,
            lerp(palette.low, palette.high, part).copy(alpha = alpha.coerceIn(0f, 0.95f)),
            style = Stroke((1.5f + 5f * part).dp.toPx()),
        )
    }
}

internal fun DrawScope.drawStars(
    state: VisualizerState,
    palette: VisualizerPalette,
    center: Offset,
    artRadius: Float,
) {
    val farthest = hypot(size.width - center.x, size.height / 2)
    val streak = 0.015f + 0.05f * state.energy + 0.07f * state.beat
    for (star in 0 until STARS) {
        val angle = 2 * PI.toFloat() * noise(star, 1)
        val direction = Offset(cos(angle), sin(angle))
        val way = fraction(noise(star, 2) + state.travel * (0.22f + 0.2f * noise(star, 3)))
        // The square makes a star faster when it comes closer.
        val head = artRadius + farthest * way * way
        val tail = artRadius + farthest * (way - streak).coerceAtLeast(0f).pow(2)
        val white = lerp(palette.low, palette.high, noise(star, 4))
        val color = lerp(white, Color.White, 0.45f)
        val width = (1f + 3.5f * way * noise(star, 5)).dp.toPx()
        drawLine(
            color.copy(alpha = (way * 2.2f).coerceAtMost(0.95f)),
            start = center + direction * tail,
            end = center + direction * head,
            strokeWidth = width,
            cap = StrokeCap.Round,
        )
    }
    // Each beat sends a wave through the stars.
    state.bursts.forEach { burst ->
        val part = burst.age / VisualizerState.BURST_SECONDS
        drawCircle(
            palette.high.copy(alpha = 0.55f * (1 - part).pow(2)),
            radius = artRadius * (1.02f + 2.2f * part),
            center = center,
            style = Stroke((1 + 5 * (1 - part)).dp.toPx()),
        )
    }
    drawCircle(
        color = palette.low.copy(alpha = 0.8f),
        radius = artRadius * 1.02f,
        center = center,
        style = Stroke(2.dp.toPx() * (1 + state.bass)),
    )
}

internal fun DrawScope.drawKaleidoscope(
    state: VisualizerState,
    palette: VisualizerPalette,
    center: Offset,
    artRadius: Float,
    path: Path,
) {
    val bandsPerLayer = state.levels.size / PETAL_LAYERS
    // The longest petals are the bass, behind the others.
    for (layer in 0 until PETAL_LAYERS) {
        val loudness = state.levels.average(layer * bandsPerLayer, (layer + 1) * bandsPerLayer)
        val part = layer / (PETAL_LAYERS - 1f)
        val color = lerp(palette.low, palette.high, part)
        val petals = 6 + 2 * layer
        val inner = artRadius * 0.7f
        val tip = artRadius * (1.55f - 0.25f * part + (1.5f - 0.5f * part) * loudness)
        val width = (PI * artRadius / petals).toFloat() * (0.9f + 0.7f * loudness)
        path.rewind()
        path.moveTo(center.x, center.y - inner)
        path.quadraticTo(center.x + width, center.y - (inner + tip) / 2, center.x, center.y - tip)
        path.quadraticTo(center.x - width, center.y - (inner + tip) / 2, center.x, center.y - inner)
        path.close()
        val fill = Brush.radialGradient(
            listOf(color.copy(alpha = 0.1f), color.copy(alpha = 0.22f + 0.4f * loudness)),
            center = center,
            radius = tip,
        )
        val turn = state.time * (14 + 7 * layer) * if (layer % 2 == 0) 1 else -1
        for (petal in 0 until petals) {
            rotate(turn + 360f * petal / petals, center) {
                drawPath(path, fill, blendMode = BlendMode.Plus)
                drawPath(path, color.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx()))
                drawCircle(color, (2 + 5 * loudness).dp.toPx(), Offset(center.x, center.y - tip * 1.06f))
            }
        }
    }
}

/** The newest sound is at the horizon. A mountain hides the ones behind it. */
internal fun DrawScope.drawMountains(state: VisualizerState, palette: VisualizerPalette, path: Path) {
    val horizon = size.height * 0.42f
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, palette.low.copy(alpha = 0.25f + 0.35f * state.bass), Color.Transparent),
            startY = horizon - size.height * 0.3f,
            endY = horizon + size.height * 0.12f,
        ),
    )
    for (age in 0 until VisualizerState.ROWS) {
        val row = state.row(age)
        val near = (age + state.rowPart) / VisualizerState.ROWS
        val base = horizon + (size.height * 1.12f - horizon) * near.pow(1.7f)
        val height = size.height * (0.1f + 0.24f * near)
        val spread = size.width * (0.55f + 0.75f * near)
        path.rewind()
        for (step in 0..RIDGE_STEPS) {
            // Bass in the middle, treble on both sides.
            val across = 2f * step / RIDGE_STEPS - 1
            val level = row[(abs(across) * (row.size - 1)).toInt()]
            val rough = 0.75f + 0.5f * noise(step, 7)
            val x = size.width / 2 + across * spread
            val y = base - height * level * rough
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val color = lerp(palette.high, palette.low, near)
        // The line first and the body over it would cut the line, so the body goes first.
        path.lineTo(size.width / 2 + spread, size.height * 1.2f)
        path.lineTo(size.width / 2 - spread, size.height * 1.2f)
        path.close()
        val alpha = (near * 8).coerceAtMost(1f)
        drawPath(path, lerp(palette.backdropBottom, color, 0.05f + 0.1f * near).copy(alpha = alpha))
        drawPath(path, color.copy(alpha = alpha * (0.35f + 0.6f * near)), style = Stroke((1 + 2 * near).dp.toPx()))
    }
}

internal fun DrawScope.drawAurora(state: VisualizerState, palette: VisualizerPalette) {
    val strip = size.width / AURORA_STRIPS
    for (curtain in 0 until AURORA_CURTAINS) {
        val color = when (curtain) {
            0 -> palette.glow
            1 -> palette.low
            else -> palette.high
        }
        val tall = size.height * (0.62f - 0.08f * curtain)
        // One light for the whole curtain: up from its lower edge at 0.
        val light = Brush.verticalGradient(
            0f to Color.Transparent,
            0.75f to color.copy(alpha = 0.55f),
            0.96f to lerp(color, Color.White, 0.35f),
            1f to Color.Transparent,
            startY = -tall,
            endY = 0f,
        )
        val edge = size.height * (0.6f + 0.13f * curtain)
        val drift = state.time * (0.22f + 0.1f * curtain) * if (curtain == 1) -1 else 1
        for (i in 0 until AURORA_STRIPS) {
            val part = i / AURORA_STRIPS.toFloat()
            val fold = sin(part * 7 + drift * 3 + curtain * 2) + 0.5f * sin(part * 17 - drift * 4)
            val band = (fraction(part + curtain * 0.33f) * state.levels.size).toInt()
            // The sound goes back and forth over the curtain, so it has no seam.
            val level = state.levels[if (curtain == 1) state.levels.lastIndex - band else band]
            val ray = 0.6f + 0.4f * sin(part * 60 + drift * 9)
            val scale = 0.35f + 0.25f * state.energy + 0.6f * level
            withTransform({
                translate(left = i * strip, top = edge + size.height * 0.07f * fold)
                scale(1f, scale, Offset.Zero)
            }) {
                drawRect(
                    light,
                    topLeft = Offset(0f, -tall),
                    // The wide overlap hides the steps between two strips.
                    size = Size(strip * 3, tall),
                    alpha = ((0.08f + 0.4f * level) * ray).coerceIn(0f, 1f),
                    blendMode = BlendMode.Plus,
                )
            }
        }
    }
}

internal fun DrawScope.drawFireworks(state: VisualizerState, palette: VisualizerPalette) {
    state.bursts.forEach { burst ->
        val part = (burst.age / VisualizerState.BURST_SECONDS).coerceAtMost(1f)
        val from = Offset(
            size.width * (0.08f + 0.84f * noise(burst.number, 11)),
            size.height * (0.12f + 0.4f * noise(burst.number, 12)),
        )
        val color = lerp(palette.low, palette.high, noise(burst.number, 13))
        val reach = size.height * (0.24f + 0.2f * noise(burst.number, 14))
        val flash = (1 - part * 6).coerceAtLeast(0f)
        if (flash > 0) drawCircle(Color.White.copy(alpha = 0.7f * flash), reach * 0.22f * (1.3f - flash), from)
        val alpha = (1 - part).pow(1.4f)
        for (spark in 0 until SPARKS) {
            val angle = 2 * PI.toFloat() * (spark + 0.6f * noise(spark, burst.number)) / SPARKS
            val speed = 0.55f + 0.45f * noise(spark, burst.number + 50)
            val direction = Offset(cos(angle), sin(angle)) * (reach * speed)
            val head = from + sparkAt(direction, part)
            val tail = from + sparkAt(direction, (part - 0.09f).coerceAtLeast(0f))
            drawLine(color.copy(alpha = alpha * 0.8f), tail, head, 2.5.dp.toPx(), StrokeCap.Round)
            drawCircle(lerp(color, Color.White, 0.6f).copy(alpha = alpha), 2.dp.toPx(), head)
        }
    }
}

/** A spark is quick at first, and then it falls. */
private fun DrawScope.sparkAt(direction: Offset, part: Float) =
    direction * (1 - (1 - part).pow(3)) + Offset(0f, size.height * 0.16f * part * part)

internal fun DrawScope.drawOrbs(state: VisualizerState, palette: VisualizerPalette) {
    val bandsPerOrb = state.levels.size / ORBS
    for (orb in 0 until ORBS) {
        val loudness = state.levels.average(orb * bandsPerOrb, (orb + 1) * bandsPerOrb)
        val part = orb / (ORBS - 1f)
        val pace = state.time * (0.18f + 0.2f * noise(orb, 21))
        val center = Offset(
            size.width * (0.5f + 0.48f * sin(pace + 6.3f * noise(orb, 22))),
            size.height * (0.5f + 0.42f * cos(pace * 1.3f + 6.3f * noise(orb, 23))),
        )
        // The bass has the large lights.
        val radius = size.height * (0.13f - 0.06f * part) * (0.7f + 1.9f * loudness)
        val color = lerp(palette.low, palette.high, part)
        drawCircle(
            Brush.radialGradient(
                0f to lerp(color, Color.White, 0.5f * loudness).copy(alpha = 0.35f + 0.6f * loudness),
                0.55f to color.copy(alpha = 0.25f + 0.45f * loudness),
                1f to color.copy(alpha = 0f),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
            blendMode = BlendMode.Plus,
        )
        drawCircle(color.copy(alpha = 0.25f + 0.5f * loudness), radius * 0.62f, center, style = Stroke(1.5.dp.toPx()))
    }
}

/** A number from 0 to 1 that is always the same for [a] and [b], so nothing jumps between two frames. */
private fun noise(a: Int, b: Int): Float {
    var bits = a * 374_761_393 + b * 668_265_263
    bits = (bits xor (bits ushr 13)) * 1_274_126_177
    return ((bits xor (bits ushr 16)) and 0xFFFF) / 65_535f
}

private fun fraction(value: Float) = value - floor(value)

private const val TUNNEL_RINGS = 16
private const val RING_STEPS = 95
private const val STARS = 150
private const val PETAL_LAYERS = 4
private const val RIDGE_STEPS = 72
private const val AURORA_CURTAINS = 3
private const val AURORA_STRIPS = 96
private const val SPARKS = 26
private const val ORBS = 16

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.ui.graphics.Color

/** The colors of the play screen, made from the accent of the artwork. */
internal class VisualizerPalette(accent: Color) {
    val low: Color
    val high: Color
    val glow: Color
    val backdropTop: Color
    val backdropBottom: Color

    init {
        val (hue, saturation) = hueAndSaturation(accent)
        // A gray cover stays gray. A pale color gets stronger, because it has to glow on black.
        val vivid = if (saturation < GRAY) saturation else saturation.coerceAtLeast(VIVID)
        low = Color.hsv(hue, vivid, 1f)
        high = Color.hsv((hue + HUE_SHIFT) % FULL_TURN, vivid * HIGH_SATURATION, 1f)
        glow = Color.hsv((hue + FULL_TURN - HUE_SHIFT) % FULL_TURN, vivid, GLOW_VALUE)
        backdropTop = Color.hsv(hue, vivid * BACKDROP_SATURATION, BACKDROP_TOP_VALUE)
        backdropBottom = Color.hsv(hue, vivid * BACKDROP_SATURATION, BACKDROP_BOTTOM_VALUE)
    }

    private fun hueAndSaturation(color: Color): Pair<Float, Float> {
        val max = maxOf(color.red, color.green, color.blue)
        val spread = max - minOf(color.red, color.green, color.blue)
        if (max == 0f || spread == 0f) return 0f to 0f
        val sector = when (max) {
            color.red -> (color.green - color.blue) / spread
            color.green -> (color.blue - color.red) / spread + 2
            else -> (color.red - color.green) / spread + 4
        }
        return (sector * SECTOR + FULL_TURN) % FULL_TURN to spread / max
    }

    private companion object {
        const val FULL_TURN = 360f
        const val SECTOR = 60f
        const val HUE_SHIFT = 55f
        const val GRAY = 0.12f
        const val VIVID = 0.6f
        const val HIGH_SATURATION = 0.85f
        const val GLOW_VALUE = 0.85f
        const val BACKDROP_SATURATION = 0.8f
        const val BACKDROP_TOP_VALUE = 0.2f
        const val BACKDROP_BOTTOM_VALUE = 0.05f
    }
}

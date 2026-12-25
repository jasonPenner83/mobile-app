package io.music_assistant.client.settings

/**
 * The picture that moves to the music on the play screen of the car and the TV. A style that is
 * [aroundArtwork] starts at the artwork, which is then round and in the middle of the height.
 */
enum class VisualizerStyle(val aroundArtwork: Boolean = false) {
    /** Bars around the artwork. */
    RING(aroundArtwork = true),

    /** A spectrum along the bottom of the screen. */
    BARS,

    /** Slow waves across the screen. */
    WAVES,

    /** Rings in the shape of the sound that fly out of the artwork. */
    TUNNEL(aroundArtwork = true),

    /** A flight through stars, faster with the music. */
    STARS(aroundArtwork = true),

    /** Turning petals around the artwork. */
    KALEIDOSCOPE(aroundArtwork = true),

    /** The sound as mountains that come closer. */
    MOUNTAINS,

    /** Curtains of northern light. */
    AURORA,

    /** A rocket for each beat. */
    FIREWORKS,

    /** Drifting lights that swell with their part of the sound. */
    ORBS,
    ;

    fun next(): VisualizerStyle = entries[(ordinal + 1) % entries.size]
}

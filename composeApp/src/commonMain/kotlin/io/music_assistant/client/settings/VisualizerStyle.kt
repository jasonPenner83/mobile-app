package io.music_assistant.client.settings

/** The picture that moves to the music on the play screen of the car. */
enum class VisualizerStyle {
    /** Bars around the round artwork. */
    RING,

    /** A spectrum along the bottom of the screen. */
    BARS,

    /** Slow waves across the screen. */
    WAVES,
    ;

    fun next(): VisualizerStyle = entries[(ordinal + 1) % entries.size]
}

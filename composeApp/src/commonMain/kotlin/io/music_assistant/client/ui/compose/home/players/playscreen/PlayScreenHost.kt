package io.music_assistant.client.ui.compose.home.players.playscreen

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Turns the [PlayScreen] on. Only a build for the car screen binds it in Koin, so the normal app has no
 * play screen and no audio tap. [onCarDisplay] is true while the app is on the car display; on the
 * phone the app keeps its own player. On a TV ([onTv]) a remote replaces the touch, and [serverSpectrum]
 * gives the sound of the other players.
 */
class PlayScreenHost(
    val spectrum: SpectrumSource,
    val onTv: Boolean = false,
    val serverSpectrum: ServerSpectrum? = null,
) {
    private val _onCarDisplay = MutableStateFlow(false)
    val onCarDisplay: StateFlow<Boolean> = _onCarDisplay.asStateFlow()

    fun setOnCarDisplay(onCarDisplay: Boolean) {
        _onCarDisplay.value = onCarDisplay
    }
}

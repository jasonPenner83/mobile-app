package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.items.LongFormSeekDefaults
import io.music_assistant.client.ui.compose.common.action.PlayerAction
import io.music_assistant.client.ui.compose.home.players.mainTransport
import io.music_assistant.client.ui.compose.home.players.transportState
import kotlinx.coroutines.delay

/**
 * The [PlayScreen] under a TV remote. The buttons hide while music plays and nobody presses a key, and
 * the first press only brings them back. The focus starts on [mainButton] and stays in the play screen.
 * Compose uses the Back key to leave a group of buttons, so the play screen has to take that key itself.
 */
@Stable
internal class RemoteControl {
    var buttonsShown by mutableStateOf(true)
        private set
    val mainButton = FocusRequester()

    /** Holds the focus while the main button cannot, so the keys still arrive. */
    private val screen = FocusRequester()
    var presses by mutableIntStateOf(0)
        private set
    private var hasFocus by mutableStateOf(false)
    private var screenFocused = false

    /** The key that is down and must not reach a button. */
    private var taken: Key? = null

    fun modifier(actionFor: (Key) -> (() -> Unit)?): Modifier = Modifier
        .onPreviewKeyEvent { onKey(it, actionFor) }
        .onFocusChanged {
            hasFocus = it.hasFocus
            screenFocused = it.isFocused
        }
        .focusRequester(screen)
        .focusProperties { onExit = { cancelFocusChange() } }
        .focusable()
        .focusGroup()

    @Composable
    fun Effects(playing: Boolean, picking: Boolean) {
        LaunchedEffect(playing, presses) {
            buttonsShown = true
            if (playing) {
                delay(HIDE_AFTER_MS)
                buttonsShown = false
            }
        }
        // The list of visualizers replaces the main button, and gives the focus back when it closes.
        LaunchedEffect(hasFocus, picking) {
            if (!hasFocus || !picking) {
                // The buttons must be on the screen before one can take the focus.
                withFrameNanos { }
                focusButton()
            }
        }
    }

    private fun focusButton() {
        if (!mainButton.requestFocus()) screen.requestFocus()
    }

    private fun onKey(event: KeyEvent, actionFor: (Key) -> (() -> Unit)?): Boolean {
        val key = event.key
        if (event.type == KeyEventType.KeyUp) {
            return (key == taken).also { if (it) taken = null }
        }
        if (event.type != KeyEventType.KeyDown) return false
        // A held key repeats its down event.
        if (key == taken) return true
        val action = actionFor(key)
        if (action == null && key !in NAVIGATION_KEYS) return false
        presses++
        val take = action != null || !buttonsShown || screenFocused
        if (take) taken = key
        action?.invoke() ?: run { if (screenFocused) focusButton() }
        return take
    }

    private companion object {
        const val HIDE_AFTER_MS = 6_000L
        val NAVIGATION_KEYS = setOf(
            Key.DirectionUp,
            Key.DirectionDown,
            Key.DirectionLeft,
            Key.DirectionRight,
            Key.DirectionCenter,
            Key.Enter,
            Key.NumPadEnter,
        )
    }
}

/** What a media key of the remote does to [player]. Null leaves the key to the system. */
internal fun mediaKeyAction(
    key: Key,
    player: PlayerData,
    chapterProgressEnabled: Boolean,
    playerAction: (PlayerData, PlayerAction) -> Unit,
): (() -> Unit)? {
    val transport = player.transportState(chapterProgressEnabled)
    val main = player.mainTransport()
    val playing = player.player.isPlaying
    val action = when (key) {
        Key.MediaPlayPause -> main.action.takeIf { main.enabled }
        Key.MediaPlay -> main.action.takeIf { main.enabled && !playing }
        Key.MediaPause -> main.action.takeIf { main.enabled && playing }
        Key.MediaNext -> PlayerAction.Next.takeIf { transport.playerEnabled && transport.skipForwardEnabled }
        Key.MediaPrevious -> PlayerAction.Previous.takeIf { transport.playerEnabled && transport.skipBackEnabled }
        Key.MediaRewind -> PlayerAction.SeekBy(-LongFormSeekDefaults.BACK_SECONDS).takeIf { player.canSeekContent }
        Key.MediaFastForward -> PlayerAction.SeekBy(LongFormSeekDefaults.FORWARD_SECONDS)
            .takeIf { player.canSeekContent }
        else -> return null
    }
    return { action?.let { playerAction(player, it) } }
}

/** Makes the focused item easy to see from the couch, in every screen of the TV build. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProvideRemoteFocus(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val alpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.4f, hoveredAlpha = 0.08f, pressedAlpha = 0.5f)
    // The TV is always dark. The color of the content is black in the play screen.
    val configuration = RippleConfiguration(color = Color.White, rippleAlpha = alpha)
    CompositionLocalProvider(LocalRippleConfiguration provides configuration, content = content)
}

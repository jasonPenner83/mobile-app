package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay

/**
 * Calls [onIdle] when nobody touched the screen or typed for [IDLE_MS] while [enabled]. The modifier
 * goes on the container of the screen; it only watches, so every touch still reaches its target.
 */
@Composable
internal fun openWhenIdle(enabled: Boolean, onIdle: () -> Unit): Modifier {
    var inputs by remember { mutableIntStateOf(0) }
    val currentOnIdle by rememberUpdatedState(onIdle)
    LaunchedEffect(enabled, inputs) {
        if (enabled) {
            delay(IDLE_MS)
            currentOnIdle()
        }
    }
    if (!enabled) return Modifier
    return Modifier
        .onPreviewKeyEvent {
            inputs++
            false
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    inputs++
                }
            }
        }
}

internal const val IDLE_MS = 15_000L

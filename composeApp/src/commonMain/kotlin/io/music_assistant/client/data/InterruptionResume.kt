package io.music_assistant.client.data

import io.music_assistant.client.ui.compose.common.action.PlayerAction
import kotlin.math.max

/** Where an interruption paused the local player: the queue item and its position in seconds. */
internal data class InterruptedPosition(val queueItemId: String, val seconds: Double)

/** How far a resume of spoken content (a podcast episode, an audiobook) goes back, in seconds. */
internal const val SPOKEN_RESUME_REWIND_SECONDS = 3.0

/**
 * The command that ends an interruption. A Play on the item that was interrupted becomes a seek
 * to [at], so playback goes on from there whatever resume point the server kept. Anything else
 * (another item, a skip, a live stream that cannot seek) stays as it is.
 */
internal fun resumeAction(
    action: PlayerAction,
    at: InterruptedPosition,
    currentItemId: String?,
    canSeek: Boolean,
    spoken: Boolean,
): PlayerAction {
    if (action != PlayerAction.Play || !canSeek || currentItemId != at.queueItemId) return action
    val rewind = if (spoken) SPOKEN_RESUME_REWIND_SECONDS else 0.0
    return PlayerAction.SeekTo(max(0.0, at.seconds - rewind).toLong())
}

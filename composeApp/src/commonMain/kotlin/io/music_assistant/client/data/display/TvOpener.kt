package io.music_assistant.client.data.display

import kotlinx.coroutines.flow.StateFlow

/** Brings the app to the front of the TV and away from it. */
interface TvOpener {
    /** Whether the TV lets the app open by itself, which only a user can allow. */
    val canOpen: StateFlow<Boolean>
    fun askToOpen()

    /** Goes back to what was on the TV before. The connection stays, so the server can open the app again. */
    fun leave()
}

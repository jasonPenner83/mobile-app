package io.music_assistant.client.data.display

import kotlinx.coroutines.flow.StateFlow

/** Whether the TV lets the app come to the front by itself, which is a permission that only a user can give. */
interface TvOpener {
    val canOpen: StateFlow<Boolean>
    fun askToOpen()
}

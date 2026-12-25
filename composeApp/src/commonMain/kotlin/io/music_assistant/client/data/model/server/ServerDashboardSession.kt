package io.music_assistant.client.data.model.server

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A dashboard that the server shows on a display. [playerId] is set for [NOW_PLAYING]. */
@Serializable
data class ServerDashboardSession(
    @SerialName("dashboard_id") val dashboardId: String,
    @SerialName("dashboard") val dashboard: String,
    @SerialName("player_id") val playerId: String? = null,
) {
    companion object {
        const val NOW_PLAYING = "now_playing"
    }
}

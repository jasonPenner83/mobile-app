package io.music_assistant.client.data.model.server.events

import io.music_assistant.client.data.model.server.EventType
import io.music_assistant.client.data.model.server.ServerDashboardSession
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The display [objectId] must show [data]. The server sends it to every client. */
@Serializable
data class DashboardShowEvent(
    @SerialName("event") override val event: EventType,
    @SerialName("object_id") override val objectId: String? = null,
    @SerialName("data") override val data: ServerDashboardSession,
) : Event<ServerDashboardSession>

/** The display [objectId] must stop showing its dashboard. */
@Serializable
data class DashboardHideEvent(
    @SerialName("event") override val event: EventType,
    @SerialName("object_id") override val objectId: String? = null,
) : Event<Unit> {
    override val data: Unit? get() = null
}

package io.music_assistant.client.data.display

import co.touchlab.kermit.Logger
import io.music_assistant.client.api.Request
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.byId
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.model.server.SERVER_2_11_SCHEMA
import io.music_assistant.client.data.model.server.ServerDashboardSession
import io.music_assistant.client.data.model.server.events.DashboardHideEvent
import io.music_assistant.client.data.model.server.events.DashboardShowEvent
import io.music_assistant.client.data.model.server.events.Event
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.utils.HasConnectionData
import io.music_assistant.client.utils.SessionOrigin
import io.music_assistant.client.utils.SessionState
import io.music_assistant.client.utils.origin
import io.music_assistant.client.utils.originChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the TV shows: [player], and whether its sound comes from this device. */
data class TvPicture(val player: PlayerData, val heardHere: Boolean)

/**
 * Makes this device a display and a speaker of the server. The server lists the display under
 * "Show dashboard" of each player, and the built-in player as a normal player. The picture is the music
 * that plays on this device, else the player that a user sent here.
 */
class TvDisplay(
    /** Stays the same for this install. */
    private val id: String,
    private val apiClient: ServiceClient,
    settings: SettingsRepository,
    players: Flow<List<PlayerData>>,
    private val localPlayer: Flow<PlayerData?>,
    grantedScopes: Flow<GrantedScopes>,
    private val listing: Listing,
    scope: CoroutineScope,
) {
    private val log = Logger.withTag("TvDisplay")

    /** Remembers where the player is listed, so a user can hide it again and it stays hidden. */
    interface Listing {
        fun isDone(key: String): Boolean
        fun setDone(key: String)
    }

    enum class Command { SHOW, HIDE }

    private val _commands = Channel<Command>(Channel.BUFFERED)

    /** For one collector, which brings the app to the front and sends it back. */
    val commands: Flow<Command> = _commands.receiveAsFlow()

    /** The name in the lists of the server. */
    val name: StateFlow<String> = settings.sendspinPlayerSettings.map { it.name }
        .stateIn(scope, SharingStarted.Eagerly, settings.sendspinPlayerSettings.value.name)

    private val sentPlayerId = MutableStateFlow<String?>(null)

    val picture: StateFlow<TvPicture?> = combine(players, localPlayer, sentPlayerId, ::pictureOf)
        .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            combine(apiClient.isReadyForCommands, name, ::Pair).collectLatest { (ready, name) ->
                if (ready && supportsDashboards()) register(name)
            }
        }
        scope.launch { apiClient.events.collect(::onEvent) }
        // A player id is unique on its server only.
        scope.launch { apiClient.sessionState.originChanges().collect { sentPlayerId.value = null } }
        scope.launch { bringUpWithMusic() }
        scope.launch {
            combine(
                apiClient.sessionState.map { it.origin() },
                grantedScopes,
                localPlayer.map { it?.playerId }.distinctUntilChanged(),
            ) { origin, scopes, playerId ->
                playerId?.takeIf { origin != null && scopes.canConfigurePlayers }?.let { origin to it }
            }.distinctUntilChanged().collectLatest { target ->
                target?.let { (origin, playerId) -> origin?.let { listPlayer(it, playerId) } }
            }
        }
        // Nobody opens the app to retry, for example after a restart of the server.
        scope.launch {
            apiClient.sessionState.collectLatest { state ->
                while (state is SessionState.Disconnected.Error) {
                    delay(RECONNECT_MS)
                    apiClient.requestCommandRecovery()
                }
            }
        }
    }

    private fun supportsDashboards(): Boolean {
        val schema = (apiClient.sessionState.value as? HasConnectionData)?.serverInfo?.schemaVersion
        return schema != null && schema >= SERVER_2_11_SCHEMA
    }

    /** The server refuses the id while it still holds the last connection of this device. */
    private suspend fun register(name: String) = sendUntilTaken(Request.Dashboard.register(id, name))

    private suspend fun sendUntilTaken(request: Request): Boolean {
        repeat(ATTEMPTS) {
            val answer = apiClient.sendRequest(request).getOrNull()
            if (answer?.isError == false) return true
            log.w { "The server did not take ${request.command}" }
            delay(RETRY_MS)
        }
        return false
    }

    private fun onEvent(event: Event<out Any>) {
        when (event) {
            is DashboardShowEvent -> if (event.objectId == id && event.data.dashboard == ServerDashboardSession.NOW_PLAYING) {
                sentPlayerId.value = event.data.playerId
                _commands.trySend(Command.SHOW)
            }

            is DashboardHideEvent -> if (event.objectId == id) {
                sentPlayerId.value = null
                _commands.trySend(Command.HIDE)
            }
        }
    }

    /** Between two tracks a player can stop for a moment, which must not take the TV from another app. */
    private suspend fun bringUpWithMusic() {
        var shown = false
        localPlayer.map { it?.player?.isPlaying == true }.distinctUntilChanged().collectLatest { playing ->
            if (!playing) {
                delay(TRACK_GAP_MS)
                shown = false
            } else if (!shown) {
                shown = true
                _commands.trySend(Command.SHOW)
            }
        }
    }

    /** The server hides the player of an app by default. A TV is there for everyone. */
    private suspend fun listPlayer(origin: SessionOrigin, playerId: String) {
        val key = "${origin.serverId}/$playerId"
        if (listing.isDone(key)) return
        // The server knows the player only after its audio link is up.
        delay(LINK_MS)
        if (sendUntilTaken(Request.Player.listForEveryone(playerId))) listing.setDone(key)
    }

    private companion object {
        const val RETRY_MS = 10_000L
        const val ATTEMPTS = 30
        const val LINK_MS = 5_000L
        const val RECONNECT_MS = 30_000L
        const val TRACK_GAP_MS = 10_000L
    }
}

internal fun pictureOf(players: List<PlayerData>, local: PlayerData?, sentPlayerId: String?): TvPicture? {
    // A member of a group plays the music of its leader.
    fun leading(player: PlayerData) = player.player.leaderId?.let(players::byId) ?: player
    val sent = sentPlayerId?.let(players::byId)?.let(::leading)
    val here = local?.takeIf { it.player.currentMedia != null || it.player.leaderId != null }
    return when {
        here?.player?.isPlaying == true -> TvPicture(leading(here), heardHere = true)
        sent != null -> TvPicture(sent, heardHere = sent.isLocal)
        // Paused music stays on the screen.
        here != null -> TvPicture(leading(here), heardHere = true)
        else -> null
    }?.takeIf { it.player.player.currentMedia != null }
}

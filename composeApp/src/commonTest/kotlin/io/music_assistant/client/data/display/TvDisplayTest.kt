package io.music_assistant.client.data.display

import com.russhwolf.settings.MapSettings
import io.music_assistant.client.api.APICommands
import io.music_assistant.client.api.Answer
import io.music_assistant.client.api.ConnectionInfo
import io.music_assistant.client.api.Request
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.PlayerDataFixtures
import io.music_assistant.client.data.model.client.PlayerMedia
import io.music_assistant.client.data.model.server.EventType
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.model.server.SERVER_2_11_SCHEMA
import io.music_assistant.client.data.model.server.Scope
import io.music_assistant.client.data.model.server.ServerDashboardSession
import io.music_assistant.client.data.model.server.ServerInfo
import io.music_assistant.client.data.model.server.StubServiceClient
import io.music_assistant.client.data.model.server.User
import io.music_assistant.client.data.model.server.events.DashboardHideEvent
import io.music_assistant.client.data.model.server.events.DashboardShowEvent
import io.music_assistant.client.data.model.server.events.Event
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.utils.ConnectionData
import io.music_assistant.client.utils.SessionState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TvDisplayTest {
    private val client = FakeClient()
    private val settings = SettingsRepository(MapSettings(), MapSettings())
    private val local = MutableStateFlow<PlayerData?>(player(TV, media = null, playing = false).copy(isLocal = true))
    private val kitchen = player(KITCHEN, media = "Kitchen song", playing = true)
    private val players = MutableStateFlow(listOf(kitchen))
    private val listed = mutableSetOf<String>()
    private val commands = mutableListOf<TvDisplay.Command>()

    @Test
    fun registersUntilTheServerTakesIt() = runTest {
        client.refused += APICommands.DASHBOARD_REGISTER
        display()
        assertEquals(1, client.count(APICommands.DASHBOARD_REGISTER))
        client.refused.clear()
        advanceTimeBy(60_000)
        assertEquals(2, client.count(APICommands.DASHBOARD_REGISTER))

        client.ready.value = false
        runCurrent()
        client.ready.value = true
        runCurrent()
        assertEquals(3, client.count(APICommands.DASHBOARD_REGISTER), "The registration ends with the connection")
    }

    @Test
    fun anOlderServerHasNoDisplays() = runTest {
        client.sessionState.value = session(SERVER_2_11_SCHEMA - 1)
        display()
        assertEquals(0, client.count(APICommands.DASHBOARD_REGISTER))
    }

    @Test
    fun aNewNameReachesTheServer() = runTest {
        display()
        settings.setSendspinPlayerSettings(settings.sendspinPlayerSettings.value.copy(name = "Den"))
        runCurrent()
        assertEquals(JsonPrimitive("Den"), client.sent.last().args?.get("name"))
    }

    @Test
    fun showsThePlayerThatAUserSendsHere() = runTest {
        val display = display()
        assertNull(display.picture.value, "Music in the kitchen is not for the TV")

        client.show("another_display", KITCHEN)
        runCurrent()
        assertNull(display.picture.value)

        client.show(ID, KITCHEN)
        runCurrent()
        assertEquals(TvPicture(kitchen, heardHere = false), display.picture.value)

        client.events.emit(DashboardHideEvent(EventType.DASHBOARD_HIDE, ID))
        runCurrent()
        assertNull(display.picture.value)
        assertEquals(listOf(TvDisplay.Command.SHOW, TvDisplay.Command.HIDE), commands)
    }

    @Test
    fun comesUpWithMusicAndNotBetweenTwoTracks() = runTest {
        val display = display()
        fun play(playing: Boolean) {
            local.value = player(TV, media = "TV song", playing = playing).copy(isLocal = true)
        }
        play(true)
        runCurrent()
        assertEquals(true, display.picture.value?.heardHere)
        play(false)
        advanceTimeBy(5_000)
        play(true)
        runCurrent()
        assertEquals(1, commands.size)

        play(false)
        advanceTimeBy(15_000)
        assertEquals("TV song", display.picture.value?.player?.player?.currentMedia?.title, "Paused music stays")
        play(true)
        runCurrent()
        assertEquals(2, commands.size)
    }

    @Test
    fun theOwnMusicGoesBeforeAnotherPlayerAndAGroupShowsItsLeader() {
        val own = player(TV, media = "TV song", playing = true).copy(isLocal = true)
        assertEquals(TvPicture(own, true), pictureOf(listOf(kitchen), own, KITCHEN))

        val paused = own.copy(player = own.player.copy(isPlaying = false))
        assertEquals(TvPicture(kitchen, false), pictureOf(listOf(kitchen), paused, KITCHEN))

        val member = own.copy(player = own.player.copy(syncedTo = KITCHEN))
        assertEquals(TvPicture(kitchen, true), pictureOf(listOf(kitchen), member, null))
    }

    @Test
    fun listsThePlayerOnce() = runTest {
        display()
        advanceTimeBy(60_000)
        assertEquals(1, client.count(APICommands.CONFIG_PLAYERS_SAVE))
        val values = client.sent.last().args?.get("values")?.jsonObject
        assertEquals(JsonPrimitive(false), values?.get("hide_in_ui"))

        // A user hides it, and the TV starts again.
        display()
        advanceTimeBy(60_000)
        assertEquals(1, client.count(APICommands.CONFIG_PLAYERS_SAVE))
    }

    @Test
    fun triesALostServerAgain() = runTest {
        display()
        client.sessionState.value = SessionState.Disconnected.Error(null)
        advanceTimeBy(65_000)
        assertEquals(2, client.recoveries)
    }

    private fun TestScope.display(): TvDisplay {
        val display = TvDisplay(
            id = ID,
            apiClient = client,
            settings = settings,
            players = players,
            localPlayer = local,
            grantedScopes = MutableStateFlow(GrantedScopes(setOf(Scope.CONFIG_PLAYERS_WRITE))),
            listing = object : TvDisplay.Listing {
                override fun isDone(key: String) = key in listed
                override fun setDone(key: String) {
                    listed += key
                }
            },
            scope = backgroundScope,
        )
        backgroundScope.launch { display.commands.collect { commands += it } }
        runCurrent()
        return display
    }

    private class FakeClient : StubServiceClient() {
        override val sessionState = MutableStateFlow(session(SERVER_2_11_SCHEMA))
        override val isReadyForCommands get() = ready
        override val events = MutableSharedFlow<Event<out Any>>()
        val ready = MutableStateFlow(true)
        val sent = mutableListOf<Request>()
        val refused = mutableSetOf<String>()
        var recoveries = 0

        fun count(command: String) = sent.count { it.command == command }

        suspend fun show(displayId: String, playerId: String) = events.emit(
            DashboardShowEvent(
                event = EventType.DASHBOARD_SHOW,
                objectId = displayId,
                data = ServerDashboardSession(displayId, ServerDashboardSession.NOW_PLAYING, playerId),
            ),
        )

        override suspend fun sendRequest(request: Request): Result<Answer> {
            sent += request
            // The server answers a refused command with an error, and the transport still succeeds.
            return Result.success(
                Answer(buildJsonObject { if (request.command in refused) put("error_code", JsonPrimitive(1)) }),
            )
        }

        override fun requestCommandRecovery() {
            recoveries++
        }
    }

    private companion object {
        const val ID = "tv_1"
        const val TV = "tv"
        const val KITCHEN = "kitchen"

        fun session(schema: Int): SessionState = SessionState.Connected.Direct(
            ConnectionInfo("ma.local", 8095, false),
            ConnectionData(
                serverInfo = ServerInfo(serverId = "server", serverVersion = "2.11.2", schemaVersion = schema),
                user = User(userId = "u1"),
            ),
        )

        fun player(id: String, media: String?, playing: Boolean): PlayerData = PlayerDataFixtures.playerData(id).let {
            val content = media?.let { title ->
                PlayerMedia(
                    title = title,
                    artist = null,
                    album = null,
                    imageUrl = null,
                    duration = 200.0,
                    queueId = id,
                    queueItemId = null,
                    mediaType = null,
                    uri = null,
                )
            }
            val player = PlayerDataFixtures.player(id = id, name = id, currentMedia = content)
            it.copy(player = player.copy(isPlaying = playing))
        }
    }
}

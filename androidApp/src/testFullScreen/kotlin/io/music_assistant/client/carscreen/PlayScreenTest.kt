package io.music_assistant.client.carscreen

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.core.view.drawToBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.model.server.PlayerState
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.settings.VisualizerStyle
import io.music_assistant.client.support.FakeServiceClient
import io.music_assistant.client.support.ServerMediaItemFixtures
import io.music_assistant.client.support.ServerPlayerFixtures
import io.music_assistant.client.support.get
import io.music_assistant.client.support.rules.createTestRuleChain
import io.music_assistant.client.ui.compose.home.players.FullPlayerSemantics
import io.music_assistant.client.ui.compose.home.players.QueuePlayerSemantics
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenSemantics
import io.music_assistant.client.ui.compose.home.players.playscreen.SpectrumSource
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.action_pause
import musicassistantclient.composeapp.generated.resources.cd_change_visualizer
import musicassistantclient.composeapp.generated.resources.cd_choose_visualizer
import musicassistantclient.composeapp.generated.resources.cd_close
import musicassistantclient.composeapp.generated.resources.nav_search
import musicassistantclient.composeapp.generated.resources.queue_label
import musicassistantclient.composeapp.generated.resources.visualizer_mix
import musicassistantclient.composeapp.generated.resources.visualizer_orbs
import musicassistantclient.composeapp.generated.resources.visualizer_ring
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent.inject
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

/** The play screen over the real app, with a fake server. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = CAR_SCREEN)
class PlayScreenTest {
    private val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = createTestRuleChain()
        .around(HostActivityRule())
        .around(composeTestRule)

    private val serviceClient: FakeServiceClient by inject(ServiceClient::class.java)
    private val settings: SettingsRepository by inject(SettingsRepository::class.java)
    private val host = PlayScreenHost(
        object : SpectrumSource {
            override fun read(bands: FloatArray) = false
        },
    )
    private val player = ServerPlayerFixtures.player()
    private val track = ServerMediaItemFixtures.track(name = "Onion Song")

    @Before
    fun startPlaying() {
        loadKoinModules(module { single { host } })
        serviceClient.addItems(track)
        serviceClient.addPlayers(player)
        launchLoggedInCarApp(composeTestRule, serviceClient)
        composeTestRule.waitForIdle()
    }

    @Test
    fun `opens by itself on the car screen while music plays and nobody touches the screen`() {
        host.setOnCarDisplay(true)
        idle()
        assertPlayScreen(shown = false)

        play()
        assertPlayScreen(shown = false)
        idle()
        assertPlayScreen(shown = true)

        composeTestRule.onNode(hasContentDescription(Res.string.action_pause.get()) and inPlayScreen()).performClick()
        composeTestRule.waitUntil("the server pauses") {
            serviceClient.getState(player.playerId).let { it != null && it != PlayerState.PLAYING }
        }
    }

    @Test
    fun `stays away on the phone`() {
        play()
        idle()
        assertPlayScreen(shown = false)
    }

    @Test
    fun `the queue button leads to the full player and back, and close to the app`() {
        openPlayScreen()

        composeTestRule.onNode(hasContentDescription(Res.string.queue_label.get()) and inPlayScreen()).performClick()
        assertPlayScreen(shown = false)
        composeTestRule.onNodeWithContentDescription("Collapse").performClick()
        assertPlayScreen(shown = true)

        composeTestRule.onNode(hasContentDescription(Res.string.cd_close.get()) and inPlayScreen()).performClick()
        assertPlayScreen(shown = false)
        composeTestRule.onNodeWithContentDescription("Collapse").assertDoesNotExist()
    }

    @Test
    fun `the queue has a small player that leads back to the play screen`() {
        val next = ServerMediaItemFixtures.track(name = "Leek Lullaby")
        openPlayScreen()
        serviceClient.enqueueOnServer(player, next)

        composeTestRule.onNode(hasContentDescription(Res.string.queue_label.get()) and inPlayScreen()).performClick()
        composeTestRule.waitUntil("the queue shows the next track") {
            composeTestRule.onAllNodes(hasLabel(next.name)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag(FullPlayerSemantics.ARTWORK_TAG).assertDoesNotExist()

        // The middle of the bar is the Pause button.
        composeTestRule.onNodeWithTag(QueuePlayerSemantics.TAG).performTouchInput { click(percentOffset(0.1f, 0.5f)) }
        assertPlayScreen(shown = true)
    }

    @Test
    fun `the car screen has a side bar of icons`() {
        val search = Res.string.nav_search.get()
        composeTestRule.onNodeWithText(search).assertExists()

        host.setOnCarDisplay(true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(search).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(search).performClick()
        composeTestRule.onNodeWithContentDescription(search).assertIsSelected()
    }

    @Test
    fun `a tap on the artwork shows the next visualizer`() {
        openPlayScreen()
        assertEquals(VisualizerStyle.RING, settings.visualizerStyle.value)
        composeTestRule.onNode(hasClickLabel(Res.string.cd_change_visualizer.get()) and inPlayScreen()).performClick()
        composeTestRule.waitForIdle()
        assertEquals(VisualizerStyle.BARS, settings.visualizerStyle.value)
    }

    @Test
    fun `the list of visualizers fits on the car screen and closes by itself`() {
        openPlayScreen()
        composeTestRule.onNode(hasContentDescription(Res.string.cd_choose_visualizer.get()) and inPlayScreen())
            .performClick()
        val names = listOf(
            Res.string.visualizer_ring,
            Res.string.visualizer_orbs,
            Res.string.visualizer_mix,
        )
        names.forEach { composeTestRule.onNodeWithText(it.get()).assertIsDisplayed() }
        screenshot("car-picker")

        composeTestRule.onNodeWithText(Res.string.visualizer_orbs.get()).performClick()
        composeTestRule.waitForIdle()
        assertEquals(VisualizerStyle.ORBS, settings.visualizerStyle.value)
        idle()
        composeTestRule.onNodeWithText(Res.string.visualizer_orbs.get()).assertDoesNotExist()
        composeTestRule.onNode(hasContentDescription(Res.string.action_pause.get()) and inPlayScreen())
            .assertIsDisplayed()
    }

    @Test
    fun `the mix gives each song another visualizer`() {
        openPlayScreen()
        composeTestRule.onNode(hasContentDescription(Res.string.cd_choose_visualizer.get()) and inPlayScreen())
            .performClick()
        composeTestRule.onNodeWithText(Res.string.visualizer_mix.get()).performClick()
        composeTestRule.waitUntil("the screen knows about the mix") {
            composeTestRule.onAllNodes(hasText(Res.string.visualizer_mix.get()) and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(VisualizerStyle.RING, settings.visualizerStyle.value, "This song keeps its visualizer")

        val next = ServerMediaItemFixtures.track(name = "Leek Lullaby")
        serviceClient.addItems(next)
        serviceClient.playOnServer(player, next)
        composeTestRule.waitUntil("the next song has another visualizer") {
            // The screen gets the song only while the main thread runs, and the setting does not wait for it.
            composeTestRule.waitForIdle()
            settings.visualizerStyle.value != VisualizerStyle.RING
        }
    }

    @Test
    fun `draws each visualizer on the car screen`() {
        openPlayScreen()
        VisualizerStyle.entries.forEach {
            settings.setVisualizerStyle(it)
            composeTestRule.mainClock.advanceTimeBy(DRAW_MS)
            assertPlayScreen(shown = true)
            screenshot("car-$it")
        }
    }

    /** Writes a picture for a person to look at, if the run names a folder. */
    private fun screenshot(name: String) {
        val folder = System.getenv("CAR_SCREENSHOTS") ?: return
        composeTestRule.runOnUiThread {
            val bitmap = composeTestRule.activity.window.decorView.drawToBitmap()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("is clickable with the label '$label'") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    private fun openPlayScreen() {
        host.setOnCarDisplay(true)
        play()
        idle()
        assertPlayScreen(shown = true)
    }

    private fun play() {
        serviceClient.playOnServer(player, track)
        composeTestRule.waitUntil("the app shows that the track plays") {
            composeTestRule.onAllNodes(hasLabel(Res.string.action_pause.get())).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun idle() {
        composeTestRule.mainClock.advanceTimeBy(IDLE_AND_A_BIT_MS)
        composeTestRule.waitForIdle()
    }

    private fun inPlayScreen() = hasAnyAncestor(
        hasTestTag(PlayScreenSemantics.TAG),
    )

    private fun assertPlayScreen(shown: Boolean) {
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag(PlayScreenSemantics.TAG).fetchSemanticsNodes().let {
            assertEquals(if (shown) 1 else 0, it.size)
        }
    }

    private companion object {
        const val DRAW_MS = 4_000L
        const val IDLE_AND_A_BIT_MS = 16_000L
    }
}

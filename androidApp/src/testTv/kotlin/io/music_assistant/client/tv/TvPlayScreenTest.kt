package io.music_assistant.client.tv

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.model.server.PlayerState
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.settings.VisualizerStyle
import io.music_assistant.client.support.FakeServiceClient
import io.music_assistant.client.support.ServerMediaItemFixtures
import io.music_assistant.client.support.ServerPlayerFixtures
import io.music_assistant.client.support.get
import io.music_assistant.client.support.launchApp
import io.music_assistant.client.support.rules.createTestRuleChain
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenSemantics
import io.music_assistant.client.ui.compose.home.players.playscreen.SpectrumSource
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.action_pause
import musicassistantclient.composeapp.generated.resources.cd_change_visualizer
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import org.koin.java.KoinJavaComponent.inject
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.assertEquals

/** The play screen on a TV, with the keys of a remote only. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
class TvPlayScreenTest {
    private val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = createTestRuleChain()
        .around(HostActivityRule())
        .around(composeTestRule)

    private val serviceClient: FakeServiceClient by inject(ServiceClient::class.java)
    private val settings: SettingsRepository by inject(SettingsRepository::class.java)
    private val player = ServerPlayerFixtures.player(name = "Living Room")
    private val track = ServerMediaItemFixtures.track(name = "Onion Song")

    @Before
    fun openPlayScreen() {
        loadKoinModules(module { single { PlayScreenHost(FakeSpectrum, onTv = true) } })
        serviceClient.addItems(track)
        serviceClient.addPlayers(player)
        launchApp(composeTestRule).connect()
        listOf("Username" to serviceClient.username, "Password" to serviceClient.password).forEach { (field, value) ->
            composeTestRule.onNodeWithText(field).performScrollTo().performTextReplacement(value)
        }
        composeTestRule.onNodeWithText("Login").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        screenshot("app")
        serviceClient.playOnServer(player, track)
        composeTestRule.waitUntil("the app shows that the track plays", WAIT_MS) {
            composeTestRule.onAllNodes(hasContentDescription(Res.string.action_pause.get()))
                .fetchSemanticsNodes().isNotEmpty()
        }
        advance(IDLE_AND_A_BIT_MS)
        composeTestRule.onNode(hasTestTag(PlayScreenSemantics.TAG)).assertExists()
    }

    @Test
    fun `the first press shows the buttons and the second pauses`() {
        advance(HIDDEN_AFTER_MS)
        screenshot("hidden")
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(PlayerState.PLAYING, serviceClient.getState(player.playerId))
        advance(FADE_MS)
        screenshot("buttons")
        composeTestRule.onNode(hasContentDescription(Res.string.action_pause.get()) and inPlayScreen())
            .assertIsFocused()

        press(KeyEvent.KEYCODE_DPAD_CENTER)
        waitForPause()
    }

    @Test
    fun `the play key works while the buttons are hidden`() {
        advance(HIDDEN_AFTER_MS)
        press(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        waitForPause()
    }

    @Test
    fun `the remote reaches the visualizer button and never leaves the play screen`() {
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_DOWN) }
        repeat(6) { press(KeyEvent.KEYCODE_DPAD_RIGHT) }
        composeTestRule.onNode(hasTestTag(PlayScreenSemantics.TAG)).assertExists()
        composeTestRule.onNode(isFocused() and inPlayScreen()).assertExists()

        repeat(6) { press(KeyEvent.KEYCODE_DPAD_UP) }
        composeTestRule.onNode(isFocused() and inPlayScreen()).assertExists()
        val before = settings.visualizerStyle.value
        composeTestRule.onNode(
            hasContentDescription(Res.string.cd_change_visualizer.get()) and inPlayScreen(),
        ).assertExists()
        // Right goes along the top row: close, visualizer, queue.
        var steps = 0
        while (settings.visualizerStyle.value == before && steps++ < 4) {
            if (visualizerFocused()) press(KeyEvent.KEYCODE_DPAD_CENTER) else press(KeyEvent.KEYCODE_DPAD_LEFT)
        }
        assertEquals(before.next(), settings.visualizerStyle.value)
        settings.setVisualizerStyle(VisualizerStyle.BARS)
        advance(HIDDEN_AFTER_MS)
        screenshot("bars")
        settings.setVisualizerStyle(VisualizerStyle.WAVES)
        advance(FADE_MS)
        screenshot("waves")
    }

    @Test
    fun `back closes the play screen`() {
        composeTestRule.runOnUiThread { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(FADE_MS)
        composeTestRule.onNode(hasTestTag(PlayScreenSemantics.TAG)).assertDoesNotExist()
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        composeTestRule.onNode(isFocused(), useUnmergedTree = true).assertExists()
        screenshot("app-focus")
    }

    private fun visualizerFocused() = composeTestRule.onAllNodes(
        hasContentDescription(Res.string.cd_change_visualizer.get()) and isFocused() and inPlayScreen(),
    ).fetchSemanticsNodes().isNotEmpty()

    private fun waitForPause() = composeTestRule.waitUntil("the server pauses", WAIT_MS) {
        serviceClient.getState(player.playerId).let { it != null && it != PlayerState.PLAYING }
    }

    private fun press(keyCode: Int) {
        composeTestRule.runOnUiThread {
            listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach {
                composeTestRule.activity.dispatchKeyEvent(KeyEvent(it, keyCode))
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun advance(ms: Long) {
        composeTestRule.mainClock.advanceTimeBy(ms)
        composeTestRule.waitForIdle()
    }

    /** Writes a picture for a person to look at, if the run names a folder. */
    private fun screenshot(name: String) {
        val folder = System.getenv("TV_SCREENSHOTS") ?: return
        composeTestRule.runOnUiThread {
            val bitmap = composeTestRule.activity.window.decorView.drawToBitmap()
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun inPlayScreen() = hasAnyAncestor(hasTestTag(PlayScreenSemantics.TAG))

    /** A still spectrum with a loud bass, like music. */
    private object FakeSpectrum : SpectrumSource {
        override fun read(bands: FloatArray): Boolean {
            for (i in bands.indices) bands[i] = (1f - i / (bands.size * 1.3f)) * (0.55f + 0.45f * abs(sin(i * 0.9f)))
            return true
        }
    }

    /** The Compose test manifest is in the debug build only, so this adds its host activity. */
    private class HostActivityRule : ExternalResource() {
        override fun before() {
            // A TV has no touch, and a button takes the focus only without it.
            InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
            val context = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(context.packageManager)
                .addActivityIfNotPresent(ComponentName(context, ComponentActivity::class.java))
        }
    }

    private companion object {
        const val IDLE_AND_A_BIT_MS = 16_000L
        const val HIDDEN_AFTER_MS = 7_000L
        const val FADE_MS = 1_000L
        const val WAIT_MS = 10_000L
    }
}

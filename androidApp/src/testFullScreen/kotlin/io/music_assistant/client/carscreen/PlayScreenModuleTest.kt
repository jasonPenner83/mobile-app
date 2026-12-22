package io.music_assistant.client.carscreen

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.music_assistant.client.di.playScreenModule
import io.music_assistant.client.support.rules.createTestRuleChain
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import io.music_assistant.sendspin.api.AudioSink
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.loadKoinModules
import org.koin.java.KoinJavaComponent.getKoin
import kotlin.test.assertSame

@RunWith(AndroidJUnit4::class)
class PlayScreenModuleTest {
    @get:Rule
    val rules = createTestRuleChain()

    /** With two sinks, the music would play and the visualizer would not move. */
    @Test
    fun `the visualizer listens to the sink that the player writes to`() {
        loadKoinModules(playScreenModule())
        assertSame<Any>(getKoin().get<AudioSink>(), getKoin().get<PlayScreenHost>().spectrum)
    }
}

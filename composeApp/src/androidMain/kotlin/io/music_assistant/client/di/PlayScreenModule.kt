package io.music_assistant.client.di

import io.ktor.client.plugins.websocket.WebSockets
import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import io.music_assistant.client.ui.compose.home.players.playscreen.ServerSpectrum
import io.music_assistant.client.ui.compose.home.players.playscreen.SpectrumTapSink
import io.music_assistant.client.utils.HttpClientFactory
import io.music_assistant.client.utils.WebSocketPing
import io.music_assistant.client.utils.sendspinClock
import io.music_assistant.sendspin.android.AudioTrackSink
import io.music_assistant.sendspin.api.AudioSink
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

/** The play screen of the car build and the TV build ([onTv]). Load it after [androidModule], because it replaces the audio sink. */
fun playScreenModule(onTv: Boolean = false) = module {
    single { SpectrumTapSink(AudioTrackSink(androidContext(), sendspinClock), sendspinClock) } bind AudioSink::class
    single {
        val serverSpectrum = if (onTv) {
            // The burst at the start of a song delays the pong past the ping limit, like in the local player.
            val httpClient = get<HttpClientFactory>().create(WebSocketPing.OFF) { install(WebSockets) }
            ServerSpectrum(get(), httpClient, sendspinClock)
        } else {
            null
        }
        PlayScreenHost(get<SpectrumTapSink>(), onTv, serverSpectrum)
    }
}

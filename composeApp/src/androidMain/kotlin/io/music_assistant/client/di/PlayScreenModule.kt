package io.music_assistant.client.di

import io.music_assistant.client.ui.compose.home.players.playscreen.PlayScreenHost
import io.music_assistant.client.ui.compose.home.players.playscreen.SpectrumTapSink
import io.music_assistant.client.utils.sendspinClock
import io.music_assistant.sendspin.android.AudioTrackSink
import io.music_assistant.sendspin.api.AudioSink
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.bind
import org.koin.dsl.module

/** The play screen of the car build and the TV build ([onTv]). Load it after [androidModule], because it replaces the audio sink. */
fun playScreenModule(onTv: Boolean = false) = module {
    single { SpectrumTapSink(AudioTrackSink(androidContext(), sendspinClock), sendspinClock) } bind AudioSink::class
    single { PlayScreenHost(get<SpectrumTapSink>(), onTv) }
}

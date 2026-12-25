package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.waveformKey
import io.music_assistant.client.settings.SettingsRepository
import io.music_assistant.client.settings.VisualizerStyle
import io.music_assistant.client.ui.compose.common.rememberAnimatedPlayerColors
import io.music_assistant.client.ui.compose.common.rememberDynamicColorsEnabled
import io.music_assistant.client.ui.compose.common.rememberExtractedColorsSource
import io.music_assistant.client.ui.compose.home.HomeScreenViewModel
import io.music_assistant.client.ui.theme.AppTheme
import io.music_assistant.client.utils.KeepScreenOn
import org.koin.compose.koinInject

/** Shows the [PlayScreen] over the whole app while [visible], with the data of [player]. */
@Composable
internal fun PlayScreenOverlay(
    host: PlayScreenHost,
    visible: Boolean,
    player: PlayerData?,
    viewModel: HomeScreenViewModel,
    onShowQueue: () -> Unit,
    onClose: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible && player != null,
        enter = fadeIn() + slideInVertically { it / SLIDE_PART },
        exit = fadeOut() + slideOutVertically { it / SLIDE_PART },
    ) {
        // Dark at any time of day: the picture glows on black.
        AppTheme(darkTheme = true) {
            player?.let {
                PlayScreenContent(
                    host = host,
                    player = it,
                    // The sound of the built-in player comes from the player itself.
                    spectrum = if (it.isLocal) host.spectrum else null,
                    viewModel = viewModel,
                    onShowQueue = onShowQueue,
                    onClose = onClose,
                )
            }
        }
    }
}

/** Without a [spectrum], the loudness of the track moves the picture. */
@Composable
internal fun PlayScreenContent(
    host: PlayScreenHost,
    player: PlayerData,
    spectrum: SpectrumSource?,
    viewModel: HomeScreenViewModel,
    onShowQueue: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
) {
    val settings: SettingsRepository = koinInject()
    val style by settings.visualizerStyle.collectAsStateWithLifecycle()
    val mix by settings.visualizerMix.collectAsStateWithLifecycle()
    if (mix) NewStyleEachSong(player, settings)
    val chapterProgress by viewModel.chapterProgressEnabled.collectAsStateWithLifecycle()
    val waveformSupported by viewModel.waveformSupported.collectAsStateWithLifecycle()
    val colors by rememberAnimatedPlayerColors(
        imageUrl = player.player.currentMedia?.imageUrl,
        fallback = MaterialTheme.colorScheme.primaryContainer,
        source = rememberExtractedColorsSource(),
        enabled = rememberDynamicColorsEnabled(),
    )
    val waveform = player.queueId?.takeIf { waveformSupported && spectrum !== host.spectrum }?.let { queueId ->
        player.queueInfo?.currentItem?.waveformKey?.let { key ->
            LaunchedEffect(queueId, key) { viewModel.loadWaveform(queueId, key) }
            remember(queueId, key) { viewModel.waveform(queueId, key) }.collectAsStateWithLifecycle().value.dataOrNull
        }
    }
    // The TV starts its screen saver over the picture otherwise.
    KeepScreenOn(host.onTv && player.player.isPlaying)
    val positionKey = player.positionKey
    PlayScreen(
        player = player,
        colors = colors,
        spectrum = spectrum ?: NoSpectrum,
        choice = VisualizerChoice(style, mix),
        positionFlow = remember(positionKey) { positionKey?.let(viewModel::observePosition) },
        waveform = waveform,
        chapterProgressEnabled = chapterProgress,
        onTv = host.onTv,
        playerAction = viewModel::playerAction,
        onChoice = {
            settings.setVisualizerStyle(it.style)
            settings.setVisualizerMix(it.mix)
        },
        onShowQueue = onShowQueue,
        onClose = onClose,
        onSettings = onSettings,
    )
}

/** The title and not the id, because a radio station keeps its id from song to song. */
@Composable
private fun NewStyleEachSong(player: PlayerData, settings: SettingsRepository) {
    val song = player.player.currentMedia?.let { it.artist to it.title }
    var last by rememberSaveable { mutableStateOf(song.toString()) }
    LaunchedEffect(song) {
        if (song == null || song.toString() == last) return@LaunchedEffect
        last = song.toString()
        settings.setVisualizerStyle((VisualizerStyle.entries - settings.visualizerStyle.value).random())
    }
}

/** For a player that is not this device. */
private object NoSpectrum : SpectrumSource {
    override fun read(bands: FloatArray) = false
}

private const val SLIDE_PART = 6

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
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.waveformKey
import io.music_assistant.client.settings.SettingsRepository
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
            player?.let { PlayScreenContent(host, it, viewModel, onShowQueue, onClose) }
        }
    }
}

@Composable
private fun PlayScreenContent(
    host: PlayScreenHost,
    player: PlayerData,
    viewModel: HomeScreenViewModel,
    onShowQueue: () -> Unit,
    onClose: () -> Unit,
) {
    val settings: SettingsRepository = koinInject()
    val style by settings.visualizerStyle.collectAsStateWithLifecycle()
    val chapterProgress by viewModel.chapterProgressEnabled.collectAsStateWithLifecycle()
    val waveformSupported by viewModel.waveformSupported.collectAsStateWithLifecycle()
    val colors by rememberAnimatedPlayerColors(
        imageUrl = player.player.currentMedia?.imageUrl,
        fallback = MaterialTheme.colorScheme.primaryContainer,
        source = rememberExtractedColorsSource(),
        enabled = rememberDynamicColorsEnabled(),
    )
    // The sound of the built-in player comes from the player itself.
    val waveform = player.queueId?.takeIf { waveformSupported && !player.isLocal }?.let { queueId ->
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
        spectrum = if (player.isLocal) host.spectrum else NoSpectrum,
        style = style,
        positionFlow = remember(positionKey) { positionKey?.let(viewModel::observePosition) },
        waveform = waveform,
        chapterProgressEnabled = chapterProgress,
        onTv = host.onTv,
        playerAction = viewModel::playerAction,
        onStyleChange = settings::setVisualizerStyle,
        onShowQueue = onShowQueue,
        onClose = onClose,
    )
}

/** For a player that is not this device. */
private object NoSpectrum : SpectrumSource {
    override fun read(bands: FloatArray) = false
}

private const val SLIDE_PART = 6

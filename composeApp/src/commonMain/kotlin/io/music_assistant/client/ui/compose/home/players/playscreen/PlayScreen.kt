// Compose layout values (sizes, alphas, animation durations) are visual design tokens.
@file:Suppress("MagicNumber")

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.PlayerMedia
import io.music_assistant.client.imageloader.rememberArtworkRequest
import io.music_assistant.client.ui.compose.common.PlayerColors
import io.music_assistant.client.ui.compose.common.action.PlayerAction
import io.music_assistant.client.ui.compose.common.icons.AlbumIcon
import io.music_assistant.client.ui.compose.home.players.PlayerControls
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.cd_change_visualizer
import musicassistantclient.composeapp.generated.resources.cd_choose_visualizer
import musicassistantclient.composeapp.generated.resources.cd_close
import musicassistantclient.composeapp.generated.resources.queue_label
import org.jetbrains.compose.resources.stringResource

/**
 * The player of the car screen: the artwork, large controls, and a [Visualizer] that moves to the sound
 * of [spectrum]. A tap on the artwork shows the next style, and the
 * visualizer button shows all of them. On a TV ([onTv]), see [RemoteControl].
 */
@Composable
internal fun PlayScreen(
    player: PlayerData,
    colors: PlayerColors,
    spectrum: SpectrumSource,
    choice: VisualizerChoice,
    positionFlow: Flow<Double>?,
    // The loudness of the track over time, for music that plays on another speaker.
    waveform: List<Float>?,
    chapterProgressEnabled: Boolean,
    onTv: Boolean,
    playerAction: (PlayerData, PlayerAction) -> Unit,
    onChoice: (VisualizerChoice) -> Unit,
    // On a TV, only the Back key closes the screen.
    onShowQueue: (() -> Unit)?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val media = player.player.currentMedia
    val style = choice.style
    var picking by remember { mutableStateOf(false) }
    val position by (positionFlow ?: remember { flowOf(0.0) })
        .collectAsStateWithLifecycle(initialValue = player.queueInfo?.elapsedTime ?: 0.0)
    val visualizer = remember { VisualizerState() }
    val remote = remember(onTv) { if (onTv) RemoteControl() else null }
    remote?.Effects(player.player.isPlaying, picking)
    val buttonsAlpha by animateFloatAsState(if (remote?.buttonsShown == false) 0f else 1f)
    val palette = remember(colors.controlTint) { VisualizerPalette(colors.controlTint) }
    AnimateVisualizer(visualizer, player.player.isPlaying, spectrum) {
        trackLoudness(waveform, position, media?.duration)
    }

    BoxWithConstraints(
        modifier
            .testTag(PlayScreenSemantics.TAG)
            .fillMaxSize()
            .background(Color.Black)
            .then(
                remote?.modifier { key ->
                    when {
                        key != Key.Back -> mediaKeyAction(key, player, chapterProgressEnabled, playerAction)
                        picking -> ({ picking = false })
                        else -> onClose
                    }
                } ?: Modifier,
            )
            // Takes the touches that hit no button, so they do not reach the screen below.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
    ) {
        val pane = minOf(maxHeight, maxWidth * 0.52f)
        val ring = style.aroundArtwork
        val artSize = pane * if (ring) 0.58f else 0.56f
        // The bars and the waves need the room below the artwork.
        val centerY = maxHeight * if (ring) 0.5f else 0.42f
        val center = with(LocalDensity.current) { Offset((pane / 2).toPx(), centerY.toPx()) }
        val artRadius = with(LocalDensity.current) { (artSize / 2).toPx() }
        Visualizer(visualizer, style, palette, center, artRadius, Modifier.fillMaxSize())
        Artwork(
            media = media,
            round = ring,
            size = artSize,
            visualizer = visualizer,
            onClick = { onChoice(choice.copy(style = style.next())) },
            modifier = Modifier.offset(x = (pane - artSize) / 2, y = centerY - artSize / 2),
        )
        Column(
            // The Sync 3 screen cuts off the right edge of the picture.
            Modifier.fillMaxSize().padding(start = pane + 8.dp, end = 32.dp, top = 64.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (picking) {
                VisualizerPicker(
                    choice = choice,
                    accent = palette.low,
                    onTv = onTv,
                    activity = remote?.presses,
                    onChoose = onChoice,
                    onClose = { picking = false },
                )
                return@Column
            }
            TrackTitle(media)
            PlayScreenTimeline(player, position, palette.low, playerAction)
            PlayerControls(
                playerData = player,
                playerAction = playerAction,
                modifier = Modifier.graphicsLayer { alpha = buttonsAlpha },
                mainButtonModifier = remote?.let { Modifier.focusRequester(it.mainButton) } ?: Modifier,
                mainButtonSize = 88.dp,
                tint = Color.White,
                chapterProgressEnabled = chapterProgressEnabled,
            )
        }
        Row(
            Modifier.graphicsLayer { alpha = buttonsAlpha }.fillMaxWidth()
                .padding(start = 8.dp, end = 32.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onClose?.takeUnless { onTv }?.let {
                ScreenButton(Icons.Default.ExpandMore, stringResource(Res.string.cd_close), it)
            }
            Text(
                player.player.name,
                Modifier.weight(1f).padding(horizontal = 8.dp),
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ScreenButton(Icons.Default.GraphicEq, stringResource(Res.string.cd_choose_visualizer)) {
                picking = !picking
            }
            onShowQueue?.let {
                ScreenButton(Icons.AutoMirrored.Filled.QueueMusic, stringResource(Res.string.queue_label), it)
            }
        }
    }
}

object PlayScreenSemantics {
    const val TAG = "PlayScreen"
}

/** Moves [state] on at 30 frames a second, which is all the car screen shows, until the picture rests. */
@Composable
private fun AnimateVisualizer(
    state: VisualizerState,
    playing: Boolean,
    spectrum: SpectrumSource,
    loudness: () -> Float,
) {
    val currentLoudness by rememberUpdatedState(loudness)
    LaunchedEffect(state, playing, spectrum) {
        var last: Long? = null
        while (playing || !state.isStill) {
            withInfiniteAnimationFrameNanos { now ->
                val since = last?.let { now - it }
                if (since == null) {
                    last = now
                } else if (since >= FRAME_NANOS) {
                    last = now
                    val seconds = (since / 1e9f).coerceAtMost(MAX_STEP_SECONDS)
                    state.advance(seconds, playing, spectrum) { currentLoudness() }
                }
            }
        }
    }
}

@Composable
private fun Artwork(
    media: PlayerMedia?,
    round: Boolean,
    size: Dp,
    visualizer: VisualizerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                visualizer.frame
                val scale = 1 + BEAT_SCALE * visualizer.bass
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(if (round) 50 else 8))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClickLabel = stringResource(Res.string.cd_change_visualizer), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(media?.defaultIcon ?: AlbumIcon, null, Modifier.size(size / 3), tint = Color.White.copy(alpha = 0.6f))
        Crossfade(media?.imageUrl) { url ->
            url?.let {
                AsyncImage(
                    model = rememberArtworkRequest(it),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun TrackTitle(media: PlayerMedia?) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        media?.title?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                Modifier.basicMarquee(),
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        // A marquee on a blank text crashes the Android renderer.
        media?.subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                Modifier.basicMarquee(),
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ScreenButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(56.dp)) {
        Icon(icon, label, Modifier.size(32.dp), tint = Color.White)
    }
}

/** The loudness of a track at [position], from the bins of its whole length. A calm middle without them. */
internal fun trackLoudness(waveform: List<Float>?, position: Double, duration: Double?): Float {
    val bins = waveform?.takeIf { it.isNotEmpty() } ?: return UNKNOWN_LOUDNESS
    val length = duration?.takeIf { it > 0 } ?: return UNKNOWN_LOUDNESS
    val loudest = bins.max().takeIf { it > 0f } ?: return UNKNOWN_LOUDNESS
    val index = (position / length * bins.size).toInt().coerceIn(0, bins.lastIndex)
    return bins[index] / loudest
}

private const val FRAME_NANOS = 30_000_000L
private const val MAX_STEP_SECONDS = 0.1f
private const val BEAT_SCALE = 0.05f
private const val UNKNOWN_LOUDNESS = 0.55f

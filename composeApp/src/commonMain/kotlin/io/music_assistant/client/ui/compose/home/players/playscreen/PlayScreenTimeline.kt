package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.ui.compose.common.action.PlayerAction
import io.music_assistant.client.utils.formatDuration
import kotlinx.coroutines.delay
import kotlin.time.DurationUnit

/** The seek bar of the [PlayScreen]. A stream without a length has none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayScreenTimeline(
    player: PlayerData,
    position: Double,
    color: Color,
    playerAction: (PlayerData, PlayerAction) -> Unit,
) {
    val duration = player.player.currentMedia?.duration?.takeIf { it > 0 }?.toFloat() ?: return
    // The finger, and then its last place until the server reports the new position.
    var seekTo by remember(player.queueInfo?.currentItem?.id) { mutableStateOf<Float?>(null) }
    var released by remember(player.queueInfo?.currentItem?.id) { mutableStateOf(false) }
    LaunchedEffect(released, seekTo) {
        if (released) {
            delay(SEEK_HOLD_MS)
            seekTo = null
            released = false
        }
    }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shown = (seekTo ?: position.toFloat()).coerceIn(0f, duration)
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = shown,
            valueRange = 0f..duration,
            enabled = player.canSeekContent && !player.player.isAnnouncing,
            onValueChange = {
                released = false
                seekTo = it
            },
            onValueChangeFinished = {
                seekTo?.let {
                    playerAction(player, PlayerAction.SeekTo(it.toLong()))
                    released = true
                }
            },
            interactionSource = interactions,
            thumb = { Spacer(Modifier.size(if (focused) 30.dp else 20.dp).background(Color.White, CircleShape)) },
            track = {
                SliderDefaults.Track(
                    sliderState = it,
                    modifier = Modifier.height(6.dp).clip(CircleShape),
                    colors = SliderDefaults.colors(
                        activeTrackColor = color,
                        inactiveTrackColor = Color.White.copy(alpha = TRACK_ALPHA),
                        disabledActiveTrackColor = color,
                        disabledInactiveTrackColor = Color.White.copy(alpha = TRACK_ALPHA),
                    ),
                    thumbTrackGapSize = 0.dp,
                    trackInsideCornerSize = 0.dp,
                    drawStopIndicator = null,
                )
            },
        )
        Row(Modifier.fillMaxWidth()) {
            TimeLabel(shown)
            Spacer(Modifier.weight(1f))
            TimeLabel(duration)
        }
    }
}

@Composable
private fun TimeLabel(seconds: Float) {
    Text(
        seconds.formatDuration(DurationUnit.SECONDS),
        color = Color.White.copy(alpha = LABEL_ALPHA),
        style = MaterialTheme.typography.bodyMedium,
    )
}

private const val SEEK_HOLD_MS = 1_000L
private const val TRACK_ALPHA = 0.25f
private const val LABEL_ALPHA = 0.7f

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.music_assistant.client.nav.BackHandler
import io.music_assistant.client.settings.VisualizerStyle
import kotlinx.coroutines.delay
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.visualizer_aurora
import musicassistantclient.composeapp.generated.resources.visualizer_bars
import musicassistantclient.composeapp.generated.resources.visualizer_fireworks
import musicassistantclient.composeapp.generated.resources.visualizer_kaleidoscope
import musicassistantclient.composeapp.generated.resources.visualizer_mix
import musicassistantclient.composeapp.generated.resources.visualizer_mountains
import musicassistantclient.composeapp.generated.resources.visualizer_orbs
import musicassistantclient.composeapp.generated.resources.visualizer_ring
import musicassistantclient.composeapp.generated.resources.visualizer_stars
import musicassistantclient.composeapp.generated.resources.visualizer_tunnel
import musicassistantclient.composeapp.generated.resources.visualizer_waves
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the picker shows. With [mix], each song gets another style. */
internal data class VisualizerChoice(val style: VisualizerStyle, val mix: Boolean)

/**
 * All styles, in place of the title and the controls, so the picture stays in view while the user tries
 * them. It closes after [CLOSE_AFTER_MS] without a choice, because a driver does not close it.
 */
@Composable
internal fun VisualizerPicker(
    choice: VisualizerChoice,
    accent: Color,
    onTv: Boolean,
    // Changes with each key of the remote, which keeps the picker open.
    activity: Any?,
    onChoose: (VisualizerChoice) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = remember { FocusRequester() }
    BackHandler(enabled = true, onBack = onClose)
    LaunchedEffect(choice, activity) {
        delay(CLOSE_AFTER_MS)
        onClose()
    }
    if (onTv) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            selected.requestFocus()
        }
    }

    @Composable
    fun Choice(name: StringResource, isSelected: Boolean, target: VisualizerChoice) = FilterChip(
        selected = isSelected,
        onClick = { onChoose(target) },
        label = { Text(stringResource(name), style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.heightIn(min = 48.dp).then(if (isSelected) Modifier.focusRequester(selected) else Modifier),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Black.copy(alpha = CHIP_ALPHA),
            labelColor = Color.White,
            selectedContainerColor = accent,
            selectedLabelColor = Color.Black,
        ),
    )

    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        VisualizerStyle.entries.forEach { style ->
            Choice(style.label, !choice.mix && choice.style == style, VisualizerChoice(style, mix = false))
        }
        Choice(Res.string.visualizer_mix, choice.mix, choice.copy(mix = true))
    }
}

private val VisualizerStyle.label: StringResource
    get() = when (this) {
        VisualizerStyle.RING -> Res.string.visualizer_ring
        VisualizerStyle.BARS -> Res.string.visualizer_bars
        VisualizerStyle.WAVES -> Res.string.visualizer_waves
        VisualizerStyle.TUNNEL -> Res.string.visualizer_tunnel
        VisualizerStyle.STARS -> Res.string.visualizer_stars
        VisualizerStyle.KALEIDOSCOPE -> Res.string.visualizer_kaleidoscope
        VisualizerStyle.MOUNTAINS -> Res.string.visualizer_mountains
        VisualizerStyle.AURORA -> Res.string.visualizer_aurora
        VisualizerStyle.FIREWORKS -> Res.string.visualizer_fireworks
        VisualizerStyle.ORBS -> Res.string.visualizer_orbs
    }

private const val CLOSE_AFTER_MS = 10_000L
private const val CHIP_ALPHA = 0.45f

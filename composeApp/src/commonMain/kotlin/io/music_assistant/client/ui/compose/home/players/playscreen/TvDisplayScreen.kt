// Compose layout values (sizes, alphas) are visual design tokens.
@file:Suppress("MagicNumber")

package io.music_assistant.client.ui.compose.home.players.playscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.data.display.TvDisplay
import io.music_assistant.client.data.display.TvOpener
import io.music_assistant.client.ui.compose.home.HomeScreenViewModel
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.nav_settings
import musicassistantclient.composeapp.generated.resources.tv_display_allow_open
import musicassistantclient.composeapp.generated.resources.tv_display_allow_open_hint
import musicassistantclient.composeapp.generated.resources.tv_display_how_to_play
import musicassistantclient.composeapp.generated.resources.tv_display_how_to_show
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** The whole app of the TV build: the [PlayScreen] for what the server sends, and how to send something. */
@Composable
internal fun TvDisplayScreen(display: TvDisplay, goToSettings: () -> Unit) {
    val host: PlayScreenHost = koinInject()
    val viewModel: HomeScreenViewModel = koinViewModel()
    val picture by display.picture.collectAsStateWithLifecycle()
    val opener: TvOpener = koinInject()
    val canOpen by opener.canOpen.collectAsStateWithLifecycle()
    // Old music must not hide the request for the permission.
    picture?.takeIf { canOpen || it.player.player.isPlaying }?.let { (player, heardHere) ->
        val serverSpectrum = host.serverSpectrum.takeUnless { heardHere }
        // Nothing to hear from a paused player.
        if (player.player.isPlaying) {
            LaunchedEffect(serverSpectrum, player.playerId) { serverSpectrum?.follow(player.playerId) }
        }
        PlayScreenContent(
            host = host,
            player = player,
            spectrum = if (heardHere) host.spectrum else serverSpectrum,
            viewModel = viewModel,
            onSettings = goToSettings,
        )
    } ?: WaitingScreen(display, canOpen, opener::askToOpen, goToSettings)
}

@Composable
private fun WaitingScreen(display: TvDisplay, canOpen: Boolean, askToOpen: () -> Unit, goToSettings: () -> Unit) {
    val name by display.name.collectAsStateWithLifecycle()
    val firstButton = remember { FocusRequester() }
    LaunchedEffect(canOpen) { firstButton.requestFocus() }
    Column(
        Modifier.testTag(TvDisplaySemantics.WAITING).fillMaxSize().background(Color.Black).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.GraphicEq, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.primary)
        Text(name, color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Hint(stringResource(Res.string.tv_display_how_to_play, name))
        Hint(stringResource(Res.string.tv_display_how_to_show))
        if (!canOpen) Hint(stringResource(Res.string.tv_display_allow_open_hint))
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (!canOpen) {
                OutlinedButton(askToOpen, Modifier.focusRequester(firstButton)) {
                    Text(stringResource(Res.string.tv_display_allow_open))
                }
            }
            OutlinedButton(goToSettings, if (canOpen) Modifier.focusRequester(firstButton) else Modifier) {
                Text(stringResource(Res.string.nav_settings))
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text,
    Modifier.widthIn(max = 640.dp),
    color = Color.White.copy(alpha = 0.75f),
    style = MaterialTheme.typography.titleMedium,
    textAlign = TextAlign.Center,
)

object TvDisplaySemantics {
    const val WAITING = "TvDisplayWaiting"
}

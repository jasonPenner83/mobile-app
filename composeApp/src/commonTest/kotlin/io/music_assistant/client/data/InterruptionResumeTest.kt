package io.music_assistant.client.data

import io.music_assistant.client.ui.compose.common.action.PlayerAction
import kotlin.test.Test
import kotlin.test.assertEquals

class InterruptionResumeTest {
    private val at = InterruptedPosition(queueItemId = "item-1", seconds = 754.6)

    @Test
    fun playOnTheInterruptedEpisodeSeeksBackALittle() {
        assertEquals(
            PlayerAction.SeekTo(751),
            resumeAction(PlayerAction.Play, at, currentItemId = "item-1", canSeek = true, spoken = true),
        )
    }

    @Test
    fun playOnTheInterruptedSongSeeksToTheSpot() {
        assertEquals(
            PlayerAction.SeekTo(754),
            resumeAction(PlayerAction.Play, at, currentItemId = "item-1", canSeek = true, spoken = false),
        )
    }

    @Test
    fun theRewindStopsAtTheStart() {
        val early = InterruptedPosition(queueItemId = "item-1", seconds = 1.2)
        assertEquals(
            PlayerAction.SeekTo(0),
            resumeAction(PlayerAction.Play, early, currentItemId = "item-1", canSeek = true, spoken = true),
        )
    }

    @Test
    fun aLiveStreamKeepsItsPlay() {
        assertEquals(
            PlayerAction.Play,
            resumeAction(PlayerAction.Play, at, currentItemId = "item-1", canSeek = false, spoken = false),
        )
    }

    @Test
    fun anotherItemKeepsItsPlay() {
        assertEquals(
            PlayerAction.Play,
            resumeAction(PlayerAction.Play, at, currentItemId = "item-2", canSeek = true, spoken = true),
        )
    }

    @Test
    fun aSkipIsNotChanged() {
        assertEquals(
            PlayerAction.Next,
            resumeAction(PlayerAction.Next, at, currentItemId = "item-1", canSeek = true, spoken = true),
        )
    }
}

package io.music_assistant.client.services

import org.junit.Test
import kotlin.test.assertEquals

class CarSpeedActionTest {
    @Test
    fun `the speed button steps through the stops and wraps around`() {
        val seen = generateSequence(1.0, ::nextCarSpeed).take(CAR_SPEED_STEPS.size + 1).toList()
        assertEquals(CAR_SPEED_STEPS + 1.0, seen)
    }

    @Test
    fun `a speed between stops goes to the next higher stop`() {
        assertEquals(1.5, nextCarSpeed(1.4))
        assertEquals(0.75, nextCarSpeed(2.5))
    }

    @Test
    fun `labels use the shortest form`() {
        assertEquals("1x", speedLabel(1.0))
        assertEquals("1.5x", speedLabel(1.5))
        assertEquals("1.25x", speedLabel(1.25))
        assertEquals("0.75x", speedLabel(0.75))
    }

    @Test
    fun `spoken content with a speed gets the speed action after the seek pair`() {
        assertEquals(
            listOf(SessionAction.SEEK_BACK, SessionAction.SEEK_FORWARD, SessionAction.SPEED),
            sessionActions(data(isLongFormContent = true, playbackSpeed = 1.0)),
        )
        assertEquals(
            listOf(SessionAction.SEEK_BACK, SessionAction.SEEK_FORWARD),
            notificationActions(data(isLongFormContent = true, playbackSpeed = 1.0)),
        )
    }

    @Test
    fun `no speed from the server means no speed action`() {
        assertEquals(
            listOf(SessionAction.SEEK_BACK, SessionAction.SEEK_FORWARD),
            sessionActions(data(isLongFormContent = true, playbackSpeed = null)),
        )
    }

    private fun data(isLongFormContent: Boolean, playbackSpeed: Double?) = MediaNotificationData(
        multiplePlayers = false,
        longItemId = null,
        activeQueueItemId = null,
        name = null,
        artist = null,
        album = null,
        repeatMode = null,
        shuffleEnabled = null,
        isLongFormContent = isLongFormContent,
        isFavoritableTrack = false,
        isFavoritableStream = false,
        isFavorite = false,
        isPlaying = true,
        imageUrl = null,
        chapterName = null,
        elapsedTime = null,
        elapsedUpdateTimeMs = null,
        playerName = null,
        duration = null,
        playbackSpeed = playbackSpeed,
    )
}

package io.music_assistant.client.auto

import android.net.Uri
import android.os.Bundle
import androidx.media.utils.MediaConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.music_assistant.client.data.model.client.items.Album
import io.music_assistant.client.data.model.client.items.Artist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutoContentStyleTest {
    @Test
    fun `grid children extras ask for tiles for both kinds of children`() {
        val extras = gridChildrenExtras()

        assertEquals(GRID, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE))
        assertEquals(GRID, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE))
    }

    @Test
    fun `single item style keeps the child styles`() {
        val extras = gridChildrenExtras().putSingleItemStyle(CarStyle.LIST)

        assertEquals(LIST, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM))
        assertEquals(GRID, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE))
    }

    @Test
    fun `an artist shows its albums as tiles and its action rows as a list`() {
        val extras = artist().toMediaDescription(DEFAULT_ICON).extras ?: Bundle()

        assertEquals(GRID, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE))
        assertEquals(LIST, extras.getInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE))
    }

    @Test
    fun `an album keeps the default list style for its tracks`() {
        val extras = album().toMediaDescription(DEFAULT_ICON).extras ?: Bundle()

        assertFalse(extras.containsKey(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE))
        assertFalse(extras.containsKey(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE))
    }

    @Test
    fun `a group title reaches the description`() {
        val extras = album().toMediaDescription(DEFAULT_ICON, category = "Made for You").extras ?: Bundle()

        assertEquals(
            "Made for You",
            extras.getString(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE),
        )
    }

    private fun artist() = Artist(
        itemId = "artist-1",
        provider = "library",
        name = "Artist",
        providerMappings = null,
        metadata = null,
        favorite = false,
        uri = "library://artist/1",
        images = emptyMap(),
    )

    private fun album() = Album(
        itemId = "album-1",
        provider = "library",
        name = "Album",
        providerMappings = null,
        metadata = null,
        favorite = false,
        uri = "library://album/1",
        images = emptyMap(),
        version = null,
        year = null,
        artists = emptyList(),
    )

    private companion object {
        val DEFAULT_ICON: Uri = Uri.parse("android.resource://io.music_assistant.client/drawable/icon")
        const val GRID = MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
        const val LIST = MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    }
}

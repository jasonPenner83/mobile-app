package io.music_assistant.client.auto

import android.os.Bundle
import androidx.media.utils.MediaConstants

/**
 * How the car host draws an item. The root ([AndroidAutoPlaybackService.onGetRoot]) makes every
 * item a list row. A folder whose children are mostly artwork (albums, playlists, stations, home
 * rows) overrides that for its own children with [putChildStyle], so the car shows album-art
 * tiles there. Track lists, sub-list pickers and the bulk-action rows stay list rows.
 *
 * A hint on a folder reaches only its immediate children.
 */
internal enum class CarStyle(val value: Int) {
    LIST(MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM),
    GRID(MediaConstants.DESCRIPTION_EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
}

/** The style of this folder's browsable and playable children. */
internal fun Bundle.putChildStyle(browsable: CarStyle, playable: CarStyle): Bundle = apply {
    putInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, browsable.value)
    putInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, playable.value)
}

/**
 * The style of this one item, whatever its parent asks for its children. A letter folder uses it
 * to stay a list row inside a sub-list that shows its albums as tiles. A host that does not know
 * the key draws the item in its parent's style.
 */
internal fun Bundle.putSingleItemStyle(style: CarStyle): Bundle = apply {
    putInt(MediaConstants.DESCRIPTION_EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, style.value)
}

/** Extras for a folder whose children are all shown as tiles. */
internal fun gridChildrenExtras(): Bundle = Bundle().putChildStyle(CarStyle.GRID, CarStyle.GRID)

/** How many items of each home row the Home tab shows under the row's heading. */
internal const val HOME_SECTION_SIZE = 8

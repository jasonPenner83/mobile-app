package io.music_assistant.client.services

/**
 * A custom action the media session can publish. Keep this Android-free so the
 * priority order below stays unit-testable.
 */
internal enum class SessionAction {
    SWITCH_PLAYER,
    FAVORITE,
    SHUFFLE,
    REPEAT,
    SEEK_BACK,
    SEEK_FORWARD,

    /** Steps the playback speed of spoken content through [CAR_SPEED_STEPS]. */
    SPEED,
}

/**
 * The speeds that the speed action steps through, like the speed button of a podcast app. A car
 * has no room for a slider, so one button moves to the next stop and wraps around.
 */
internal val CAR_SPEED_STEPS = listOf(1.0, 1.25, 1.5, 1.75, 2.0, 0.75)

/** The stop after [current]. A speed set elsewhere (1.4x from the phone) goes to the next higher stop. */
internal fun nextCarSpeed(current: Double): Double {
    val index = CAR_SPEED_STEPS.indexOfFirst { kotlin.math.abs(it - current) < SPEED_MATCH_TOLERANCE }
    if (index >= 0) return CAR_SPEED_STEPS[(index + 1) % CAR_SPEED_STEPS.size]
    return CAR_SPEED_STEPS.filter { it > current }.minOrNull() ?: CAR_SPEED_STEPS.min()
}

private const val SPEED_MATCH_TOLERANCE = 0.01

/** "1.5x", "1.25x", "2x": the shortest form of a speed stop. */
internal fun speedLabel(speed: Double): String {
    val hundredths = kotlin.math.round(speed * 100).toLong()
    val text = when {
        hundredths % 100 == 0L -> "${hundredths / 100}"
        hundredths % 10 == 0L -> "${hundredths / 100}.${(hundredths % 100) / 10}"
        else -> "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
    }
    return "${text}x"
}

// Phone card keeps favorite ahead of shuffle so its 2-icon compact view is unchanged;
// Android Auto is always single-player (see SharedMediaSessionManager.sourcePlayerData)
// and never consumes this order.
private val QUEUE_ACTION_PRIORITY_SINGLE_PLAYER =
    listOf(SessionAction.SHUFFLE, SessionAction.FAVORITE, SessionAction.REPEAT)
private val QUEUE_ACTION_PRIORITY_MULTI_PLAYER =
    listOf(SessionAction.FAVORITE, SessionAction.SHUFFLE, SessionAction.REPEAT)

/**
 * Custom actions for [data], in render order. Publishes every supported action:
 * Android Auto overflows the extras, the phone card shows only the first two.
 *
 * Switch-player always leads so a disappearing toggle never moves it under the
 * user's finger. Multi-player puts favorite before shuffle so the phone keeps
 * Switch + Favorite; Android Auto is always single-player (see
 * SharedMediaSessionManager.sourcePlayerData) and never sees that order.
 */
internal fun sessionActions(data: MediaNotificationData): List<SessionAction> = buildList {
    if (data.multiplePlayers) {
        add(SessionAction.SWITCH_PLAYER)
    }
    if (data.isLongFormContent) {
        // Audiobooks and podcasts: seek controls instead of the queue toggles.
        add(SessionAction.SEEK_BACK)
        add(SessionAction.SEEK_FORWARD)
        // After the seek pair: the notification shows the first two actions only, and its
        // seek layout takes the pair from the end of that list.
        if (data.supports(SessionAction.SPEED)) add(SessionAction.SPEED)
    } else {
        val priority = if (data.multiplePlayers) {
            QUEUE_ACTION_PRIORITY_MULTI_PLAYER
        } else {
            QUEUE_ACTION_PRIORITY_SINGLE_PLAYER
        }
        addAll(priority.filter { data.supports(it) })
    }
}

internal fun MediaNotificationData.supports(action: SessionAction) = when (action) {
    SessionAction.FAVORITE -> isFavoritableTrack || isFavoritableStream
    SessionAction.SHUFFLE -> shuffleEnabled != null
    SessionAction.REPEAT -> repeatMode != null
    SessionAction.SWITCH_PLAYER -> multiplePlayers
    SessionAction.SEEK_BACK, SessionAction.SEEK_FORWARD -> isLongFormContent
    SessionAction.SPEED -> isLongFormContent && playbackSpeed != null
}

internal fun notificationActions(data: MediaNotificationData) = sessionActions(data).take(2)

enum class NotificationLayout(val compactIndices: List<Int>) {
    STANDARD(listOf(0, 1, 2)),
    SEEK_PAIR(listOf(0, 2, 4)),
    ;

    fun <T> order(actions: List<T>): List<T> {
        if (this == STANDARD) return actions
        val (previous, playPause, next) = actions
        val (back, forward) = actions.takeLast(2)
        return listOf(previous, back, playPause, forward, next)
    }
}

internal fun notificationLayout(actions: List<SessionAction>): NotificationLayout =
    if (actions == listOf(SessionAction.SEEK_BACK, SessionAction.SEEK_FORWARD)) {
        NotificationLayout.SEEK_PAIR
    } else {
        NotificationLayout.STANDARD
    }

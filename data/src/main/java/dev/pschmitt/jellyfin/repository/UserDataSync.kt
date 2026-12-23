package dev.pschmitt.jellyfin.repository

import dev.pschmitt.jellyfin.models.JollyfinUserDataDto
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto

/**
 * Whether the server saw a newer playback of an item than the local change that was never sent -
 * then the server's progress stays and the local one is dropped. Changes from before their time was
 * recorded ([changedAt] null) are sent as they always were.
 */
fun serverPlayedLater(changedAt: DateTime?, serverLastPlayed: DateTime?): Boolean =
    changedAt != null && serverLastPlayed != null && serverLastPlayed.isAfter(changedAt)

/** Everything a local change can touch; with [keepServerProgress] only the favorite flag. */
fun JollyfinUserDataDto.toUpdate(keepServerProgress: Boolean = false): UpdateUserItemDataDto =
    if (keepServerProgress) {
        UpdateUserItemDataDto(isFavorite = favorite)
    } else {
        UpdateUserItemDataDto(
            playbackPositionTicks = playbackPositionTicks,
            isFavorite = favorite,
            played = played,
        )
    }

/** Whether repeating a request that got this HTTP [status] can help. */
fun isTemporaryHttpError(status: Int): Boolean = status !in 400..499 || status in setOf(408, 429)

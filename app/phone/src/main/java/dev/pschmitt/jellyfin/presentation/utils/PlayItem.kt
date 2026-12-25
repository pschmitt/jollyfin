package dev.pschmitt.jellyfin.presentation.utils

import android.content.Context
import android.content.Intent
import dev.pschmitt.jellyfin.PlayerActivity
import dev.pschmitt.jellyfin.models.JollyfinEpisode
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinMovie
import org.jellyfin.sdk.model.api.BaseItemKind

/** Whether [playItem] can start this straight away, rather than a list like a series. */
val JollyfinItem.isPlayable: Boolean
    get() = this is JollyfinMovie || this is JollyfinEpisode

/** Starts the player where the user stopped, or from the beginning if it wasn't started. */
fun Context.playItem(item: JollyfinItem) {
    val kind =
        when (item) {
            is JollyfinMovie -> BaseItemKind.MOVIE
            is JollyfinEpisode -> BaseItemKind.EPISODE
            else -> return
        }
    startActivity(
        Intent(this, PlayerActivity::class.java)
            .putExtra("itemId", item.id.toString())
            .putExtra("itemKind", kind.serialName)
    )
}

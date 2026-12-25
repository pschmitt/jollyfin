package dev.pschmitt.jellyfin.models

/** One play of a [mediaSourceId], under the [id] the server has given it. */
data class PlaySession(val id: String, val mediaSourceId: String)

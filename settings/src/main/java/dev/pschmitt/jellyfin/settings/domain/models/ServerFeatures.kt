package dev.pschmitt.jellyfin.settings.domain.models

/**
 * What servers that speak Jellyfin's API do differently. Everything has Jellyfin's behaviour as its
 * default, which is also what applies as long as nothing is known about a server.
 */
data class ServerFeatures(
    /** Scanning the libraries can be started through the API. */
    val libraryScan: Boolean = true,
    /**
     * Playback reports only count for a play the server has handed out itself; it drops all others
     * without an error. Jellyfin goes by the title.
     */
    val reportsNeedPlaySession: Boolean = false,
) {
    companion object {
        val JELLYFIN = ServerFeatures()

        /** The Jellyfin-compatible interface of https://github.com/Silo-Server/silo-server. */
        val SILO = ServerFeatures(libraryScan = false, reportsNeedPlaySession = true)
    }
}

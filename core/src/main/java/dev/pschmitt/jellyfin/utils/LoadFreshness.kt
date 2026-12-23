package dev.pschmitt.jellyfin.utils

/** Remembers when a screen's data was last loaded, to load it again only once it is old. */
class LoadFreshness(private val maxAgeMillis: Long) {
    private var startedAt: Long? = null

    fun started(now: Long) {
        startedAt = now
    }

    /** False before the first load: that one is up to the screen itself. */
    fun isStale(now: Long): Boolean = startedAt?.let { now - it >= maxAgeMillis } ?: false
}

package dev.pschmitt.jellyfin.film.presentation.search

import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinPerson
import dev.pschmitt.jellyfin.models.QueueStatus
import dev.pschmitt.jellyfin.models.SeerrSearchItem
import dev.pschmitt.jellyfin.utils.fittingInto

data class SearchState(
    // The query and time limit [items] belong to (or will, while [loading]).
    val query: String = "",
    val maxMinutes: Int? = null,
    // Everything that was found, before the time limit - see [visibleItems].
    val items: List<JollyfinItem> = emptyList(),
    val people: List<JollyfinPerson> = emptyList(),
    val seerrResults: List<SeerrSearchItem> = emptyList(),
    val seerrError: String? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val radarrQueueStatus: Map<Int, QueueStatus> = emptyMap(),
) {
    /** What fits the time limit, started titles first. */
    val visibleItems: List<JollyfinItem> = items.fittingInto(maxMinutes)
}

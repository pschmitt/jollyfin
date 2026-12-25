package dev.pschmitt.jellyfin.film.presentation.search

import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinPerson
import dev.pschmitt.jellyfin.models.SeerrSearchItem

sealed interface SearchAction {
    data class Search(val query: String) : SearchAction

    /** Only show what can be watched in this many minutes, or everything if null. */
    data class SetMaxMinutes(val maxMinutes: Int?) : SearchAction

    data class OnItemClick(val item: JollyfinItem) : SearchAction

    data class OnPersonClick(val person: JollyfinPerson) : SearchAction

    data class OnSeerrItemClick(val item: SeerrSearchItem) : SearchAction
}

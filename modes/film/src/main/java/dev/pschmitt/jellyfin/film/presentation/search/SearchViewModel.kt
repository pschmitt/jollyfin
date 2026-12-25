package dev.pschmitt.jellyfin.film.presentation.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pschmitt.jellyfin.film.presentation.home.HomeCache
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.SortBy
import dev.pschmitt.jellyfin.models.SortOrder
import dev.pschmitt.jellyfin.models.tmdbIdOrNull
import dev.pschmitt.jellyfin.pvr.PvrConfiguration
import dev.pschmitt.jellyfin.repository.JellyfinRepository
import dev.pschmitt.jellyfin.repository.QueueStatusRepository
import dev.pschmitt.jellyfin.repository.SeerrRepository
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber

@HiltViewModel
class SearchViewModel
@Inject
constructor(
    private val repository: JellyfinRepository,
    private val seerrRepository: SeerrRepository,
    private val pvrConfiguration: PvrConfiguration,
    private val queueStatusRepository: QueueStatusRepository,
    private val homeCache: HomeCache,
    private val appPreferences: AppPreferences,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchState())
    val state = _state.asStateFlow()

    private var currentJob: Job? = null

    init {
        viewModelScope.launch {
            queueStatusRepository.getRadarrQueueStatusFlow().collect { statuses ->
                _state.update { it.copy(radarrQueueStatus = statuses) }
            }
        }
    }

    private fun load(query: String, maxMinutes: Int?) {
        currentJob?.cancel()
        _state.update {
            it.copy(
                query = query,
                maxMinutes = maxMinutes,
                loading = true,
                failed = false,
                seerrError = null,
            )
        }
        currentJob = viewModelScope.launch {
            try {
                if (query.isBlank()) {
                    val items = if (maxMinutes == null) suggestedItems() else browseItems()
                    _state.update {
                        it.copy(
                            items = items,
                            people = emptyList(),
                            seerrResults = emptyList(),
                            loading = false,
                        )
                    }
                    return@launch
                }

                val (items, people) =
                    coroutineScope {
                        val people = async { orEmpty { repository.searchPeople(query) } }
                        repository.getSearchItems(query) to people.await()
                    }
                _state.update {
                    it.copy(
                        items = items,
                        people = people,
                        seerrResults = emptyList(),
                        loading = false,
                    )
                }

                // Seerr asks the internet and can take a while, so its results follow later. Hide
                // the ones already in the Jellyfin library right above them - a Seerr result is
                // only useful here as "not on your server yet, want to request it?".
                if (pvrConfiguration.isSeerrConfigured()) {
                    val libraryTmdbIds = items.mapNotNull { it.tmdbIdOrNull() }.toSet()
                    val found = seerrRepository.search(query)
                    _state.update {
                        it.copy(
                            seerrResults =
                                found.getOrDefault(emptyList()).filter { result ->
                                    result.tmdbId !in libraryTmdbIds
                                },
                            seerrError =
                                found.exceptionOrNull()?.message?.takeUnless {
                                    appPreferences.getValue(appPreferences.offlineMode)
                                },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e)
                _state.update {
                    it.copy(
                        items = emptyList(),
                        people = emptyList(),
                        seerrResults = emptyList(),
                        loading = false,
                        failed = true,
                    )
                }
            }
        }
    }

    /** For the parts the page can do without: a failure there only leaves them out. */
    private suspend fun <T> orEmpty(block: suspend () -> List<T>): List<T> =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e)
            emptyList()
        }

    /**
     * What to pick from when only a time limit is set: started titles, the next episodes, then
     * films that weren't watched yet. Offline, that is everything on this device.
     */
    private suspend fun browseItems(): List<JollyfinItem> {
        val started = repository.getResumeItems()
        val nextUp = orEmpty { repository.getNextUp() }
        val rest =
            if (appPreferences.getValue(appPreferences.offlineMode)) {
                repository.getSearchItems("")
            } else {
                repository.getItems(
                    includeTypes = listOf(BaseItemKind.MOVIE),
                    recursive = true,
                    sortBy = SortBy.DATE_ADDED,
                    sortOrder = SortOrder.DESCENDING,
                    limit = MAX_BROWSE_ITEMS,
                )
            }
        return (started + nextUp + rest.sortedBy { it.played }).distinctBy { it.id }
    }

    // Populates the otherwise-blank pre-search screen with Home's already-loaded Continue
    // Watching/Favorites/latest-library rows, reusing HomeCache's snapshot instead of issuing
    // fresh repository calls - this is just a "less empty" placeholder, not search results, so
    // slightly-stale content is fine.
    private fun suggestedItems(): List<JollyfinItem> {
        val snapshot = homeCache.snapshot ?: return emptyList()
        val seenIds = mutableSetOf<UUID>()
        val suggestions = mutableListOf<JollyfinItem>()
        fun addAll(items: List<JollyfinItem>) {
            items.forEach { if (seenIds.add(it.id)) suggestions.add(it) }
        }
        addAll(snapshot.resumeSection?.homeSection?.items.orEmpty())
        addAll(snapshot.favoritesSection?.homeSection?.items.orEmpty())
        snapshot.views.forEach { addAll(it.view.items) }
        return suggestions
    }

    fun onAction(action: SearchAction) {
        when (action) {
            is SearchAction.Search -> {
                load(query = action.query, maxMinutes = _state.value.maxMinutes)
            }
            is SearchAction.SetMaxMinutes -> {
                // A search already has everything it needs, the limit only filters it.
                if (_state.value.query.isBlank()) {
                    load(query = "", maxMinutes = action.maxMinutes)
                } else {
                    _state.update { it.copy(maxMinutes = action.maxMinutes) }
                }
            }
            else -> Unit
        }
    }

    private companion object {
        const val MAX_BROWSE_ITEMS = 500
    }
}

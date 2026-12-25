package dev.pschmitt.jellyfin.film.presentation.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pschmitt.jellyfin.backup.BackupDownloadedItemKind
import dev.pschmitt.jellyfin.backup.decodePendingRestoreDownloads
import dev.pschmitt.jellyfin.backup.encodePendingRestoreDownloads
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.film.R as FilmR
import dev.pschmitt.jellyfin.models.CollectionType
import dev.pschmitt.jellyfin.models.HomeItem
import dev.pschmitt.jellyfin.models.HomeSection
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.QueueItemStatus
import dev.pschmitt.jellyfin.models.UiText
import dev.pschmitt.jellyfin.pvr.PvrConfiguration
import dev.pschmitt.jellyfin.repository.JellyfinRepository
import dev.pschmitt.jellyfin.repository.QueueStatusRepository
import dev.pschmitt.jellyfin.repository.SeerrRepository
import dev.pschmitt.jellyfin.repository.clusterSeasonsForDisplay
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.utils.Downloader
import dev.pschmitt.jellyfin.utils.HomeSectionKeys
import dev.pschmitt.jellyfin.utils.LoadFreshness
import dev.pschmitt.jellyfin.utils.homeSectionOrderFromString
import dev.pschmitt.jellyfin.utils.homeSectionOrderToString
import dev.pschmitt.jellyfin.utils.resolveHomeSectionOrder
import dev.pschmitt.jellyfin.utils.toView
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    val repository: JellyfinRepository,
    val appPreferences: AppPreferences,
    val database: ServerDatabaseDao,
    val downloader: Downloader,
    private val seerrRepository: SeerrRepository,
    private val pvrConfiguration: PvrConfiguration,
    private val queueStatusRepository: QueueStatusRepository,
    private val homeCache: HomeCache,
) : ViewModel() {
    // Like the repository, fixed for as long as this instance lives.
    private val offline = appPreferences.getValue(appPreferences.offlineMode)

    // Loading runs next to the queue updates. Only update {} keeps both from undoing each other,
    // which once left the page loading for good.
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    private val uuidSuggestions = UUID.fromString("31e47044-9b79-4bb0-99d0-0e477ed65420")
    private val uuidContinueWatching =
        UUID(4937169328197226115, -4704919157662094443) // 44845958-8326-4e83-beb4-c4f42e9eeb95
    private val uuidNextUp =
        UUID(1783371395749072194, -6164625418200444295) // 18bfced5-f237-4d42-aa72-d9d7fed19279
    private val uuidFavorites =
        UUID(1642943667459343867, -6302638076081220062) // 16cce88f-94e4-45fb-a888-88100753d622

    private val uiTextContinueWatching = UiText.StringResource(FilmR.string.continue_watching)
    private val uiTextNextUp = UiText.StringResource(FilmR.string.next_up)
    private val uiTextFavorites = UiText.StringResource(CoreR.string.title_favorite)

    init {
        // Instant first frame on a cold start - see HomeCache's kdoc. loadData() (called right
        // after by HomeScreen's LaunchedEffect) always still runs and overwrites this.
        homeCache.snapshot?.takeIf { it.offline == offline }?.let(::applySnapshot)

        viewModelScope.launch {
            queueStatusRepository.getQueueSnapshotFlow().collectLatest { snapshot ->
                val activeDownloads =
                    snapshot.entries
                        .filter { it.status.status in ACTIVE_QUEUE_STATUSES }
                        .clusterSeasonsForDisplay()
                _state.update { it.copy(activeDownloads = activeDownloads) }
            }
        }
    }

    private fun applySnapshot(snapshot: HomeSnapshot) {
        _state.update {
            it.copy(
                suggestionsSection = snapshot.suggestionsSection,
                resumeSection = snapshot.resumeSection,
                nextUpSection = snapshot.nextUpSection,
                favoritesSection = snapshot.favoritesSection,
                views = snapshot.views,
                discoverSections = snapshot.discoverSections,
                pvrServiceIcons = snapshot.pvrServiceIcons,
            )
        }
        recomputeSectionOrder()
    }

    private val freshness = LoadFreshness(maxAgeMillis = 60_000L)

    fun loadData() {
        Timber.i("Loading data")
        freshness.started(SystemClock.elapsedRealtime())
        viewModelScope.launch(Dispatchers.Default) {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                // Home's pull-to-refresh must refresh the PVR queue as well as Jellyfin content;
                // otherwise a newly grabbed Radarr/Sonarr item remains invisible until the
                // singleton repository's next background poll.
                try {
                    queueStatusRepository.refreshNow()
                } catch (e: Exception) {
                    // Queue failures are already represented by the queue snapshot's service
                    // errors where possible. They must not prevent the rest of Home from loading.
                    Timber.w(e, "Failed to refresh PVR queue from Home")
                }
                appPreferences.getValue(appPreferences.currentServer)?.let { serverId ->
                    loadServerName(serverId)
                    processPendingRestoreDownloads(serverId)
                }

                loadSuggestions()
                loadResumeItems()
                loadNextUpItems()
                loadFavoritesItems()
                loadViews()
                loadDiscover()
                loadPvrServiceIcons()
                recomputeSectionOrder()
                cacheSnapshot()
            } catch (e: Exception) {
                _state.update { it.copy(error = e) }
            }
            _state.update { it.copy(isLoading = false) }
        }
    }

    private fun cacheSnapshot() {
        val current = _state.value
        homeCache.snapshot =
            HomeSnapshot(
                offline = offline,
                suggestionsSection = current.suggestionsSection,
                resumeSection = current.resumeSection,
                nextUpSection = current.nextUpSection,
                favoritesSection = current.favoritesSection,
                views = current.views,
                discoverSections = current.discoverSections,
                pvrServiceIcons = current.pvrServiceIcons,
            )
    }

    fun refresh() = loadData()

    /**
     * Called when Home resumes: coming back from the player or from another app after a while
     * refreshes Continue watching and the rest, a quick switch doesn't.
     */
    fun refreshIfStale() {
        if (!_state.value.isLoading && freshness.isStale(SystemClock.elapsedRealtime())) loadData()
    }

    /**
     * Cheap, network-free re-read of the persisted section order (see
     * `core/.../utils/HomeSectionOrder.kt`) against whatever's already loaded - called when Home
     * resumes so a reorder made from the "Customize home screen" settings screen takes effect
     * immediately on returning, without a full [loadData] round trip.
     */
    fun refreshSectionOrder() {
        recomputeSectionOrder()
    }

    /**
     * Default order: Pending downloads, Latest Shows, Next Up, Continue Watching, Favorites, Latest
     * Movies, Suggestions, Trending, Popular Shows, Popular Movies - views are split by library
     * type (TV/movie) so each lands next to its own "Latest ..." slot rather than grouped together.
     * Only used until the user actually reorders anything - from then on [resolveHomeSectionOrder]
     * keeps whatever they set and just appends genuinely new keys here.
     */
    private fun recomputeSectionOrder() {
        val current = _state.value
        val hidden =
            homeSectionOrderFromString(appPreferences.getValue(appPreferences.homeHiddenSections))
                .toSet()

        val showViews = current.views.filter { it.view.type == CollectionType.TvShows }
        val movieViews = current.views.filter { it.view.type == CollectionType.Movies }
        val otherViews =
            current.views.filterNot {
                it.view.type == CollectionType.TvShows || it.view.type == CollectionType.Movies
            }
        val discoverKeyOrder =
            listOf(
                FilmR.string.home_discover_trending,
                FilmR.string.home_discover_popular_shows,
                FilmR.string.home_discover_popular_movies,
            )
        val discoverByKey =
            current.discoverSections.associateBy { HomeSectionKeys.discover(it.titleRes) }

        val natural =
            buildList {
                    if (current.pvrServiceIcons.isNotEmpty()) add(HomeSectionKeys.ACTIVE_DOWNLOADS)
                    addAll(showViews.map { HomeSectionKeys.view(it.view.id) })
                    if (current.nextUpSection != null) add(HomeSectionKeys.NEXT_UP)
                    if (current.resumeSection != null) add(HomeSectionKeys.CONTINUE_WATCHING)
                    if (current.favoritesSection != null) add(HomeSectionKeys.FAVORITES)
                    addAll(movieViews.map { HomeSectionKeys.view(it.view.id) })
                    addAll(otherViews.map { HomeSectionKeys.view(it.view.id) })
                    if (current.suggestionsSection != null) add(HomeSectionKeys.SUGGESTIONS)
                    addAll(
                        discoverKeyOrder
                            .map { HomeSectionKeys.discover(it) }
                            .filter { it in discoverByKey }
                    )
                }
                .filterNot { it in hidden }
        val persisted =
            homeSectionOrderFromString(appPreferences.getValue(appPreferences.homeSectionOrder))
        val order = resolveHomeSectionOrder(natural, persisted)
        _state.update { it.copy(sectionOrder = order) }
    }

    private suspend fun loadServerName(serverId: String) {
        val server = database.get(serverId)
        if (server != null) {
            _state.update { it.copy(server = server) }
        }
    }

    // Restoring downloads requires an active, authenticated session against the right server,
    // which may not exist right after restore - so re-queuing is deferred to the next Home load
    // for the server the restored items actually belong to, rather than done immediately in
    // RestoreBackupScreen. Items belonging to other (not-yet-selected) servers are left pending.
    private suspend fun processPendingRestoreDownloads(serverId: String) {
        val json = appPreferences.getValue(appPreferences.pendingRestoreDownloads) ?: return
        val items =
            try {
                decodePendingRestoreDownloads(json)
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse pending restore downloads")
                emptyList()
            }

        val (matching, remaining) = items.partition { it.serverId == serverId }

        for (item in matching) {
            try {
                val itemId = UUID.fromString(item.itemId)
                val jollyfinItem: JollyfinItem? =
                    when (item.itemKind) {
                        BackupDownloadedItemKind.MOVIE -> repository.getMovie(itemId)
                        BackupDownloadedItemKind.EPISODE -> repository.getEpisode(itemId)
                        else -> null
                    }
                val sourceId = jollyfinItem?.sources?.firstOrNull()?.id ?: continue
                downloader.downloadItem(jollyfinItem, sourceId)
            } catch (e: Exception) {
                Timber.e(e, "Failed to queue restored download for item ${item.itemId}")
            }
        }

        appPreferences.setValue(
            appPreferences.pendingRestoreDownloads,
            if (remaining.isEmpty()) null else encodePendingRestoreDownloads(remaining),
        )
    }

    private suspend fun loadSuggestions() {
        Timber.i("Loading suggestions")
        if (!appPreferences.getValue(appPreferences.homeSuggestions)) {
            _state.update { it.copy(suggestionsSection = null) }
            return
        }

        val items = repository.getSuggestions()

        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Suggestions(id = uuidSuggestions, items = items)
            }

        _state.update { it.copy(suggestionsSection = section) }
    }

    private suspend fun loadResumeItems() {
        Timber.i("Loading resume items")
        if (!appPreferences.getValue(appPreferences.homeContinueWatching)) {
            _state.update { it.copy(resumeSection = null) }
            return
        }

        val resumeItems = repository.getResumeItems()

        val section =
            if (resumeItems.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(uuidContinueWatching, uiTextContinueWatching, resumeItems)
                )
            }

        _state.update { it.copy(resumeSection = section) }
    }

    private suspend fun loadNextUpItems() {
        Timber.i("Loading next up items")
        if (!appPreferences.getValue(appPreferences.homeNextUp)) {
            _state.update { it.copy(nextUpSection = null) }
            return
        }

        val nextUpItems = repository.getNextUp()

        val section =
            if (nextUpItems.isEmpty()) {
                null
            } else {
                HomeItem.Section(HomeSection(uuidNextUp, uiTextNextUp, nextUpItems))
            }

        _state.update { it.copy(nextUpSection = section) }
    }

    private suspend fun loadFavoritesItems() {
        Timber.i("Loading favorites")
        if (!appPreferences.getValue(appPreferences.homeFavorites)) {
            _state.update { it.copy(favoritesSection = null) }
            return
        }

        val favoriteItems = repository.getFavoriteItems()

        val section =
            if (favoriteItems.isEmpty()) {
                null
            } else {
                HomeItem.Section(HomeSection(uuidFavorites, uiTextFavorites, favoriteItems))
            }

        _state.update { it.copy(favoritesSection = section) }
    }

    private suspend fun loadViews() {
        Timber.i("Loading views")
        val items =
            if (appPreferences.getValue(appPreferences.homeLatest)) {
                repository
                    .getUserViews()
                    .filter { view ->
                        CollectionType.fromString(view.collectionType?.serialName) in
                            CollectionType.supported
                    }
                    .map { view -> view to repository.getLatestMedia(view.id) }
                    .filter { (_, latest) -> latest.isNotEmpty() }
                    .map { (view, latest) -> view.toView(latest) }
                    .map { HomeItem.ViewItem(it) }
            } else {
                emptyList()
            }

        _state.update { it.copy(views = items) }
    }

    /**
     * Seerr-backed discovery rows at the bottom of Home. Failures are silently dropped (discovery
     * is bonus content - a broken Seerr instance must not take down Home), and sections that fail
     * or come back empty simply don't appear.
     */
    private suspend fun loadDiscover() {
        if (
            !appPreferences.getValue(appPreferences.homeDiscover) ||
                !pvrConfiguration.isSeerrConfigured()
        ) {
            _state.update { it.copy(discoverSections = emptyList()) }
            return
        }

        Timber.i("Loading Seerr discovery sections")
        val sections = coroutineScope {
            val trending = async {
                FilmR.string.home_discover_trending to seerrRepository.getTrending()
            }
            val movies = async {
                FilmR.string.home_discover_popular_movies to seerrRepository.getPopularMovies()
            }
            val shows = async {
                FilmR.string.home_discover_popular_shows to seerrRepository.getPopularShows()
            }
            listOf(trending.await(), movies.await(), shows.await()).mapNotNull { (titleRes, result)
                ->
                result
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { HomeDiscoverSection(titleRes = titleRes, items = it) }
            }
        }

        _state.update { it.copy(discoverSections = sections) }
    }

    // This row shows Sonarr/Radarr's own download-queue data - i.e. whatever download client
    // they actually hand grabbed releases off to, not Sonarr/Radarr themselves - so it wears a
    // download-client icon rather than the PVR brand icons the rest of the app uses for actual
    // Sonarr/Radarr actions (search, grab, etc.).
    private suspend fun loadPvrServiceIcons() {
        val hasQueueSource =
            pvrConfiguration.isSonarrConfigured() || pvrConfiguration.isRadarrConfigured()
        val icons = if (hasQueueSource) listOf(CoreR.drawable.ic_transmission) else emptyList()
        _state.update { it.copy(pvrServiceIcons = icons) }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.OnRetryClick -> {
                loadData()
            }
            is HomeAction.OnOfflineModeChange -> {
                appPreferences.setValue(appPreferences.offlineMode, action.offline)
            }
            is HomeAction.OnReorderSections -> {
                reorderSections(action.fromIndex, action.toIndex)
            }
            else -> Unit
        }
    }

    private companion object {
        val ACTIVE_QUEUE_STATUSES =
            setOf(
                QueueItemStatus.QUEUED,
                QueueItemStatus.DOWNLOADING,
                QueueItemStatus.IMPORTING,
            )
    }

    /**
     * Applies a long-press drag move made directly on the Home screen: mutates the already-
     * resolved [HomeState.sectionOrder] in place and persists it immediately, same as a move made
     * from the "Customize home screen" settings screen - both write the same preference, so either
     * surface stays in sync with the other.
     */
    private fun reorderSections(fromIndex: Int, toIndex: Int) {
        val order = _state.value.sectionOrder
        if (fromIndex !in order.indices || toIndex !in order.indices) return

        val reordered = order.toMutableList()
        val key = reordered.removeAt(fromIndex)
        reordered.add(toIndex, key)

        _state.update { it.copy(sectionOrder = reordered) }
        appPreferences.setValue(
            appPreferences.homeSectionOrder,
            homeSectionOrderToString(reordered),
        )
    }
}

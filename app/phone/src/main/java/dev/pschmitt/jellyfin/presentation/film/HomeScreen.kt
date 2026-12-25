package dev.pschmitt.jellyfin.presentation.film

import android.app.Activity
import android.app.DownloadManager
import android.os.Environment
import android.os.StatFs
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.core.presentation.downloader.DownloaderAction
import dev.pschmitt.jellyfin.core.presentation.downloader.DownloaderViewModel
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyHomeSection
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyHomeSuggestions
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyHomeView
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyServer
import dev.pschmitt.jellyfin.film.presentation.home.HomeAction
import dev.pschmitt.jellyfin.film.presentation.home.HomeState
import dev.pschmitt.jellyfin.film.presentation.home.HomeViewModel
import dev.pschmitt.jellyfin.models.JollyfinCollection
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.PvrQueueEntry
import dev.pschmitt.jellyfin.models.SeerrSearchItem
import dev.pschmitt.jellyfin.models.isDownloaded
import dev.pschmitt.jellyfin.models.isDownloading
import dev.pschmitt.jellyfin.presentation.film.components.ConnectionNotice
import dev.pschmitt.jellyfin.presentation.film.components.HeroDownload
import dev.pschmitt.jellyfin.presentation.film.components.HomeCarousel
import dev.pschmitt.jellyfin.presentation.film.components.HomeDiscoverSection
import dev.pschmitt.jellyfin.presentation.film.components.HomeSection
import dev.pschmitt.jellyfin.presentation.film.components.HomeView
import dev.pschmitt.jellyfin.presentation.film.components.PlayIconButton
import dev.pschmitt.jellyfin.presentation.film.components.ProfileSelectionBottomSheet
import dev.pschmitt.jellyfin.presentation.film.components.PvrQueueDownloadCard
import dev.pschmitt.jellyfin.presentation.film.components.SectionServiceIcons
import dev.pschmitt.jellyfin.presentation.film.components.ShowMoreButton
import dev.pschmitt.jellyfin.presentation.film.components.StorageSelectionDialog
import dev.pschmitt.jellyfin.presentation.film.components.WatchActions
import dev.pschmitt.jellyfin.presentation.film.components.WatchEmptyHero
import dev.pschmitt.jellyfin.presentation.film.components.WatchHero
import dev.pschmitt.jellyfin.presentation.film.components.WatchRow
import dev.pschmitt.jellyfin.presentation.film.components.durationText
import dev.pschmitt.jellyfin.presentation.theme.JollyfinTheme
import dev.pschmitt.jellyfin.presentation.theme.spacings
import dev.pschmitt.jellyfin.presentation.utils.LocalOfflineMode
import dev.pschmitt.jellyfin.presentation.utils.playItem
import dev.pschmitt.jellyfin.presentation.utils.rememberSafePadding
import dev.pschmitt.jellyfin.setup.presentation.profiles.ProfilesViewModel
import dev.pschmitt.jellyfin.utils.HomeSectionKeys
import dev.pschmitt.jellyfin.utils.minutesLeft
import dev.pschmitt.jellyfin.utils.resolveDownloadStorageIndex
import dev.pschmitt.jellyfin.utils.restart
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun HomeScreen(
    onLibraryClick: (library: JollyfinCollection) -> Unit,
    onSettingsClick: () -> Unit,
    onManageServers: () -> Unit,
    onItemClick: (item: JollyfinItem) -> Unit,
    onSeerrItemClick: (item: SeerrSearchItem) -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onFindClick: () -> Unit = {},
    links: List<HomeLink> = emptyList(),
    viewModel: HomeViewModel = hiltViewModel(),
    profilesViewModel: ProfilesViewModel = hiltViewModel(),
    downloaderViewModel: DownloaderViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val profilesState by profilesViewModel.state.collectAsStateWithLifecycle()
    val downloaderState by downloaderViewModel.state.collectAsStateWithLifecycle()
    val hero = state.heroItem

    LaunchedEffect(true) { viewModel.loadData() }
    LaunchedEffect(true) { profilesViewModel.loadProfiles() }
    LaunchedEffect(hero) { hero?.let(downloaderViewModel::update) }

    // Which item a download was started for here - the downloader only tracks one, and its state
    // must not show up on whatever takes that item's place at the top.
    var downloadedHeroId by rememberSaveable { mutableStateOf<String?>(null) }
    var storageDialogOpen by rememberSaveable { mutableStateOf(false) }
    val storages = remember { context.getExternalFilesDirs(null).filterNotNull() }
    val downloadHero: (Int) -> Unit = { storageIndex ->
        hero?.let {
            downloadedHeroId = it.id.toString()
            downloaderViewModel.onAction(DownloaderAction.Download(it, storageIndex))
        }
    }
    val heroDownload =
        when {
            hero == null -> HeroDownload.UNAVAILABLE
            hero.isDownloaded() -> HeroDownload.DONE
            hero.isDownloading() -> HeroDownload.RUNNING
            downloadedHeroId == hero.id.toString() && downloaderState.isDownloading ->
                HeroDownload.RUNNING
            downloadedHeroId == hero.id.toString() &&
                downloaderState.status == DownloadManager.STATUS_SUCCESSFUL -> HeroDownload.DONE
            hero.canDownload && hero.sources.isNotEmpty() -> HeroDownload.AVAILABLE
            else -> HeroDownload.UNAVAILABLE
        }

    // Picks up a reorder made from the "Customize home screen" settings screen as soon as Home
    // resumes - cheap (no network). The content itself is only loaded again once it is a bit old.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshSectionOrder()
        viewModel.refreshIfStale()
        onPauseOrDispose {}
    }

    HomeScreenLayout(
        state = state,
        profileName = profilesState.currentProfile?.profile?.name ?: state.server?.name.orEmpty(),
        heroDownload = heroDownload,
        links = links,
        onPlayClick = context::playItem,
        onFindClick = onFindClick,
        onHeroDownloadClick = {
            if (heroDownload == HeroDownload.AVAILABLE) {
                val preferredIndex =
                    resolveDownloadStorageIndex(
                        context,
                        downloaderViewModel.downloadLocationPreference,
                    )
                when {
                    preferredIndex >= 0 -> downloadHero(preferredIndex)
                    storages.size > 1 -> storageDialogOpen = true
                    else -> downloadHero(0)
                }
            } else {
                onDownloadsClick()
            }
        },
        onProfileUpdated = profilesViewModel::loadProfiles,
        onAction = { action ->
            // First, so that a new offline mode is stored before the app starts over with it.
            viewModel.onAction(action)
            when (action) {
                is HomeAction.OnItemClick -> onItemClick(action.item)
                is HomeAction.OnSeerrItemClick -> onSeerrItemClick(action.item)
                is HomeAction.OnLibraryClick -> onLibraryClick(action.library)
                is HomeAction.OnDownloadsClick -> onDownloadsClick()
                is HomeAction.OnSettingsClick -> onSettingsClick()
                is HomeAction.OnManageServers -> onManageServers()
                // Everything on screen was made for the mode so far, so all of it starts over.
                // recreate() would keep the view models.
                is HomeAction.OnOfflineModeChange -> (context as? Activity)?.restart()
                else -> Unit
            }
        },
    )

    if (storageDialogOpen) {
        val locations = remember {
            storages.map { dir ->
                context.getString(
                    CoreR.string.storage_name,
                    context.getString(
                        if (Environment.isExternalStorageRemovable(dir)) CoreR.string.external
                        else CoreR.string.internal
                    ),
                    StatFs(dir.path).availableBytes / 1_000_000,
                )
            }
        }
        StorageSelectionDialog(
            storageLocations = locations,
            onSelect = { index ->
                storageDialogOpen = false
                downloadHero(index)
            },
            onDismiss = { storageDialogOpen = false },
        )
    }
}

/** A page that isn't on the navigation bar, linked at the end of Watch. */
data class HomeLink(
    val title: String,
    @param:DrawableRes val icon: Int,
    val onClick: () -> Unit,
)

private val HomeState.showsResume: Boolean
    get() = HomeSectionKeys.CONTINUE_WATCHING in sectionOrder

/** The title at the top: the one watched last, else the next episode of a series. */
internal val HomeState.heroItem: JollyfinItem?
    get() =
        resumeSection?.homeSection?.items?.firstOrNull()?.takeIf { showsResume }
            ?: nextUpSection?.homeSection?.items?.firstOrNull()?.takeIf {
                HomeSectionKeys.NEXT_UP in sectionOrder
            }

private const val ALSO_STARTED_COUNT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreenLayout(
    state: HomeState,
    onAction: (HomeAction) -> Unit,
    profileName: String = "",
    heroDownload: HeroDownload = HeroDownload.UNAVAILABLE,
    links: List<HomeLink> = emptyList(),
    onPlayClick: (JollyfinItem) -> Unit = {},
    onFindClick: () -> Unit = {},
    onHeroDownloadClick: () -> Unit = {},
    onProfileUpdated: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val safePadding = rememberSafePadding(handleStartInsets = false)

    val itemsPadding =
        PaddingValues(start = safePadding.start + 20.dp, end = safePadding.end + 20.dp)
    // On a phone in portrait that is the height from the design. Anything lower keeps the title
    // and the button on screen.
    val windowHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val heroImageHeight = min(404.dp, windowHeight * 0.48f)

    val showServerSelectionSheetState = rememberModalBottomSheetState()
    var showServerSelectionBottomSheet by remember { mutableStateOf(false) }
    var showAllStarted by rememberSaveable { mutableStateOf(false) }

    val hero = state.heroItem
    val alsoStarted =
        if (state.showsResume) state.resumeSection?.homeSection?.items.orEmpty().drop(1)
        else emptyList()
    // Continue watching is what the top of the page is made of.
    val sections = state.sectionOrder.filterNot { it == HomeSectionKeys.CONTINUE_WATCHING }

    Box(modifier = Modifier.fillMaxSize().testTag("e2e-home-screen")) {
        PullToRefreshBox(
            isRefreshing = state.isLoading,
            onRefresh = { onAction(HomeAction.OnRetryClick) },
        ) {
            val lazyListState = rememberLazyListState()
            val reorderableState =
                rememberReorderableLazyListState(lazyListState) { from, to ->
                    // Only the sections move, but the list has more rows than those.
                    val fromIndex = state.sectionOrder.indexOf(from.key)
                    val toIndex = state.sectionOrder.indexOf(to.key)
                    if (fromIndex >= 0 && toIndex >= 0) {
                        onAction(HomeAction.OnReorderSections(fromIndex, toIndex))
                    }
                }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = lazyListState,
                contentPadding =
                    PaddingValues(
                        // The picture goes up to the edge, behind the status bar.
                        top = if (hero == null) safePadding.top + 72.dp else 0.dp,
                        bottom = safePadding.bottom + MaterialTheme.spacings.default,
                    ),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
            ) {
                // Always there, even while it is still empty: the list holds on to its first row,
                // so
                // without this one everything that loads later would end up above the screen.
                item(key = "top") {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 1.dp),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
                    ) {
                        if (hero != null) {
                            WatchHero(
                                item = hero,
                                download = heroDownload,
                                imageHeight = heroImageHeight,
                                itemsPadding = itemsPadding,
                                onPlayClick = { onPlayClick(hero) },
                                onItemClick = { onAction(HomeAction.OnItemClick(hero)) },
                                onDownloadClick = onHeroDownloadClick,
                            )
                        }
                        if (state.error != null) {
                            ConnectionNotice(
                                message = state.error?.message,
                                onRetryClick = { onAction(HomeAction.OnRetryClick) },
                                onOfflineClick = { onAction(HomeAction.OnOfflineModeChange(true)) },
                                modifier = Modifier.padding(itemsPadding),
                            )
                        } else if (hero == null && !state.isLoading) {
                            WatchEmptyHero(
                                onFindClick = onFindClick,
                                modifier = Modifier.padding(itemsPadding),
                            )
                        }
                    }
                }
                if (alsoStarted.isNotEmpty()) {
                    item(key = "also-started") {
                        AlsoStarted(
                            items = alsoStarted,
                            expanded = showAllStarted,
                            onToggleExpanded = { showAllStarted = !showAllStarted },
                            onItemClick = { onAction(HomeAction.OnItemClick(it)) },
                            onPlayClick = onPlayClick,
                            modifier = Modifier.padding(itemsPadding),
                        )
                    }
                }
                items(sections, key = { it }) { key ->
                    ReorderableItem(reorderableState, key = key) { isDragging ->
                        // Long-press the section's own title to start dragging it, rather
                        // than a
                        // persistent handle shown at all times - Suggestions is itself a
                        // swipeable
                        // pager, so wrapping the whole item in a drag-anywhere modifier
                        // would fight
                        // that nested gesture. Each section composable applies
                        // `titleModifier` to
                        // just its title Text, leaving the rest of its content (posters,
                        // the
                        // "view all" arrow, etc.) clickable/scrollable as normal.
                        val titleModifier = Modifier.longPressDraggableHandle()

                        // Subtle "picked up" feedback while dragging - a slight
                        // scale/elevation
                        // lift plus a faint tint, so entering reorder mode reads as a
                        // distinct
                        // state rather than the section just silently moving on its own.
                        val scale by
                            animateFloatAsState(
                                targetValue = if (isDragging) 1.02f else 1f,
                                label = "sectionDragScale",
                            )
                        val elevation by
                            animateDpAsState(
                                targetValue = if (isDragging) 6.dp else 0.dp,
                                label = "sectionDragElevation",
                            )
                        val tint by
                            animateColorAsState(
                                targetValue =
                                    if (isDragging) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        Color.Transparent
                                    },
                                label = "sectionDragTint",
                            )

                        Box(
                            modifier =
                                Modifier.graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .shadow(elevation, shape = MaterialTheme.shapes.medium)
                                    .background(tint, shape = MaterialTheme.shapes.medium)
                        ) {
                            when {
                                key == HomeSectionKeys.SUGGESTIONS ->
                                    state.suggestionsSection?.let { section ->
                                        HomeCarousel(
                                            items = section.items,
                                            itemsPadding = itemsPadding,
                                            onAction = onAction,
                                            titleModifier = titleModifier,
                                        )
                                    }
                                key == HomeSectionKeys.NEXT_UP ->
                                    state.nextUpSection?.let { section ->
                                        HomeSection(
                                            section = section.homeSection,
                                            itemsPadding = itemsPadding,
                                            onAction = onAction,
                                            titleModifier = titleModifier,
                                        )
                                    }
                                key == HomeSectionKeys.FAVORITES ->
                                    state.favoritesSection?.let { section ->
                                        HomeSection(
                                            section = section.homeSection,
                                            itemsPadding = itemsPadding,
                                            onAction = onAction,
                                            titleModifier = titleModifier,
                                        )
                                    }
                                key == HomeSectionKeys.ACTIVE_DOWNLOADS ->
                                    HomeDownloadProgress(
                                        entries = state.activeDownloads,
                                        onAction = onAction,
                                        modifier = Modifier.padding(itemsPadding),
                                        titleModifier = titleModifier,
                                        serviceIcons = state.pvrServiceIcons,
                                    )
                                key.startsWith("view:") ->
                                    state.views
                                        .firstOrNull {
                                            HomeSectionKeys.view(it.view.id) == key
                                        }
                                        ?.let { view ->
                                            HomeView(
                                                view = view,
                                                itemsPadding = itemsPadding,
                                                onAction = onAction,
                                                titleModifier = titleModifier,
                                            )
                                        }
                                key.startsWith("discover:") ->
                                    state.discoverSections
                                        .firstOrNull {
                                            HomeSectionKeys.discover(it.titleRes) == key
                                        }
                                        ?.let { section ->
                                            HomeDiscoverSection(
                                                section = section,
                                                itemsPadding = itemsPadding,
                                                onAction = onAction,
                                                titleModifier = titleModifier,
                                            )
                                        }
                            }
                        }
                    }
                }
                item(key = "more") {
                    MoreLinks(
                        links = links,
                        profileName = profileName,
                        onProfileClick = { showServerSelectionBottomSheet = true },
                        modifier = Modifier.padding(itemsPadding),
                    )
                }
            }
        }

        WatchActions(
            isOffline = LocalOfflineMode.current,
            onOfflineClick = { onAction(HomeAction.OnOfflineModeChange(false)) },
            onSearchClick = onFindClick,
            onSettingsClick = { onAction(HomeAction.OnSettingsClick) },
            modifier =
                Modifier.align(Alignment.TopEnd)
                    .padding(top = safePadding.top + 12.dp, end = safePadding.end + 8.dp),
        )
    }

    if (showServerSelectionBottomSheet) {
        ProfileSelectionBottomSheet(
            onUpdate = {
                onAction(HomeAction.OnRetryClick)
                onProfileUpdated()
                scope
                    .launch { showServerSelectionSheetState.hide() }
                    .invokeOnCompletion {
                        if (!showServerSelectionSheetState.isVisible) {
                            showServerSelectionBottomSheet = false
                        }
                    }
            },
            onManage = {
                onAction(HomeAction.OnManageServers)
                scope.launch { showServerSelectionSheetState.hide() }
            },
            onDismissRequest = { showServerSelectionBottomSheet = false },
            sheetState = showServerSelectionSheetState,
        )
    }
}

@Composable
private fun AlsoStarted(
    items: List<JollyfinItem>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onItemClick: (JollyfinItem) -> Unit,
    onPlayClick: (JollyfinItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(CoreR.string.home_also_started),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        (if (expanded) items else items.take(ALSO_STARTED_COUNT)).forEach { item ->
            WatchRow(
                item = item,
                supportingText =
                    item.minutesLeft?.let {
                        stringResource(CoreR.string.time_left, durationText(it))
                    },
                onClick = { onItemClick(item) },
            ) {
                PlayIconButton(item = item, onClick = { onPlayClick(item) })
            }
        }
        if (items.size > ALSO_STARTED_COUNT) {
            ShowMoreButton(
                hiddenCount = items.size - ALSO_STARTED_COUNT,
                expanded = expanded,
                onClick = onToggleExpanded,
            )
        }
    }
}

/** Everything that has no place on the navigation bar, so it stays one tap away. */
@Composable
private fun MoreLinks(
    links: List<HomeLink>,
    profileName: String,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(CoreR.string.home_more),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        links.forEach { link ->
            MoreLink(icon = link.icon, title = link.title, onClick = link.onClick)
        }
        MoreLink(
            icon = CoreR.drawable.ic_user,
            title = stringResource(CoreR.string.home_switch_profile),
            supportingText =
                profileName
                    .takeIf { it.isNotBlank() }
                    ?.let { stringResource(CoreR.string.home_switch_profile_current, it) },
            onClick = onProfileClick,
        )
    }
}

@Composable
private fun MoreLink(
    @DrawableRes icon: Int,
    title: String,
    onClick: () -> Unit,
    supportingText: String? = null,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            supportingText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            painter = painterResource(CoreR.drawable.ic_arrow_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun HomeDownloadProgress(
    entries: List<PvrQueueEntry>,
    onAction: (HomeAction) -> Unit = {},
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    serviceIcons: List<Int> = emptyList(),
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionServiceIcons(serviceIcons)
                Text(
                    text = stringResource(CoreR.string.pvr_queue_section_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = titleModifier,
                )
            }
            // Same "jump to the full list" affordance a library shelf's header gets (see
            // HomeView.kt) - this section previously had no way to reach the Downloads screen at
            // all.
            IconButton(onClick = { onAction(HomeAction.OnDownloadsClick) }) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_arrow_right),
                    contentDescription = stringResource(CoreR.string.title_download),
                )
            }
        }
        if (entries.isEmpty()) {
            Text(
                text = stringResource(CoreR.string.pvr_queue_section_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            entries.take(2).forEach { entry ->
                PvrQueueDownloadCard(status = entry.status, title = entry.title)
            }
        }
    }
}

@PreviewScreenSizes
@Composable
private fun HomeScreenLayoutPreview() {
    JollyfinTheme {
        HomeScreenLayout(
            state =
                HomeState(
                    server = dummyServer,
                    suggestionsSection = dummyHomeSuggestions,
                    resumeSection = dummyHomeSection,
                    views = listOf(dummyHomeView),
                    error = Exception("Failed to load data"),
                ),
            onAction = {},
        )
    }
}

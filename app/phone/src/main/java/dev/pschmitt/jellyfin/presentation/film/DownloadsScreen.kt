package dev.pschmitt.jellyfin.presentation.film

import android.app.DownloadManager
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.recalculateWindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.pschmitt.jellyfin.api.pvr.PvrService
import dev.pschmitt.jellyfin.core.Constants
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyEpisode
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyMovie
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyQueueStatus
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadAction
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadShowGroup
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsEvent
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsState
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsViewModel
import dev.pschmitt.jellyfin.film.presentation.downloads.PvrQueueGroup
import dev.pschmitt.jellyfin.film.presentation.downloads.PvrQueueUiItem
import dev.pschmitt.jellyfin.models.JollyfinEpisode
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinSource
import dev.pschmitt.jellyfin.models.JollyfinSourceType
import dev.pschmitt.jellyfin.models.PvrSource
import dev.pschmitt.jellyfin.models.QueueItemStatus
import dev.pschmitt.jellyfin.models.autoDeletionDue
import dev.pschmitt.jellyfin.models.isDownloadBroken
import dev.pschmitt.jellyfin.models.isDownloaded
import dev.pschmitt.jellyfin.models.messages
import dev.pschmitt.jellyfin.presentation.film.components.ButtonContent
import dev.pschmitt.jellyfin.presentation.film.components.ClearDownloadsDialog
import dev.pschmitt.jellyfin.presentation.film.components.Direction
import dev.pschmitt.jellyfin.presentation.film.components.ItemPoster
import dev.pschmitt.jellyfin.presentation.film.components.ManualImportSheet
import dev.pschmitt.jellyfin.presentation.film.components.OpenInWebUiMenuItems
import dev.pschmitt.jellyfin.presentation.film.components.PlayIconButton
import dev.pschmitt.jellyfin.presentation.film.components.PvrErrorBanner
import dev.pschmitt.jellyfin.presentation.film.components.PvrQueueLoadingPlaceholder
import dev.pschmitt.jellyfin.presentation.film.components.SectionServiceIcons
import dev.pschmitt.jellyfin.presentation.film.components.ShowMoreButton
import dev.pschmitt.jellyfin.presentation.film.components.ToggleOptionRow
import dev.pschmitt.jellyfin.presentation.film.components.WideImage
import dev.pschmitt.jellyfin.presentation.film.components.durationText
import dev.pschmitt.jellyfin.presentation.film.components.episodeText
import dev.pschmitt.jellyfin.presentation.film.components.watchTitle
import dev.pschmitt.jellyfin.presentation.theme.JollyfinTheme
import dev.pschmitt.jellyfin.presentation.theme.spacings
import dev.pschmitt.jellyfin.presentation.utils.LocalOfflineMode
import dev.pschmitt.jellyfin.presentation.utils.playItem
import dev.pschmitt.jellyfin.presentation.utils.rememberHasConnection
import dev.pschmitt.jellyfin.pvr.PvrWebUiTarget
import dev.pschmitt.jellyfin.utils.DeleteProgress
import dev.pschmitt.jellyfin.utils.DeviceStorageStats
import dev.pschmitt.jellyfin.utils.DownloadProgress
import dev.pschmitt.jellyfin.utils.MigrateProgress
import dev.pschmitt.jellyfin.utils.ObserveAsEvents
import dev.pschmitt.jellyfin.utils.formatBinaryFileSize
import dev.pschmitt.jellyfin.utils.formatBinaryUsagePair
import dev.pschmitt.jellyfin.utils.formatDownloadSpeed
import dev.pschmitt.jellyfin.utils.formatEta
import dev.pschmitt.jellyfin.utils.isStarted
import dev.pschmitt.jellyfin.utils.minutesLeft
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onItemClick: (item: JollyfinItem) -> Unit,
    onSettingsClick: () -> Unit,
    onShowClick: (UUID) -> Unit = {},
    onFindClick: () -> Unit = {},
    onPvrItemClick: (PvrQueueUiItem, PvrSource) -> Unit = { _, _ -> },
    onOpenInWebUi: (PvrService, PvrWebUiTarget) -> Unit = { _, _ -> },
    viewModel: DownloadsViewModel = hiltViewModel(),
) {
    val androidContext = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hasConnection by rememberHasConnection()
    val manualImportState by viewModel.manualImport.state.collectAsStateWithLifecycle()

    LaunchedEffect(true) { viewModel.startObserving() }

    ObserveAsEvents(viewModel.events) { event ->
        val message =
            when (event) {
                is DownloadsEvent.PvrQueueItemRemoved ->
                    androidContext.getString(CoreR.string.pvr_queue_removed_toast, event.title)
                is DownloadsEvent.PvrQueueItemRemoveFailed ->
                    androidContext.getString(
                        CoreR.string.pvr_queue_remove_failed_toast,
                        event.message ?: androidContext.getString(CoreR.string.unknown_error),
                    )
                is DownloadsEvent.PvrQueueItemsRemoved ->
                    if (event.failed == 0) {
                        androidContext.getString(
                            CoreR.string.pvr_queue_removed_selected_toast,
                            event.removed,
                        )
                    } else {
                        androidContext.getString(
                            CoreR.string.pvr_queue_remove_selected_partial_toast,
                            event.removed,
                            event.removed + event.failed,
                            event.failed,
                        )
                    }
                is DownloadsEvent.ManualImportCompleted ->
                    androidContext.getString(CoreR.string.manual_import_completed_toast)
                is DownloadsEvent.ManualImportFailed ->
                    androidContext.getString(
                        CoreR.string.manual_import_failed_toast,
                        event.message ?: androidContext.getString(CoreR.string.unknown_error),
                    )
            }
        Toast.makeText(androidContext, message, Toast.LENGTH_SHORT).show()
    }

    var clearAllDialogOpen by remember { mutableStateOf(false) }
    var deleteSelectedDialogOpen by remember { mutableStateOf(false) }
    var deleteSelectedPvrDialogOpen by remember { mutableStateOf(false) }
    var migrateDialogOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDownloadDelete?>(null) }
    var pendingGroupDelete by remember { mutableStateOf<DownloadShowGroup?>(null) }
    var pendingPvrRemove by remember { mutableStateOf<Pair<PvrQueueUiItem, PvrSource>?>(null) }
    // Cancelling an in-progress download throws away whatever's already on disk (unlike pause),
    // so it goes through a confirmation just like deleting a finished one does.
    var pendingCancel by remember { mutableStateOf<Pair<UUID, String>?>(null) }

    val allItems = state.movies + state.showGroups.flatMap { it.episodes }
    val totalSizeBytes =
        remember(allItems) {
            allItems.sumOf {
                it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL }?.size ?: 0L
            }
        }
    val selectedSizeBytes =
        remember(allItems, state.selectedIds) {
            allItems
                .filter { it.id in state.selectedIds }
                .sumOf {
                    it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL }?.size ?: 0L
                }
        }
    val selectedLocalSources =
        remember(allItems, state.selectedIds) {
            allItems
                .filter { it.id in state.selectedIds }
                .mapNotNull { it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL } }
        }

    DownloadsScreenLayout(
        state = state,
        hasConnection = hasConnection,
        onSettingsClick = onSettingsClick,
        onTrashClick = {
            when {
                state.selectedIds.isNotEmpty() -> deleteSelectedDialogOpen = true
                state.selectedPvrQueueIds.isNotEmpty() -> deleteSelectedPvrDialogOpen = true
                else -> clearAllDialogOpen = true
            }
        },
        onMigrateClick = { migrateDialogOpen = true },
        onClearSelection = {
            if (state.selectedPvrQueueIds.isNotEmpty()) viewModel.togglePvrQueueSelectAll(false)
            else viewModel.toggleSelectAll(false)
        },
        onItemClick = onItemClick,
        onToggleSelection = viewModel::toggleSelection,
        onToggleSelectAll = viewModel::toggleSelectAll,
        onToggleGroupSelection = viewModel::setGroupSelected,
        onDownloadAction = viewModel::onDownloadAction,
        onCancelRequest = { id, title -> pendingCancel = id to title },
        onSwipeDeleteRequest = { id, title, path, sizeBytes ->
            pendingDelete = PendingDownloadDelete(id, title, path, sizeBytes)
        },
        onSwipeDeleteGroupRequest = { group -> pendingGroupDelete = group },
        onPauseAllClick = viewModel::pauseAll,
        onResumeAllClick = viewModel::resumeAll,
        onShowClick = onShowClick,
        onFindClick = onFindClick,
        onPlayClick = androidContext::playItem,
        onKeepClick = viewModel::keep,
        onForceGroup = viewModel::forceGroup,
        onPvrRemoveRequest = { item, source -> pendingPvrRemove = item to source },
        onPvrItemClick = onPvrItemClick,
        onOpenInWebUi = onOpenInWebUi,
        onTogglePvrQueueSelectionCluster = viewModel::togglePvrQueueSelectionCluster,
        onTogglePvrQueueSelectAll = viewModel::togglePvrQueueSelectAll,
        onManageImport = viewModel::openManualImport,
        onRefresh = viewModel::refresh,
        onRedownloadRequest = viewModel::redownloadItem,
        onRedownloadAllBrokenClick = viewModel::redownloadAllBroken,
    )

    manualImportState?.let { manualImport ->
        ManualImportSheet(
            state = manualImport,
            onSelectEntry = viewModel.manualImport::selectEntry,
            onToggleSelection = viewModel.manualImport::toggleSelection,
            onConfirm = viewModel::confirmManualImport,
            onReject = viewModel::rejectManualImport,
            onDismissRequest = viewModel.manualImport::close,
        )
    }

    pendingPvrRemove?.let { (queueItem, source) ->
        RemovePvrQueueItemDialog(
            title = queueItem.title,
            onConfirm = { removeFromClient, blocklist ->
                viewModel.removePvrQueueItem(queueItem, source, removeFromClient, blocklist)
                pendingPvrRemove = null
            },
            onDismiss = { pendingPvrRemove = null },
        )
    }

    if (migrateDialogOpen && state.deviceStorages.size > 1) {
        MigrateDownloadsDialog(
            selectedSources = selectedLocalSources,
            deviceStorages = state.deviceStorages,
            onConfirm = { toIndex ->
                viewModel.migrateSelected(toIndex)
                migrateDialogOpen = false
            },
            onDismiss = { migrateDialogOpen = false },
        )
    }

    if (deleteSelectedPvrDialogOpen) {
        RemoveSelectedPvrQueueItemsDialog(
            count = state.selectedPvrQueueIds.size,
            onConfirm = { removeFromClient, blocklist ->
                viewModel.removeSelectedPvrQueueItems(removeFromClient, blocklist)
                deleteSelectedPvrDialogOpen = false
            },
            onDismiss = { deleteSelectedPvrDialogOpen = false },
        )
    }

    if (clearAllDialogOpen) {
        ClearDownloadsDialog(
            title = stringResource(CoreR.string.clear_all_downloads),
            message = stringResource(CoreR.string.clear_all_downloads_message),
            sizeBytes = totalSizeBytes,
            onConfirm = { alsoRemoveRules ->
                viewModel.clearAllDownloads(alsoRemoveRules)
                Toast.makeText(
                        androidContext,
                        CoreR.string.downloads_deleted_toast,
                        Toast.LENGTH_SHORT,
                    )
                    .show()
                clearAllDialogOpen = false
            },
            onDismiss = { clearAllDialogOpen = false },
        )
    }

    if (deleteSelectedDialogOpen) {
        DeleteDownloadsDialog(
            title = stringResource(CoreR.string.delete_selected_downloads),
            message =
                stringResource(
                    CoreR.string.delete_selected_downloads_message,
                    state.selectedIds.size,
                ),
            sizeBytes = selectedSizeBytes,
            onConfirm = {
                viewModel.deleteSelected()
                deleteSelectedDialogOpen = false
            },
            onDismiss = { deleteSelectedDialogOpen = false },
        )
    }

    pendingDelete?.let { pending ->
        DeleteDownloadsDialog(
            title = stringResource(CoreR.string.delete_download),
            itemTitle = pending.title,
            message = stringResource(CoreR.string.delete_download_message),
            path = pending.path,
            sizeBytes = pending.sizeBytes,
            onConfirm = {
                viewModel.deleteItem(pending.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    pendingCancel?.let { (id, title) ->
        CancelDownloadDialog(
            title = title,
            onConfirm = {
                viewModel.onDownloadAction(id, DownloadAction.Cancel)
                pendingCancel = null
            },
            onDismiss = { pendingCancel = null },
        )
    }

    pendingGroupDelete?.let { group ->
        val groupSizeBytes =
            remember(group) {
                group.episodes.sumOf {
                    it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL }?.size ?: 0L
                }
            }
        DeleteDownloadsDialog(
            title = stringResource(CoreR.string.clear_season_downloads),
            message =
                stringResource(
                    CoreR.string.delete_show_downloads_message,
                    group.episodes.size,
                    group.seriesName,
                ),
            sizeBytes = groupSizeBytes,
            onConfirm = {
                viewModel.deleteItems(group.episodes.map { it.id })
                pendingGroupDelete = null
            },
            onDismiss = { pendingGroupDelete = null },
        )
    }
}

private val SIDE_PADDING = 20.dp
private const val ON_THE_WAY_COUNT = 5

private data class PendingDownloadDelete(
    val id: UUID,
    val title: String,
    val path: String?,
    val sizeBytes: Long?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadsScreenLayout(
    state: DownloadsState,
    hasConnection: Boolean = true,
    onSettingsClick: () -> Unit = {},
    onTrashClick: () -> Unit = {},
    onMigrateClick: () -> Unit = {},
    onClearSelection: () -> Unit = {},
    onItemClick: (JollyfinItem) -> Unit = {},
    onToggleSelection: (UUID) -> Unit = {},
    onToggleSelectAll: (Boolean) -> Unit = {},
    onToggleGroupSelection: (Set<UUID>, Boolean) -> Unit = { _, _ -> },
    onDownloadAction: (UUID, DownloadAction) -> Unit = { _, _ -> },
    onCancelRequest: (UUID, String) -> Unit = { _, _ -> },
    onSwipeDeleteRequest: (UUID, String, String?, Long?) -> Unit = { _, _, _, _ -> },
    onSwipeDeleteGroupRequest: (DownloadShowGroup) -> Unit = {},
    onPauseAllClick: () -> Unit = {},
    onResumeAllClick: () -> Unit = {},
    onShowClick: (UUID) -> Unit = {},
    onFindClick: () -> Unit = {},
    onPlayClick: (JollyfinItem) -> Unit = {},
    onKeepClick: (JollyfinItem) -> Unit = {},
    onForceGroup: (List<UUID>) -> Unit = {},
    onPvrRemoveRequest: (PvrQueueUiItem, PvrSource) -> Unit = { _, _ -> },
    onPvrItemClick: (PvrQueueUiItem, PvrSource) -> Unit = { _, _ -> },
    onOpenInWebUi: (PvrService, PvrWebUiTarget) -> Unit = { _, _ -> },
    onTogglePvrQueueSelectionCluster: (PvrSource, List<Int>) -> Unit = { _, _ -> },
    onTogglePvrQueueSelectAll: (Boolean) -> Unit = {},
    onManageImport: (PvrQueueUiItem, PvrSource) -> Unit = { _, _ -> },
    onRefresh: () -> Unit = {},
    onRedownloadRequest: (JollyfinItem) -> Unit = {},
    onRedownloadAllBrokenClick: () -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val allIds =
        remember(state.movies, state.showGroups) {
            (state.movies.map { it.id } + state.showGroups.flatMap { it.episodes }.map { it.id })
                .toSet()
        }
    val localSources =
        remember(state.movies, state.showGroups) {
            (state.movies + state.showGroups.flatMap { it.episodes }).mapNotNull {
                it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL }
            }
        }
    val totalLocalSizeBytes = remember(localSources) { localSources.sumOf { it.size } }
    val brokenCount =
        remember(state.movies, state.showGroups) {
            (state.movies + state.showGroups.flatMap { it.episodes }).count {
                it.isDownloadBroken()
            }
        }
    val allSelected = allIds.isNotEmpty() && state.selectedIds.containsAll(allIds)
    val selectionMode = state.selectedIds.isNotEmpty()
    val selectedLocalSizeBytes =
        remember(state.movies, state.showGroups, state.selectedIds) {
            (state.movies + state.showGroups.flatMap { it.episodes })
                .filter { it.id in state.selectedIds }
                .sumOf {
                    it.sources.firstOrNull { s -> s.type == JollyfinSourceType.LOCAL }?.size ?: 0L
                }
        }
    val pvrQueueKeys =
        remember(state.pvrQueueGroups) {
            state.pvrQueueGroups
                .flatMap { g ->
                    g.items.flatMap { item -> item.clusteredQueueItemIds.map { g.source to it } }
                }
                .toSet()
        }
    val pvrAllSelected =
        pvrQueueKeys.isNotEmpty() && state.selectedPvrQueueIds.containsAll(pvrQueueKeys)
    val pvrSelectionMode = state.selectedPvrQueueIds.isNotEmpty()
    // Which of Sonarr/Radarr's brand icons the "Pending downloads" header shows - whichever
    // service(s) actually have a group or an error right now, not a static "is it configured"
    // check (unlike Home's equivalent, this header only renders when there's something to show).
    val pvrHeaderIcons =
        remember(state.pvrQueueGroups, state.pvrErrors) {
            (state.pvrQueueGroups.map { it.source } + state.pvrErrors.map { it.source })
                .distinct()
                .map { source ->
                    if (source == PvrSource.SONARR) CoreR.drawable.ic_sonarr
                    else CoreR.drawable.ic_radarr
                }
        }

    val content =
        remember(state.movies, state.showGroups, state.downloadProgress) { state.toContent() }
    var showAllOnTheWay by remember { mutableStateOf(false) }
    // Shows start collapsed (the header already says how many episodes/how much space) - a long
    // list of episodes for every downloaded show buried everything below it. Tracking the
    // *expanded* ones means newly appearing shows are collapsed too.
    var expandedGroupIds by remember { mutableStateOf(emptySet<UUID>()) }
    var pvrQueueCollapsed by remember { mutableStateOf(false) }

    // Reset whenever there's no active batch, so the next delete shows the card fresh even if
    // the user dismissed a previous one.
    var deleteProgressDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(state.deleteProgress == null) {
        if (state.deleteProgress == null) deleteProgressDismissed = false
    }
    var moveProgressDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(state.moveProgress == null) {
        if (state.moveProgress == null) moveProgressDismissed = false
    }

    // The same row in every list. [title] replaces the item's own where a header above it already
    // names the series.
    val row: @Composable (JollyfinItem, String?) -> Unit = { item, title ->
        val fullTitle = title ?: listOfNotNull(item.watchTitle, episodeText(item)).joinToString(" ")
        val source = item.sources.firstOrNull { it.type == JollyfinSourceType.LOCAL }
        DownloadRow(
            item = item,
            title = title ?: item.watchTitle,
            subtitle = if (title == null) episodeText(item) else null,
            checked = item.id in state.selectedIds,
            selectionMode = selectionMode,
            progress = state.downloadProgress[item.id],
            hasConnection = hasConnection,
            deletionDue =
                (item as? JollyfinEpisode)
                    ?.takeIf { state.autoDeleteWatchedEnabled }
                    ?.autoDeletionDue(state.autoDeleteWatchedHours),
            onClick = { onItemClick(item) },
            onPlayClick = { onPlayClick(item) },
            onKeepClick = { onKeepClick(item) },
            onToggleSelection = { onToggleSelection(item.id) },
            onDownloadAction = {
                if (it == DownloadAction.Cancel) onCancelRequest(item.id, fullTitle)
                else onDownloadAction(item.id, it)
            },
            onSwipeDeleteRequest = {
                onSwipeDeleteRequest(item.id, fullTitle, source?.path, source?.size)
            },
            deviceStorages = state.deviceStorages,
            isMigrating = item.id in state.migratingIds,
            onRedownloadRequest = { onRedownloadRequest(item) },
        )
    }

    Scaffold(
        modifier =
            Modifier.fillMaxSize()
                .recalculateWindowInsets()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
        bottomBar = {
            Column {
                state.deleteProgress?.let { progress ->
                    if (!deleteProgressDismissed) {
                        DeleteProgressCard(
                            progress = progress,
                            onDismiss = { deleteProgressDismissed = true },
                        )
                    }
                }
                state.moveProgress?.let { progress ->
                    if (!moveProgressDismissed) {
                        MoveProgressCard(
                            progress = progress,
                            onDismiss = { moveProgressDismissed = true },
                        )
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    // In selection mode the title answers "what am I about to act on" - how many
                    // items and how much space - rather than repeating the screen's name.
                    when {
                        selectionMode ->
                            SelectionTitle(
                                count = state.selectedIds.size,
                                sizeBytes = selectedLocalSizeBytes,
                            )
                        pvrSelectionMode -> SelectionTitle(count = state.selectedPvrQueueIds.size)
                        else ->
                            Text(
                                text = stringResource(CoreR.string.nav_on_this_device),
                                style = MaterialTheme.typography.headlineMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 4.dp).semantics { heading() },
                            )
                    }
                },
                navigationIcon = {
                    if (selectionMode || pvrSelectionMode) {
                        IconButton(onClick = onClearSelection) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_x),
                                contentDescription = stringResource(CoreR.string.cancel),
                            )
                        }
                    }
                },
                actions = {
                    if (selectionMode && state.deviceStorages.size > 1) {
                        IconButton(onClick = onMigrateClick) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_arrow_right_left),
                                contentDescription =
                                    stringResource(CoreR.string.migrate_selected_downloads),
                            )
                        }
                    }
                    if (selectionMode || pvrSelectionMode) {
                        IconButton(onClick = onTrashClick) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_trash),
                                contentDescription =
                                    stringResource(
                                        if (selectionMode) CoreR.string.delete_selected_downloads
                                        else CoreR.string.pvr_queue_remove_selected_title
                                    ),
                            )
                        }
                    }
                    if (!selectionMode && !pvrSelectionMode) {
                        DownloadsMenu(
                            state = state,
                            onPauseAllClick = onPauseAllClick,
                            onResumeAllClick = onResumeAllClick,
                            onSelectAllClick = { onToggleSelectAll(true) },
                            onDeleteAllClick = onTrashClick,
                            onSettingsClick = onSettingsClick,
                        )
                    }
                },
                windowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout),
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout),
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // The empty state is declared *after* the list below, not before - a Box stacks
            // children in declaration order, so an empty state declared first would sit
            // underneath the (still full-size, even with zero items) PullToRefreshBox/LazyColumn
            // and never receive taps, making its "Go to Home" button appear completely dead.
            PullToRefreshBox(isRefreshing = state.isRefreshing, onRefresh = onRefresh) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (state.deviceStorages.isNotEmpty()) {
                        item {
                            DownloadsStorage(
                                content = content,
                                deviceStorages = state.deviceStorages,
                            )
                        }
                    }
                    if (content.waiting.isNotEmpty() && !selectionMode) {
                        item {
                            WaitingCard(
                                waiting = content.waiting,
                                hasConnection = hasConnection,
                                onGetNowClick = {
                                    onForceGroup(content.waiting.map { it.item.id })
                                },
                            )
                        }
                    }
                    val maxDownloadSizeBytes =
                        state.maxDownloadSizeGb.toLong() * Constants.BYTES_PER_GIB
                    if (
                        state.maxDownloadSizeEnabled && totalLocalSizeBytes > maxDownloadSizeBytes
                    ) {
                        item {
                            MaxDownloadSizeBanner(
                                usedBytes = totalLocalSizeBytes,
                                capBytes = maxDownloadSizeBytes,
                            )
                        }
                    }
                    if (brokenCount > 0) {
                        item {
                            BrokenDownloadsBanner(
                                count = brokenCount,
                                onRedownloadAllClick = onRedownloadAllBrokenClick,
                            )
                        }
                    }
                    if (selectionMode) {
                        item {
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clickable { onToggleSelectAll(!allSelected) }
                                        .padding(start = 8.dp, end = SIDE_PADDING, top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = allSelected, onCheckedChange = onToggleSelectAll)
                                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                                Text(
                                    text = stringResource(CoreR.string.manage_downloads_select_all)
                                )
                            }
                        }
                    }
                    if (content.onTheWay.isNotEmpty()) {
                        item { ListHeading(CoreR.string.downloads_on_the_way) }
                        items(
                            items =
                                if (showAllOnTheWay) content.onTheWay
                                else content.onTheWay.take(ON_THE_WAY_COUNT),
                            key = { it.item.id },
                        ) { download ->
                            row(download.item, null)
                        }
                        if (content.onTheWay.size > ON_THE_WAY_COUNT) {
                            item {
                                ShowMoreButton(
                                    hiddenCount = content.onTheWay.size - ON_THE_WAY_COUNT,
                                    expanded = showAllOnTheWay,
                                    onClick = { showAllOnTheWay = !showAllOnTheWay },
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                )
                            }
                        }
                    }
                    if (content.ready.isNotEmpty()) {
                        item { ListHeading(CoreR.string.downloads_ready) }
                    }
                    content.ready.forEach { group ->
                        // A film, or the only episode of a series: no need to unfold anything.
                        if (group.items.size == 1) {
                            val item = group.items.single()
                            item(key = item.id) { row(item, null) }
                            return@forEach
                        }
                        val showGroup =
                            DownloadShowGroup(
                                seriesId = group.id,
                                seriesName = group.title,
                                episodes = group.items.filterIsInstance<JollyfinEpisode>(),
                            )
                        val groupIds = group.items.map { it.id }.toSet()
                        val groupSelected = state.selectedIds.containsAll(groupIds)
                        val groupCollapsed = group.id !in expandedGroupIds
                        item(key = group.id) {
                            ShowGroupHeader(
                                group = showGroup,
                                checked = groupSelected,
                                selectionMode = selectionMode,
                                onToggle = { onToggleGroupSelection(groupIds, !groupSelected) },
                                onLongClick = { onToggleGroupSelection(groupIds, !groupSelected) },
                                onClick = { onShowClick(group.id) },
                                collapsed = groupCollapsed,
                                onToggleCollapsed = {
                                    expandedGroupIds =
                                        if (groupCollapsed) expandedGroupIds + group.id
                                        else expandedGroupIds - group.id
                                },
                                swipeEnabled =
                                    !selectionMode && groupIds.none { it in state.migratingIds },
                                onSwipeDeleteRequest = { onSwipeDeleteGroupRequest(showGroup) },
                                onSelectClick = { onToggleGroupSelection(groupIds, true) },
                                deviceStorages = state.deviceStorages,
                            )
                        }
                        if (!groupCollapsed) {
                            items(items = group.items, key = { it.id }) { episode ->
                                row(episode, episodeText(episode))
                            }
                        }
                    }
                    if (
                        state.pvrQueueGroups.isNotEmpty() ||
                            state.pvrErrors.isNotEmpty() ||
                            state.pvrPendingSources.isNotEmpty()
                    ) {
                        stickyHeader {
                            SectionHeader(
                                text = stringResource(CoreR.string.downloads_on_server),
                                onLongClick =
                                    if (pvrQueueKeys.isNotEmpty()) {
                                        { onTogglePvrQueueSelectAll(!pvrAllSelected) }
                                    } else {
                                        null
                                    },
                                collapsed = pvrQueueCollapsed,
                                onToggleCollapsed = { pvrQueueCollapsed = !pvrQueueCollapsed },
                                leadingIcons = pvrHeaderIcons,
                            )
                        }
                        if (!pvrQueueCollapsed) {
                            if (state.pvrErrors.isNotEmpty()) {
                                item {
                                    PvrErrorBanner(
                                        messages = state.pvrErrors.messages(),
                                        onRetry = onRefresh,
                                        modifier =
                                            Modifier.padding(
                                                horizontal = MaterialTheme.spacings.default,
                                                vertical = MaterialTheme.spacings.small,
                                            ),
                                    )
                                }
                            } else if (
                                state.pvrQueueGroups.isEmpty() &&
                                    state.pvrPendingSources.isNotEmpty()
                            ) {
                                // Still waiting on this service's first successful poll this
                                // session -
                                // distinct from "genuinely nothing queued" (section wouldn't render
                                // at
                                // all) and from "confirmed unreachable" (the error banner above).
                                item {
                                    PvrQueueLoadingPlaceholder(
                                        modifier =
                                            Modifier.padding(
                                                horizontal = MaterialTheme.spacings.default,
                                                vertical = MaterialTheme.spacings.small,
                                            )
                                    )
                                }
                            }
                            state.pvrQueueGroups.forEach { group ->
                                items(items = group.items) { queueItem ->
                                    val checked =
                                        queueItem.clusteredQueueItemIds.all {
                                            (group.source to it) in state.selectedPvrQueueIds
                                        }
                                    var contextMenuOpen by remember { mutableStateOf(false) }
                                    val toggleSelection = {
                                        onTogglePvrQueueSelectionCluster(
                                            group.source,
                                            queueItem.clusteredQueueItemIds,
                                        )
                                    }
                                    Box {
                                        PvrQueueRow(
                                            queueItem = queueItem,
                                            selectionMode = pvrSelectionMode,
                                            checked = checked,
                                            onClick =
                                                if (
                                                    queueItem.item != null ||
                                                        queueItem.tmdbId != null
                                                ) {
                                                    {
                                                        queueItem.item?.let(onItemClick)
                                                            ?: onPvrItemClick(
                                                                queueItem,
                                                                group.source,
                                                            )
                                                    }
                                                } else {
                                                    null
                                                },
                                            // Outside selection mode, long-press offers selecting
                                            // the row alongside jumping to it in Sonarr/Radarr.
                                            onLongClick = {
                                                if (pvrSelectionMode) toggleSelection()
                                                else contextMenuOpen = true
                                            },
                                            onToggleSelection = toggleSelection,
                                            onRemove = {
                                                onPvrRemoveRequest(queueItem, group.source)
                                            },
                                            onManageImport =
                                                if (queueItem.status.downloadId != null) {
                                                    { onManageImport(queueItem, group.source) }
                                                } else {
                                                    null
                                                },
                                        )
                                        DropdownMenu(
                                            expanded = contextMenuOpen,
                                            onDismissRequest = { contextMenuOpen = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(
                                                            CoreR.string.pvr_queue_select
                                                        )
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        painter =
                                                            painterResource(
                                                                CoreR.drawable.ic_check
                                                            ),
                                                        contentDescription = null,
                                                    )
                                                },
                                                onClick = {
                                                    contextMenuOpen = false
                                                    toggleSelection()
                                                },
                                            )
                                            OpenInWebUiMenuItems(
                                                services = listOf(group.source.toPvrService()),
                                                closeMenu = { contextMenuOpen = false },
                                                onClick = { service ->
                                                    onOpenInWebUi(
                                                        service,
                                                        PvrWebUiTarget(
                                                            tmdbId = queueItem.tmdbId,
                                                            titleSlug = queueItem.pvrTitleSlug,
                                                            isMovie =
                                                                group.source == PvrSource.RADARR,
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    state.diskSpace.storage?.let { storage ->
                        item {
                            StorageUsageBar(
                                iconRes = CoreR.drawable.ic_server,
                                label = stringResource(CoreR.string.storage_summary_server),
                                usedBytes =
                                    (storage.totalBytes - storage.freeBytes).coerceAtLeast(0L),
                                totalBytes = storage.totalBytes,
                                modifier =
                                    Modifier.padding(horizontal = SIDE_PADDING, vertical = 16.dp),
                            )
                        }
                    }
                }
            }
            // Only show the empty state when there is truly nothing to display - no local
            // downloads, no PVR queue entries/errors (which render in the list above), and not
            // while the initial load is still in flight.
            if (
                state.isEmpty &&
                    !state.isLoading &&
                    state.pvrQueueGroups.isEmpty() &&
                    state.pvrErrors.isEmpty()
            ) {
                DownloadsEmptyState(
                    onFindClick = onFindClick.takeUnless { LocalOfflineMode.current },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

@Composable
private fun DownloadsEmptyState(onFindClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = MaterialTheme.spacings.large),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(CoreR.drawable.ic_download),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.medium))
        Text(
            text = stringResource(CoreR.string.downloads_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
        Text(
            text = stringResource(CoreR.string.downloads_empty_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.medium))
        if (onFindClick != null) {
            Button(onClick = onFindClick, shape = MaterialTheme.shapes.medium) {
                ButtonContent(
                    icon = CoreR.drawable.ic_search,
                    text = stringResource(CoreR.string.home_empty_action),
                )
            }
        }
    }
}

/**
 * Shown whenever one or more downloaded items have a missing/empty local file (see
 * [dev.pschmitt.jellyfin.models.isDownloadBroken]) - most commonly after a storage volume the
 * downloads lived on got removed or reformatted. A single button re-downloads every broken item at
 * once rather than making the user hunt each one down individually in a long list.
 */
@Composable
private fun MaxDownloadSizeBanner(usedBytes: Long, capBytes: Long, modifier: Modifier = Modifier) {
    Card(
        modifier =
            modifier.fillMaxWidth().cardMargin().padding(bottom = MaterialTheme.spacings.medium),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacings.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_alert_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.default))
            Text(
                text =
                    stringResource(
                        CoreR.string.max_download_size_banner_message,
                        formatBinaryUsagePair(usedBytes, capBytes),
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BrokenDownloadsBanner(
    count: Int,
    onRedownloadAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier =
            modifier.fillMaxWidth().cardMargin().padding(bottom = MaterialTheme.spacings.medium),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacings.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_alert_circle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.default))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(CoreR.string.broken_downloads_banner_message, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                Button(onClick = onRedownloadAllClick) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_download),
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                    Text(text = stringResource(CoreR.string.broken_downloads_banner_action))
                }
            }
        }
    }
}

/**
 * One storage row: icon/label/"X of Y used" header, plus a color-coded usage bar below it.
 * [highlightBytes] carves out a visually distinct sub-segment of [usedBytes] (e.g. "of the total
 * space used, this much is this app's own downloads") instead of a single flat fill color; omit it
 * (or pass 0) for a plain single-color bar.
 */
@Composable
private fun StorageUsageBar(
    iconRes: Int,
    label: String,
    usedBytes: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
    highlightBytes: Long = 0L,
    highlightCaption: String? = null,
) {
    val fraction =
        if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    // The highlighted sub-segment (e.g. this app's own downloads) uses the warning-tiered color -
    // it's the one part of "used space" the user can act on from this screen, so it's worth
    // calling out the same way the bar already warns about a nearly-full device. The rest of the
    // used space (other apps/system) gets a neutral, still-visible-against-the-track color.
    val warningColor =
        when {
            fraction >= 0.9f -> MaterialTheme.colorScheme.error
            fraction >= 0.7f -> MaterialTheme.colorScheme.tertiary
            else -> MaterialTheme.colorScheme.primary
        }
    val otherUsedColor = MaterialTheme.colorScheme.outline
    // A translucent overlay rather than a fixed surface role - surfaceVariant is (near) identical
    // to a Card's own container color, which made the free part of the track invisible and the
    // bar look like it simply stopped at the used/free boundary.
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatBinaryUsagePair(usedBytes, totalBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
        val otherUsedBytes = (usedBytes - highlightBytes).coerceAtLeast(0L)
        val freeBytes = (totalBytes - usedBytes).coerceAtLeast(0L)
        Box(modifier = Modifier.fillMaxWidth().height(8.dp)) {
            Row(
                modifier =
                    Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(trackColor)
            ) {
                if (highlightBytes > 0) {
                    Box(
                        modifier =
                            Modifier.weight(highlightBytes.toFloat())
                                .fillMaxHeight()
                                .background(warningColor)
                    )
                }
                if (otherUsedBytes > 0) {
                    Box(
                        modifier =
                            Modifier.weight(otherUsedBytes.toFloat())
                                .fillMaxHeight()
                                .background(otherUsedColor)
                    )
                }
                if (freeBytes > 0) {
                    Box(modifier = Modifier.weight(freeBytes.toFloat()).fillMaxHeight())
                }
            }
            // This bar is hand-drawn (not a real LinearProgressIndicator), so it doesn't get
            // Material3's default end-of-track "stop indicator" dot for free - draw the same
            // marker by hand so every progress/usage bar in the app looks consistent.
            Box(
                modifier =
                    Modifier.align(Alignment.CenterEnd)
                        .padding(end = 2.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(warningColor)
            )
        }
        if (highlightCaption != null) {
            Spacer(modifier = Modifier.height(MaterialTheme.spacings.extraSmall))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(warningColor)
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.extraSmall))
                Text(
                    text = highlightCaption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Which storage volume a downloaded file's [path] actually lives on, as an icon - only meaningful
 * once there's more than one volume to distinguish between (matches the gating already used for the
 * "Internal"/"External" labels and the migrate action). Returns null for a single-volume device
 * (nothing to disambiguate) or when [path] doesn't match any known volume (e.g. still resolving).
 */
private fun storageIconFor(path: String?, deviceStorages: List<DeviceStorageStats>): Int? {
    if (path == null || deviceStorages.size <= 1) return null
    val storage = deviceStorages.firstOrNull { path.startsWith(it.path) } ?: return null
    return if (storage.isRemovable) CoreR.drawable.ic_sd_card else CoreR.drawable.ic_smartphone
}

@Composable
private fun DeleteProgressCard(progress: DeleteProgress, onDismiss: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacings.default)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacings.default),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        stringResource(
                            CoreR.string.delete_downloads_progress,
                            progress.done,
                            progress.total,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = {
                        if (progress.total > 0) progress.done / progress.total.toFloat() else 0f
                    },
                    // 4.dp, not 3 - Material3's default end-of-track "stop indicator" dot is
                    // itself 4.dp, so a shorter track clips it into invisibility.
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_x),
                    contentDescription = stringResource(CoreR.string.cancel),
                )
            }
        }
    }
}

@Composable
private fun MoveProgressCard(progress: MigrateProgress, onDismiss: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacings.default)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacings.default),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        stringResource(
                            CoreR.string.migrate_downloads_progress,
                            progress.done,
                            progress.total,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = {
                        if (progress.total > 0) progress.done / progress.total.toFloat() else 0f
                    },
                    // 4.dp, not 3 - Material3's default end-of-track "stop indicator" dot is
                    // itself 4.dp, so a shorter track clips it into invisibility.
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_x),
                    contentDescription = stringResource(CoreR.string.cancel),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionHeader(
    text: String,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    collapsed: Boolean = false,
    onToggleCollapsed: () -> Unit = {},
    leadingIcons: List<Int> = emptyList(),
) {
    StickyCard {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .let { modifier ->
                        if (onLongClick != null) {
                            modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                        } else {
                            modifier.clickable(onClick = onClick)
                        }
                    }
                    // Matches ShowGroupHeader's own padding exactly, so the trailing collapse
                    // chevron lands at the same horizontal inset in both, and the two rows read as
                    // the same height - it used to be its own inner Row's padding here, leaving
                    // the chevron (a sibling, outside that inner Row) flush against the Card edge
                    // instead.
                    .padding(
                        start = MaterialTheme.spacings.medium,
                        end = MaterialTheme.spacings.small,
                        top = MaterialTheme.spacings.small,
                        bottom = MaterialTheme.spacings.small,
                    ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionServiceIcons(leadingIcons)
                Text(
                    text = text,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            IconButton(onClick = onToggleCollapsed) {
                Icon(
                    painter =
                        painterResource(
                            if (collapsed) CoreR.drawable.ic_chevron_down
                            else CoreR.drawable.ic_chevron_up
                        ),
                    contentDescription =
                        stringResource(
                            if (collapsed) CoreR.string.expand else CoreR.string.collapse
                        ),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowGroupHeader(
    group: DownloadShowGroup,
    checked: Boolean,
    selectionMode: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    collapsed: Boolean = false,
    onToggleCollapsed: () -> Unit = {},
    swipeEnabled: Boolean = false,
    onSwipeDeleteRequest: () -> Unit = {},
    onSelectClick: () -> Unit = {},
    deviceStorages: List<DeviceStorageStats> = emptyList(),
) {
    val downloadedSizeBytes =
        remember(group.episodes) {
            group.episodes.sumOf { episode ->
                episode.sources.firstOrNull { it.type == JollyfinSourceType.LOCAL }?.size ?: 0L
            }
        }
    // Only set when every episode agrees on the same volume - a show split across storage
    // locations (e.g. some episodes migrated, some not yet) has no single icon to show truthfully.
    val groupStorageIcon =
        remember(group.episodes, deviceStorages) {
            group.episodes
                .mapNotNull { episode ->
                    episode.sources.firstOrNull { it.type == JollyfinSourceType.LOCAL }?.path
                }
                .map { storageIconFor(it, deviceStorages) }
                .distinct()
                .singleOrNull()
        }

    var menuOpen by remember { mutableStateOf(false) }

    SwipeToDeleteContainer(enabled = swipeEnabled, onSwipeDeleteRequest = onSwipeDeleteRequest) {
        Box {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = { if (selectionMode) onToggle() else onClick() },
                            onLongClick = onLongClick,
                        )
                        .padding(start = SIDE_PADDING, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WideImage(
                    item = group.episodes.first(),
                    modifier = Modifier.size(92.dp, 56.dp).clip(RoundedCornerShape(7.dp)),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.seriesName,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (downloadedSizeBytes > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            groupStorageIcon?.let { icon ->
                                Icon(
                                    painter = painterResource(icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text =
                                    pluralStringResource(
                                        CoreR.plurals.downloads_episode_count,
                                        group.episodes.size,
                                        group.episodes.size,
                                        formatBinaryFileSize(downloadedSizeBytes),
                                    ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                if (!selectionMode) {
                    // The same actions as long-press/swipe, but discoverable - neither gesture
                    // has any visual affordance on its own.
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_more_vertical),
                                contentDescription = stringResource(CoreR.string.more_options),
                            )
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(CoreR.string.downloads_select_episodes))
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(CoreR.drawable.ic_check),
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onSelectClick()
                                },
                            )
                            // Same gating as the swipe - nothing mid-download or mid-move.
                            if (swipeEnabled) {
                                DeleteMenuItem(
                                    text = stringResource(CoreR.string.clear_season_downloads),
                                    onClick = {
                                        menuOpen = false
                                        onSwipeDeleteRequest()
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onToggleCollapsed) {
                        Icon(
                            painter =
                                painterResource(
                                    if (collapsed) CoreR.drawable.ic_chevron_down
                                    else CoreR.drawable.ic_chevron_up
                                ),
                            contentDescription =
                                stringResource(
                                    if (collapsed) CoreR.string.expand else CoreR.string.collapse
                                ),
                        )
                    }
                }
                if (selectionMode) {
                    Checkbox(checked = checked, onCheckedChange = { onToggle() })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun DownloadRow(
    item: JollyfinItem,
    title: String,
    subtitle: String?,
    checked: Boolean,
    selectionMode: Boolean,
    progress: DownloadProgress?,
    hasConnection: Boolean,
    deletionDue: LocalDateTime?,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    onKeepClick: () -> Unit,
    onToggleSelection: () -> Unit,
    onDownloadAction: (DownloadAction) -> Unit,
    onSwipeDeleteRequest: () -> Unit,
    deviceStorages: List<DeviceStorageStats> = emptyList(),
    isMigrating: Boolean = false,
    onRedownloadRequest: () -> Unit = {},
) {
    val activeProgress = progress?.takeIf { it.status != DownloadManager.STATUS_SUCCESSFUL }
    val isPending = activeProgress?.status == DownloadManager.STATUS_PENDING
    val isPaused = activeProgress?.status == DownloadManager.STATUS_PAUSED
    val isPausedByBatterySaver =
        activeProgress?.pausedByBatterySaver == true ||
            item.sources
                .firstOrNull { it.type == JollyfinSourceType.LOCAL }
                ?.pausedByBatterySaver == true
    val isVerifying = activeProgress?.status == DownloadProgress.STATUS_VERIFYING
    // The download service couldn't promote itself to the foreground right now (app was fully
    // backgrounded) - it'll resume automatically on next foreground/API 34+ job wake, but tapping
    // Resume here also works (a direct tap is itself foreground-eligible) - see
    // DownloadQueueRepository.markAwaitingForeground.
    val isAwaitingForeground = activeProgress?.status == DownloadProgress.STATUS_AWAITING_FOREGROUND
    val showResumeAction = isPaused || isAwaitingForeground
    val isAwaitingNetwork = activeProgress?.status == DownloadProgress.STATUS_AWAITING_NETWORK
    // Only meaningful once the row has settled (not mid-download/mid-move, where the file is
    // legitimately incomplete/absent right now) - a resting completed source is never
    // legitimately 0 bytes, so outside those states it means the file vanished from disk.
    val isBroken = activeProgress == null && !isMigrating && item.isDownloadBroken()
    val localSource = item.sources.firstOrNull { it.type == JollyfinSourceType.LOCAL }
    val storageIcon =
        remember(localSource?.path, deviceStorages) {
            storageIconFor(localSource?.path, deviceStorages)
        }
    val swipeEnabled = activeProgress == null && !selectionMode && !isMigrating

    val content: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            when {
                                selectionMode -> onToggleSelection()
                                // The file's mid-copy to another volume right now - its DB path
                                // is about to change and the bytes at the old one may already
                                // be
                                // gone, so opening it for playback is unsafe until that
                                // settles.
                                isMigrating -> {}
                                // Nothing on disk to play - use the re-download/delete icons
                                // instead of guessing what a tap here should do.
                                isBroken -> {}
                                else -> onClick()
                            }
                        },
                        onLongClickLabel = stringResource(CoreR.string.pvr_queue_select),
                        onLongClick = onToggleSelection,
                    )
                    .padding(start = SIDE_PADDING, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WideImage(
                item = item,
                modifier = Modifier.size(92.dp, 56.dp).clip(RoundedCornerShape(7.dp)),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when {
                    activeProgress != null -> {
                        if (isPaused && isPausedByBatterySaver) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(CoreR.string.download_paused),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Icon(
                                    painter = painterResource(CoreR.drawable.ic_battery),
                                    contentDescription =
                                        stringResource(
                                            CoreR.string.download_paused_by_battery_saver
                                        ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp).size(14.dp),
                                )
                            }
                        } else {
                            Text(
                                text =
                                    when {
                                        isPending -> stringResource(CoreR.string.download_queued)
                                        isPaused ->
                                            if (activeProgress.percent > 0) {
                                                stringResource(
                                                    CoreR.string.download_paused_by_you_at,
                                                    activeProgress.percent,
                                                )
                                            } else {
                                                stringResource(CoreR.string.download_paused_by_you)
                                            }
                                        isAwaitingForeground ->
                                            stringResource(
                                                CoreR.string.download_awaiting_foreground
                                            )
                                        isAwaitingNetwork ->
                                            stringResource(
                                                if (hasConnection) CoreR.string.download_waits_wifi
                                                else CoreR.string.download_waits_connection
                                            )
                                        isVerifying ->
                                            stringResource(CoreR.string.download_verifying)
                                        activeProgress.percent >= 0 ->
                                            stringResource(
                                                CoreR.string.download_progress_status,
                                                activeProgress.percent,
                                                formatDownloadSpeed(
                                                    activeProgress.speedBytesPerSecond
                                                ),
                                                formatEta(activeProgress.etaSeconds),
                                            )
                                        else -> stringResource(CoreR.string.download_downloading)
                                    },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isPending && !showResumeAction && !isAwaitingNetwork) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { activeProgress.percent.coerceAtLeast(0) / 100f },
                                // 4.dp, not 3 - Material3's default end-of-track "stop
                                // indicator"
                                // dot is itself 4.dp, so a shorter track clips it into
                                // invisibility.
                                modifier = Modifier.fillMaxWidth().height(4.dp),
                            )
                        }
                    }
                    isMigrating -> {
                        Text(
                            text = stringResource(CoreR.string.download_row_migrating),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        // Indeterminate - MigrateDownloadsWorker only reports an aggregate
                        // done/total for the whole batch, not this item's own progress.
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp))
                    }
                    isBroken -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_alert_circle),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(CoreR.string.download_row_broken),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            storageIcon?.let { icon ->
                                Icon(
                                    painter = painterResource(icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = readyText(item = item, deletionDue = deletionDue),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
            when {
                selectionMode -> {
                    Checkbox(checked = checked, onCheckedChange = { onToggleSelection() })
                }
                activeProgress != null -> {
                    if (isPending) {
                        IconButton(onClick = { onDownloadAction(DownloadAction.Force) }) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_fast_forward),
                                contentDescription =
                                    stringResource(CoreR.string.download_action_force),
                            )
                        }
                    } else if (!isVerifying && !isAwaitingNetwork) {
                        IconButton(
                            onClick = {
                                onDownloadAction(
                                    if (showResumeAction) DownloadAction.Resume
                                    else DownloadAction.Pause
                                )
                            }
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        if (showResumeAction) CoreR.drawable.ic_play
                                        else CoreR.drawable.ic_pause
                                    ),
                                contentDescription =
                                    stringResource(
                                        if (showResumeAction) CoreR.string.download_action_resume
                                        else CoreR.string.download_action_pause
                                    ),
                            )
                        }
                    }
                    IconButton(onClick = { onDownloadAction(DownloadAction.Cancel) }) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_x),
                            contentDescription =
                                stringResource(CoreR.string.download_action_cancel),
                        )
                    }
                }
                // No play button while the file is mid-move - see the onClick guard above for
                // why.
                isMigrating -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp).padding(2.dp),
                        strokeWidth = 2.dp,
                    )
                }
                // No play button here either - there's nothing playable on disk. Offer the two
                // ways out instead: try again, or give up and remove the dangling entry (the
                // trash icon here is a shortcut for the same swipe-to-delete gesture below).
                isBroken -> {
                    IconButton(onClick = onRedownloadRequest) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_download),
                            contentDescription =
                                stringResource(CoreR.string.download_action_redownload),
                        )
                    }
                    IconButton(onClick = onSwipeDeleteRequest) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_trash),
                            contentDescription = stringResource(CoreR.string.delete_download),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item.isDownloaded() -> {
                    if (deletionDue != null) {
                        TextButton(
                            onClick = onKeepClick,
                            colors =
                                ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                        ) {
                            ButtonContent(
                                icon = CoreR.drawable.ic_check,
                                text = stringResource(CoreR.string.action_keep),
                            )
                        }
                    } else {
                        PlayIconButton(item = item, onClick = onPlayClick)
                    }
                }
            }
        }
    }

    SwipeToDeleteContainer(enabled = swipeEnabled, onSwipeDeleteRequest = onSwipeDeleteRequest) {
        content()
    }
}

/**
 * Row for a single Sonarr/Radarr queue entry - same visual shape as [DownloadRow] (poster, title,
 * progress bar, status text). The only available action is [onRemove] (delete from the PVR queue):
 * pause/resume live in the download client, which the PVR APIs don't expose. When
 * [PvrQueueUiItem.item] is null (the queue entry couldn't be matched to a local Jellyfin item), a
 * PVR's own poster is used when the queue entry has not reached Jellyfin yet. The row remains
 * non-clickable until Jellyfin supplies a matching item.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PvrQueueRow(
    queueItem: PvrQueueUiItem,
    onClick: (() -> Unit)?,
    onRemove: () -> Unit,
    selectionMode: Boolean = false,
    checked: Boolean = false,
    onLongClick: () -> Unit = {},
    onToggleSelection: () -> Unit = {},
    onManageImport: (() -> Unit)? = null,
) {
    val status = queueItem.status
    val isProblem =
        status.status == QueueItemStatus.WARNING || status.status == QueueItemStatus.FAILED
    val statusText =
        when (status.status) {
            QueueItemStatus.QUEUED -> stringResource(CoreR.string.download_queued)
            QueueItemStatus.DOWNLOADING ->
                if (status.percent >= 0) {
                    stringResource(
                        CoreR.string.download_progress_status,
                        status.percent,
                        formatDownloadSpeed(status.speedBytesPerSecond),
                        formatEta(status.etaSeconds),
                    )
                } else {
                    stringResource(CoreR.string.download_downloading)
                }
            QueueItemStatus.IMPORTING -> stringResource(CoreR.string.pvr_queue_status_importing)
            QueueItemStatus.WARNING -> stringResource(CoreR.string.pvr_queue_status_warning)
            QueueItemStatus.FAILED -> stringResource(CoreR.string.pvr_queue_status_failed)
        }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .combinedClickable(
                    enabled = selectionMode || onClick != null,
                    onClick = { if (selectionMode) onToggleSelection() else onClick?.invoke() },
                    onLongClick = onLongClick,
                )
                .padding(
                    horizontal = MaterialTheme.spacings.default,
                    vertical = MaterialTheme.spacings.small,
                ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(96.dp).clip(MaterialTheme.shapes.small)) {
            val item = queueItem.item
            if (item != null) {
                ItemPoster(item = item, direction = Direction.HORIZONTAL)
            } else if (queueItem.posterUrl != null) {
                AsyncImage(
                    model = queueItem.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.77f),
                )
            } else {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .aspectRatio(1.77f)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_film),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                painter =
                    painterResource(
                        if (status.source == PvrSource.SONARR) {
                            CoreR.drawable.ic_sonarr
                        } else {
                            CoreR.drawable.ic_radarr
                        }
                    ),
                contentDescription =
                    if (status.source == PvrSource.SONARR) {
                        "Sonarr"
                    } else {
                        "Radarr"
                    },
                // Unspecified, not the default LocalContentColor tint - these are full-color
                // brand logos, and Icon()'s automatic tint would flatten them into a solid
                // silhouette of the outer circle (i.e. just a plain colored/white badge).
                tint = Color.Unspecified,
                modifier =
                    Modifier.align(Alignment.TopEnd)
                        .padding(MaterialTheme.spacings.extraSmall)
                        .size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(MaterialTheme.spacings.default))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = queueItem.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // A season-clustered row (several episodes grabbed as separate downloads) shows an
            // episode count instead of one episode's own subtitle/"TBA" line. Otherwise, episode
            // rows always get a subtitle line - "TBA" (matching Sonarr's own placeholder for an
            // episode whose title isn't known yet, e.g. unaired or metadata not synced) when we
            // don't have a real one. Movies have no separate subtitle concept at all (their title
            // already is the title), so Radarr rows show nothing here.
            if (queueItem.episodeCount > 1) {
                Text(
                    text =
                        stringResource(
                            CoreR.string.pvr_queue_season_cluster_count,
                            queueItem.episodeCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (queueItem.status.source == PvrSource.SONARR) {
                Text(
                    text = queueItem.subtitle ?: stringResource(CoreR.string.episode_title_tba),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The trailing action icon (right edge of the row) already signals a problem - no
            // need to repeat it here too now that this line no longer carries any status text.
            if (!isProblem) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (status.percent >= 0) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { status.percent.coerceIn(0, 100) / 100f },
                    // 4.dp, not 3 - Material3's default end-of-track "stop indicator" dot is
                    // itself 4.dp, so a shorter track clips it into invisibility.
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
        if (selectionMode) {
            Checkbox(checked = checked, onCheckedChange = { onToggleSelection() })
        } else if (isProblem && onManageImport != null) {
            // Delete/blocklist are both available from inside the manage-import sheet already -
            // no need for a separate trash icon here once there's an issue to resolve.
            IconButton(onClick = onManageImport) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_alert_circle),
                    contentDescription =
                        stringResource(CoreR.string.pvr_queue_manual_import_action),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            IconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_trash),
                    contentDescription = stringResource(CoreR.string.pvr_queue_remove_title),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * Confirmation for removing a Sonarr/Radarr queue entry, with the two flags their queue-delete API
 * offers. "Remove from download client" defaults to on (matching the services' own web UI);
 * blocklisting is opt-in for the "this release is broken, grab another" case.
 */
@Composable
private fun RemovePvrQueueItemDialog(
    title: String,
    onConfirm: (removeFromClient: Boolean, blocklist: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var removeFromClient by remember { mutableStateOf(true) }
    var blocklist by remember { mutableStateOf(false) }

    AlertDialog(
        title = { Text(text = stringResource(CoreR.string.pvr_queue_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small)) {
                Text(text = stringResource(CoreR.string.pvr_queue_remove_message, title))
                ToggleOptionRow(
                    checked = removeFromClient,
                    label = stringResource(CoreR.string.pvr_queue_remove_from_client),
                    onToggle = { removeFromClient = it },
                )
                ToggleOptionRow(
                    checked = blocklist,
                    label = stringResource(CoreR.string.pvr_queue_blocklist),
                    onToggle = { blocklist = it },
                )
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(removeFromClient, blocklist) }) {
                Text(
                    text = stringResource(CoreR.string.remove),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(CoreR.string.cancel)) }
        },
    )
}

/** Bulk version of [RemovePvrQueueItemDialog], for "clear all pending downloads". */
@Composable
private fun RemoveSelectedPvrQueueItemsDialog(
    count: Int,
    onConfirm: (removeFromClient: Boolean, blocklist: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var removeFromClient by remember { mutableStateOf(true) }
    var blocklist by remember { mutableStateOf(false) }

    AlertDialog(
        title = { Text(text = stringResource(CoreR.string.pvr_queue_remove_selected_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small)) {
                Text(text = stringResource(CoreR.string.pvr_queue_remove_selected_message, count))
                ToggleOptionRow(
                    checked = removeFromClient,
                    label = stringResource(CoreR.string.pvr_queue_remove_from_client),
                    onToggle = { removeFromClient = it },
                )
                ToggleOptionRow(
                    checked = blocklist,
                    label = stringResource(CoreR.string.pvr_queue_blocklist),
                    onToggle = { blocklist = it },
                )
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(removeFromClient, blocklist) }) {
                Text(
                    text = stringResource(CoreR.string.remove),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(CoreR.string.cancel)) }
        },
    )
}

@Composable
private fun SwipeToDeleteContainer(
    enabled: Boolean,
    onSwipeDeleteRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val maxSwipePx = with(density) { 96.dp.toPx() }
    val thresholdPx = maxSwipePx / 2f

    Box(modifier = Modifier.fillMaxWidth()) {
        // Only visible while the row is dragged aside (the content on top is opaque) - a filled
        // error-colored strip makes it obvious the gesture deletes, not just a stray trash icon.
        Box(
            modifier =
                Modifier.matchParentSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = MaterialTheme.spacings.default),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_trash),
                contentDescription = stringResource(CoreR.string.delete_download),
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        Box(
            modifier =
                Modifier.offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .background(MaterialTheme.colorScheme.background)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state =
                            rememberDraggableState { delta ->
                                scope.launch {
                                    offsetX.snapTo(
                                        (offsetX.value + delta).coerceIn(-maxSwipePx, 0f)
                                    )
                                }
                            },
                        onDragStopped = {
                            if (offsetX.value < -thresholdPx) {
                                onSwipeDeleteRequest()
                            }
                            scope.launch { offsetX.animateTo(0f) }
                        },
                    )
        ) {
            content()
        }
    }
}

/**
 * Confirmation for migrating the current selection to another storage volume. Usually a plain
 * confirmation - the selection normally lives entirely on one volume, so there's exactly one
 * sensible destination (the other one), which is never offered as its own destination. But when the
 * selection is already split across more than one volume, either direction is a legitimate choice
 * (e.g. consolidate onto internal vs. onto external), so this lets the user pick - and reacts live
 * to that choice, since which sources actually need to move (and how many/how big) depends on which
 * volume is already "home" for a given item.
 */
@Composable
private fun MigrateDownloadsDialog(
    selectedSources: List<JollyfinSource>,
    deviceStorages: List<DeviceStorageStats>,
    onConfirm: (toStorageIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val presentIndices =
        remember(selectedSources, deviceStorages) {
            deviceStorages.indices.filter { index ->
                selectedSources.any { it.path.startsWith(deviceStorages[index].path) }
            }
        }
    val isMixed = presentIndices.size > 1

    var selectedTargetIndex by
        remember(selectedSources, deviceStorages) {
            // Default to a volume the selection isn't already entirely on, so there's actually
            // something to move - the common case (selection lives on one volume) must default
            // to the *other* one, not to itself (which would make every item a no-op and leave
            // nothing to migrate). Only once every volume already holds part of the selection
            // (a genuinely mixed pick spanning all of them) does "most of the selection" become
            // the sensible default, since every choice then moves something regardless - and
            // picking the majority's volume moves the fewest items.
            val absentIndices = deviceStorages.indices.filterNot { it in presentIndices }
            mutableStateOf(
                absentIndices.firstOrNull()
                    ?: deviceStorages.indices.maxByOrNull { index ->
                        selectedSources.count { it.path.startsWith(deviceStorages[index].path) }
                    }
                    ?: 0
            )
        }

    val toStorage = deviceStorages[selectedTargetIndex]
    val toLabel =
        stringResource(if (toStorage.isRemovable) CoreR.string.external else CoreR.string.internal)
    val fromIndex =
        deviceStorages.indices.firstOrNull { it != selectedTargetIndex } ?: selectedTargetIndex
    val fromLabel =
        stringResource(
            if (deviceStorages[fromIndex].isRemovable) CoreR.string.external
            else CoreR.string.internal
        )

    // Only sources not already on the destination actually move - with a mixed selection,
    // switching the destination changes which items those are, hence the count/size below.
    val toMoveSources =
        remember(selectedSources, selectedTargetIndex, deviceStorages) {
            selectedSources.filterNot { it.path.startsWith(toStorage.path) }
        }
    val itemCount = toMoveSources.size
    val sizeBytes = toMoveSources.sumOf { it.size }

    val toUsedBytes = (toStorage.totalBytes - toStorage.availableBytes).coerceAtLeast(0L)
    // What the destination will look like right after the move, not just its usage today - the
    // whole point of a preview here is showing the impact of the move before committing to it.
    val projectedUsedBytes = (toUsedBytes + sizeBytes).coerceAtMost(toStorage.totalBytes)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_arrow_right_left),
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = stringResource(CoreR.string.migrate_storage_title))
            }
        },
        text = {
            Column {
                if (isMixed) {
                    Text(
                        text = stringResource(CoreR.string.migrate_storage_choose_destination),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                    deviceStorages.forEachIndexed { index, storage ->
                        val label =
                            stringResource(
                                if (storage.isRemovable) CoreR.string.external
                                else CoreR.string.internal
                            )
                        Row(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .clickable { selectedTargetIndex = index }
                                    .padding(vertical = MaterialTheme.spacings.extraSmall),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = index == selectedTargetIndex,
                                onClick = { selectedTargetIndex = index },
                            )
                            Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                            Text(text = label)
                        }
                    }
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.default))
                }
                if (itemCount > 0) {
                    Text(
                        text =
                            stringResource(
                                CoreR.string.migrate_storage_message,
                                itemCount,
                                formatBinaryFileSize(sizeBytes),
                                fromLabel,
                                toLabel,
                            )
                    )
                } else {
                    Text(
                        text =
                            stringResource(CoreR.string.migrate_storage_nothing_to_move, toLabel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.default))
                StorageUsageBar(
                    iconRes =
                        if (toStorage.isRemovable) CoreR.drawable.ic_sd_card
                        else CoreR.drawable.ic_smartphone,
                    label = toLabel,
                    usedBytes = projectedUsedBytes,
                    totalBytes = toStorage.totalBytes,
                    highlightBytes = sizeBytes.coerceAtMost(projectedUsedBytes),
                    highlightCaption =
                        if (sizeBytes > 0) {
                            stringResource(
                                CoreR.string.migrate_storage_incoming_caption,
                                formatBinaryFileSize(sizeBytes),
                            )
                        } else {
                            null
                        },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedTargetIndex) }, enabled = itemCount > 0) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_arrow_right_left),
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = stringResource(CoreR.string.move))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(painter = painterResource(CoreR.drawable.ic_x), contentDescription = null)
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = stringResource(CoreR.string.cancel))
            }
        },
    )
}

/**
 * Confirmation for deleting downloaded files from this device - one item (swipe/overflow), a whole
 * show, or the current selection. [itemTitle]/[path] only apply to the single-item case; the size
 * is phrased as what the user gets back ("Frees up …") rather than as a bare number.
 */
@Composable
private fun DeleteDownloadsDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    itemTitle: String? = null,
    path: String? = null,
    sizeBytes: Long? = null,
) {
    AlertDialog(
        // Not AlertDialog's own `icon` slot - Material3 always renders that centered *above* the
        // title, not inline with it. Building the title as an icon+text Row instead keeps them on
        // the same line.
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_trash),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = title)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small)) {
                if (itemTitle != null) {
                    Text(text = itemTitle, style = MaterialTheme.typography.titleSmall)
                }
                Text(text = message)
                if (sizeBytes != null && sizeBytes > 0) {
                    Text(
                        text =
                            stringResource(
                                CoreR.string.delete_download_frees_space,
                                formatBinaryFileSize(sizeBytes),
                            ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (path != null) {
                    Text(
                        text = path,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_trash),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(
                    text = stringResource(CoreR.string.delete_download),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Icon(painter = painterResource(CoreR.drawable.ic_x), contentDescription = null)
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = stringResource(CoreR.string.cancel))
            }
        },
    )
}

/**
 * Confirmation for cancelling an in-progress download - unlike pausing, cancelling deletes the
 * partial file, so the bytes already transferred are lost.
 */
@Composable
private fun CancelDownloadDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_x),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.width(MaterialTheme.spacings.small))
                Text(text = stringResource(CoreR.string.cancel_download_title))
            }
        },
        text = { Text(text = stringResource(CoreR.string.cancel_download_partial_message, title)) },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(CoreR.string.download_action_cancel),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(CoreR.string.keep_downloading))
            }
        },
    )
}

@Composable
private fun DeleteMenuItem(text: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text = text, color = MaterialTheme.colorScheme.error) },
        leadingIcon = {
            Icon(
                painter = painterResource(CoreR.drawable.ic_trash),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        onClick = onClick,
    )
}

/** Top bar title while selecting: "3 selected", plus the selection's size when known. */
@Composable
private fun SelectionTitle(count: Int, sizeBytes: Long = 0L) {
    Column {
        Text(
            text = pluralStringResource(CoreR.plurals.downloads_selected_count, count, count),
            style = MaterialTheme.typography.titleLarge,
        )
        if (sizeBytes > 0) {
            Text(
                text = formatBinaryFileSize(sizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Horizontal inset shared by every Card in the list, so cards don't run into the screen edge/nav
 * rail. Together with the cards' own [MaterialTheme.spacings.medium] inner padding it adds up to
 * the plain rows' [MaterialTheme.spacings.default] padding, keeping card and row content aligned.
 */
@Composable private fun Modifier.cardMargin(): Modifier = padding(horizontal = 12.dp)

/**
 * A [Card] for sticky headers: the inset around it is filled with the screen background, otherwise
 * rows scrolling underneath a pinned header would show through the margins.
 */
@Composable
private fun StickyCard(content: @Composable () -> Unit) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .cardMargin()
                .padding(vertical = MaterialTheme.spacings.extraSmall)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) { content() }
    }
}

private val dummyPvrQueueGroups =
    listOf(
        PvrQueueGroup(
            source = PvrSource.SONARR,
            items =
                listOf(
                    PvrQueueUiItem(
                        itemId = dummyEpisode.id,
                        title =
                            "${dummyEpisode.seriesName} - S${dummyEpisode.parentIndexNumber}E${dummyEpisode.indexNumber}",
                        item = dummyEpisode,
                        status = dummyQueueStatus,
                    ),
                    PvrQueueUiItem(
                        itemId = null,
                        title = "Some Unsynced Show - S01E02",
                        item = null,
                        status =
                            dummyQueueStatus.copy(status = QueueItemStatus.QUEUED, percent = -1),
                    ),
                ),
        ),
        PvrQueueGroup(
            source = PvrSource.RADARR,
            items =
                listOf(
                    PvrQueueUiItem(
                        itemId = dummyMovie.id,
                        title = dummyMovie.name,
                        item = dummyMovie,
                        status =
                            dummyQueueStatus.copy(
                                source = PvrSource.RADARR,
                                status = QueueItemStatus.WARNING,
                                errorMessage = "Sample import warning",
                            ),
                    )
                ),
        ),
    )

@PreviewScreenSizes
@Composable
private fun DownloadsScreenLayoutPreview() {
    JollyfinTheme {
        DownloadsScreenLayout(
            state =
                DownloadsState(
                    movies = listOf(dummyMovie),
                    showGroups =
                        listOf(
                            DownloadShowGroup(
                                seriesId = dummyEpisode.seriesId,
                                seriesName = dummyEpisode.seriesName,
                                episodes = listOf(dummyEpisode),
                            )
                        ),
                    pvrQueueGroups = dummyPvrQueueGroups,
                )
        )
    }
}

@PreviewScreenSizes
@Composable
private fun DownloadsScreenLayoutEmptyPreview() {
    JollyfinTheme { DownloadsScreenLayout(state = DownloadsState()) }
}

private fun PvrSource.toPvrService(): PvrService =
    when (this) {
        PvrSource.SONARR -> PvrService.SONARR
        PvrSource.RADARR -> PvrService.RADARR
    }

@Composable
private fun ListHeading(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleLarge,
        modifier =
            Modifier.padding(start = SIDE_PADDING, end = SIDE_PADDING, top = 18.dp, bottom = 4.dp)
                .semantics { heading() },
    )
}

/** What a finished download still has to offer, and when it goes away by itself. */
@Composable
private fun readyText(item: JollyfinItem, deletionDue: LocalDateTime?): String {
    val minutes = item.minutesLeft?.let { durationText(it) }
    return when {
        deletionDue != null -> {
            val days = ChronoUnit.DAYS.between(LocalDate.now(), deletionDue.toLocalDate()).toInt()
            when {
                days <= 0 -> stringResource(CoreR.string.download_leaves_today)
                days == 1 -> stringResource(CoreR.string.download_leaves_tomorrow)
                else -> pluralStringResource(CoreR.plurals.download_leaves_days, days, days)
            }
        }
        item.isStarted && minutes != null -> stringResource(CoreR.string.time_left, minutes)
        item.played -> stringResource(CoreR.string.download_watched)
        else -> minutes ?: formatBinaryFileSize(item.sources.sumOf { it.size })
    }
}

/** How much room the downloads take, and how much is left, per storage volume. */
@Composable
private fun DownloadsStorage(
    content: DownloadsContent,
    deviceStorages: List<DeviceStorageStats>,
) {
    Column(
        modifier =
            Modifier.padding(start = SIDE_PADDING, end = SIDE_PADDING, top = 6.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        deviceStorages.forEach { device ->
            val (ready, coming) = content.bytesOn(device.path)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deviceStorages.size > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter =
                                painterResource(
                                    if (device.isRemovable) CoreR.drawable.ic_sd_card
                                    else CoreR.drawable.ic_smartphone
                                ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text =
                                stringResource(
                                    if (device.isRemovable) CoreR.string.external
                                    else CoreR.string.internal
                                ),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.surfaceBright),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    listOf(
                            ready to MaterialTheme.colorScheme.primary,
                            coming to MaterialTheme.colorScheme.tertiaryContainer,
                            device.availableBytes to MaterialTheme.colorScheme.outlineVariant,
                        )
                        .filter { (bytes, _) -> bytes > 0 }
                        .forEach { (bytes, color) ->
                            Box(Modifier.weight(bytes.toFloat()).fillMaxHeight().background(color))
                        }
                }
                Text(
                    text =
                        listOfNotNull(
                                ready
                                    .takeIf { it > 0 }
                                    ?.let {
                                        stringResource(
                                            CoreR.string.storage_ready,
                                            formatBinaryFileSize(it),
                                        )
                                    },
                                coming
                                    .takeIf { it > 0 }
                                    ?.let {
                                        stringResource(
                                            CoreR.string.storage_on_the_way,
                                            formatBinaryFileSize(it),
                                        )
                                    },
                                stringResource(
                                    CoreR.string.storage_free,
                                    formatBinaryFileSize(device.availableBytes),
                                ),
                            )
                            .joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Downloads that wait for a network the settings allow, and the way around that. */
@Composable
private fun WaitingCard(
    waiting: List<ActiveDownload>,
    hasConnection: Boolean,
    onGetNowClick: () -> Unit,
) {
    val bytesLeft = waiting.map { it.bytesLeft }
    Card(
        modifier =
            Modifier.fillMaxWidth().padding(start = SIDE_PADDING, end = SIDE_PADDING, top = 14.dp),
        shape = MaterialTheme.shapes.medium,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text =
                        pluralStringResource(
                            if (hasConnection) CoreR.plurals.downloads_wait_wifi
                            else CoreR.plurals.downloads_wait_connection,
                            waiting.size,
                            waiting.size,
                        ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text =
                        when {
                            !hasConnection ->
                                stringResource(CoreR.string.downloads_wait_connection_text)
                            bytesLeft.any { it == null } ->
                                stringResource(CoreR.string.downloads_would_use_mobile_unknown)
                            else ->
                                stringResource(
                                    CoreR.string.downloads_would_use_mobile,
                                    formatBinaryFileSize(bytesLeft.sumOf { it ?: 0L }),
                                )
                        },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (hasConnection) {
                TextButton(
                    onClick = onGetNowClick,
                    colors =
                        ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        ),
                ) {
                    ButtonContent(
                        icon = CoreR.drawable.ic_download,
                        text = stringResource(CoreR.string.action_get_now),
                    )
                }
            }
        }
    }
}

/** Everything that acts on the whole page. */
@Composable
private fun DownloadsMenu(
    state: DownloadsState,
    onPauseAllClick: () -> Unit,
    onResumeAllClick: () -> Unit,
    onSelectAllClick: () -> Unit,
    onDeleteAllClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val allPaused =
        state.downloadProgress.values.all {
            it.status == DownloadManager.STATUS_PAUSED ||
                it.status == DownloadProgress.STATUS_AWAITING_FOREGROUND
        }
    val entry: @Composable (Int, Int, () -> Unit) -> Unit = { icon, text, onClick ->
        DropdownMenuItem(
            text = { Text(stringResource(text)) },
            leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null) },
            onClick = {
                expanded = false
                onClick()
            },
        )
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_more_vertical),
                contentDescription = stringResource(CoreR.string.more_options),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (state.downloadProgress.isNotEmpty()) {
                if (allPaused) {
                    entry(
                        CoreR.drawable.ic_play,
                        CoreR.string.resume_all_downloads,
                        onResumeAllClick,
                    )
                } else {
                    entry(
                        CoreR.drawable.ic_pause,
                        CoreR.string.pause_all_downloads,
                        onPauseAllClick,
                    )
                }
            }
            if (!state.isEmpty) {
                entry(CoreR.drawable.ic_check, CoreR.string.downloads_select_all, onSelectAllClick)
                entry(CoreR.drawable.ic_trash, CoreR.string.clear_all_downloads, onDeleteAllClick)
            }
            entry(CoreR.drawable.ic_settings, CoreR.string.download_settings, onSettingsClick)
        }
    }
}

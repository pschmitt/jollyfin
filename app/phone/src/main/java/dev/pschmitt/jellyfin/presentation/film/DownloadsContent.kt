package dev.pschmitt.jellyfin.presentation.film

import android.app.DownloadManager
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsState
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinSourceType
import dev.pschmitt.jellyfin.utils.DownloadProgress
import dev.pschmitt.jellyfin.utils.isStarted
import java.util.UUID

internal data class ActiveDownload(val item: JollyfinItem, val progress: DownloadProgress) {
    /** What still has to be transferred, or null while the size isn't known. */
    val bytesLeft: Long?
        get() =
            (progress.totalBytes - progress.downloadedBytes).takeIf {
                progress.totalBytes > 0 && it >= 0
            }
}

/** A film on its own, or the finished episodes of one series. */
internal data class ReadyGroup(val id: UUID, val title: String, val items: List<JollyfinItem>)

/** The "On this phone" page, sorted by what the user can do with it. */
internal data class DownloadsContent(
    val onTheWay: List<ActiveDownload>,
    val ready: List<ReadyGroup>,
) {
    val waiting: List<ActiveDownload> = onTheWay.filter {
        it.progress.status == DownloadProgress.STATUS_AWAITING_NETWORK
    }

    /** Bytes on the volume at [path]: finished downloads, and what is still to come. */
    fun bytesOn(path: String): Pair<Long, Long> {
        val readyBytes =
            ready
                .flatMap { it.items }
                .mapNotNull { it.localSource }
                .filter { it.path.startsWith(path) }
                .sumOf { it.size }
        val comingBytes =
            onTheWay
                .filter { it.item.localSource?.path?.startsWith(path) == true }
                .sumOf { it.bytesLeft ?: 0L }
        return readyBytes to comingBytes
    }
}

private val JollyfinItem.localSource
    get() = sources.firstOrNull { it.type == JollyfinSourceType.LOCAL }

internal fun DownloadsState.toContent(): DownloadsContent {
    fun JollyfinItem.active(): DownloadProgress? =
        downloadProgress[id]?.takeIf { it.status != DownloadManager.STATUS_SUCCESSFUL }

    val all: List<JollyfinItem> = movies + showGroups.flatMap { it.episodes }
    val ready =
        movies.filter { it.active() == null }.map { ReadyGroup(it.id, it.name, listOf(it)) } +
            showGroups.mapNotNull { group ->
                group.episodes
                    .filter { it.active() == null }
                    .takeIf { it.isNotEmpty() }
                    ?.let { ReadyGroup(group.seriesId, group.seriesName, it) }
            }
    return DownloadsContent(
        onTheWay = all.mapNotNull { item -> item.active()?.let { ActiveDownload(item, it) } },
        ready =
            ready.sortedWith(
                compareBy(
                    { group ->
                        when {
                            group.items.any { it.isStarted } -> 0
                            group.items.any { !it.played } -> 1
                            else -> 2
                        }
                    },
                    { it.title.lowercase() },
                )
            ),
    )
}

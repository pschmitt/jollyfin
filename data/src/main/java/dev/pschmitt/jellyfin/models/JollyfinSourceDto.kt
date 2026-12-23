package dev.pschmitt.jellyfin.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "sources")
data class JollyfinSourceDto(
    @PrimaryKey val id: String,
    val itemId: UUID,
    val name: String,
    val type: JollyfinSourceType,
    val path: String,
    val downloadId: Long? = null,
    // SHA-256 hex digest computed once the download finishes, used to detect corruption after a
    // storage move (see DownloaderImpl.moveFile). Null for remote sources and for local sources
    // downloaded before this field existed.
    val checksum: String? = null,
    // True while this download was cancelled by BatterySaverReceiver rather than by the user, so
    // it's the one resumed once battery saver turns back off - see
    // DownloaderImpl.pauseAllForBatterySaver/resumeBatterySaverPausedDownloads.
    @ColumnInfo(defaultValue = "0") val pausedByBatterySaver: Boolean = false,
    // True while the user paused this download, so opening the app doesn't resume it - see
    // DownloaderImpl.pauseDownload/reconcilePendingDownloads.
    @ColumnInfo(defaultValue = "0") val pausedByUser: Boolean = false,
    // User-set "keep" pin - excludes this download from AutoDeleteWatchedWorker even once it's
    // watched and past the configured threshold. See JollyfinEpisode.isMarkedForAutoDeletion.
    @ColumnInfo(defaultValue = "0") val excludeFromAutoDelete: Boolean = false,
)

/** Whether this is an unfinished download that nobody paused. */
fun JollyfinSourceDto.resumesOnItsOwn(): Boolean =
    path.endsWith(".download") && !pausedByUser && !pausedByBatterySaver

fun JollyfinSource.toJollyfinSourceDto(itemId: UUID, path: String): JollyfinSourceDto {
    return JollyfinSourceDto(
        id = id,
        itemId = itemId,
        name = name,
        type = JollyfinSourceType.LOCAL,
        path = path,
    )
}

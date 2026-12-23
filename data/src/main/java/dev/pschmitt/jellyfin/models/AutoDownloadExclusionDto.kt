package dev.pschmitt.jellyfin.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * An episode whose download was deleted: auto-download rules leave it alone until it is downloaded
 * again by hand or a rule for its show is set up anew.
 */
@Entity(tableName = "autoDownloadExclusions")
data class AutoDownloadExclusionDto(
    @PrimaryKey val episodeId: UUID,
    val seriesId: UUID,
    val seasonId: UUID,
)

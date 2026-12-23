package dev.pschmitt.jellyfin.work

import dev.pschmitt.jellyfin.settings.domain.AppPreferences

/** The periodic background jobs whose schedule depends on a setting. */
enum class PeriodicJob {
    AUTO_DOWNLOAD,
    PENDING_DOWNLOADS,
    AUTO_DELETE_WATCHED,
    NEW_ITEM_NOTIFICATIONS,
    QUEUE_STATUS;

    companion object {
        /** The jobs to schedule anew after the preference stored as [key] changed. */
        fun affectedBy(key: String?, appPreferences: AppPreferences): Set<PeriodicJob> =
            when (key) {
                appPreferences.autoDownloadCheckIntervalMinutes.backendName ->
                    setOf(AUTO_DOWNLOAD, PENDING_DOWNLOADS, AUTO_DELETE_WATCHED)
                appPreferences.autoDeleteWatched.backendName -> setOf(AUTO_DELETE_WATCHED)
                appPreferences.newItemNotificationsEnabled.backendName,
                appPreferences.newItemNotificationsCheckIntervalMinutes.backendName ->
                    setOf(NEW_ITEM_NOTIFICATIONS)
                appPreferences.pvrPollIntervalMinutes.backendName -> setOf(QUEUE_STATUS)
                else -> emptySet()
            }
    }
}

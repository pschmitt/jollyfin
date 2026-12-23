package dev.pschmitt.jellyfin.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Queues [SyncWorker] whenever playback progress, a played mark or a favorite could not be sent to
 * the server. The job waits for a network, so nothing has to be reopened to get it out.
 */
object UserDataSyncScheduler {
    private const val UNIQUE_WORK_NAME = "syncUserData"

    // Offline playback changes its position every few seconds: collect those into one run.
    private const val COLLECT_SECONDS = 30L

    fun start(context: Context, database: ServerDatabaseDao, scope: CoroutineScope) {
        scope.launch {
            database.getLatestUnsyncedChangeFlow().filterNotNull().conflate().collect {
                enqueue(context)
                delay(TimeUnit.SECONDS.toMillis(COLLECT_SECONDS))
            }
        }
    }

    private fun enqueue(context: Context) {
        val request =
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setInitialDelay(COLLECT_SECONDS, TimeUnit.SECONDS)
                .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }
}

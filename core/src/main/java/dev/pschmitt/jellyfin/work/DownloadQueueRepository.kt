package dev.pschmitt.jellyfin.work

import android.app.DownloadManager
import dev.pschmitt.jellyfin.utils.DownloadProgress
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Everything [VideoDownloadService] needs to transfer a single source. */
data class VideoDownloadRequest(
    val downloadId: Long,
    val sourceId: String,
    val sourceUrl: String,
    val destinationPath: String,
    val finalPath: String,
    val expectedSize: Long,
    val itemName: String,
    /** Header for the request to [sourceUrl], if the server needs one. */
    val authorization: String? = null,
) {
    // Keeps the credential out of logs.
    override fun toString() = "VideoDownloadRequest(source $sourceId)"
}

/**
 * In-memory coordination point between [dev.pschmitt.jellyfin.utils.DownloaderImpl] (UI-facing
 * enqueue/cancel/progress calls) and [VideoDownloadService] (the actual transfer), replacing
 * WorkManager's WorkInfo/unique-work-name bookkeeping for video downloads specifically.
 *
 * WorkManager's own background rescheduling (retry backoff, PACKAGE_REPLACED, boot) is itself an
 * unpredictable-foreground-eligibility trigger - a worker retrying at 3am while the app is
 * backgrounded hits the exact same `ForegroundServiceStartNotAllowedException` as a cold start
 * would. This repository has no persistence of its own by design: the `sources` Room table (path
 * ending ".download") is what survives process death; [VideoDownloadService] and
 * [dev.pschmitt.jellyfin.utils.Downloader.reconcilePendingDownloads] re-derive pending requests
 * from that table and re-[enqueue] them here, only from moments guaranteed to be
 * foreground-eligible.
 */
@Singleton
class DownloadQueueRepository @Inject constructor() {
    private val requests = ConcurrentHashMap<String, VideoDownloadRequest>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val anyNetwork = MutableStateFlow<Set<String>>(emptySet())
    private val progress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    fun enqueue(request: VideoDownloadRequest) {
        requests[request.sourceId] = request
        // Already being worked on (e.g. waiting for the network): its status stays the real one.
        if (hasActiveJob(request.sourceId)) return
        setProgress(request.sourceId, DownloadProgress(status = DownloadManager.STATUS_PENDING))
    }

    fun pendingRequest(sourceId: String): VideoDownloadRequest? = requests[sourceId]

    /**
     * Requests that don't yet have a job tracked for them - what a (re)starting service should pick
     * up.
     */
    fun unclaimedRequests(): List<VideoDownloadRequest> =
        requests.values.filter { jobs[it.sourceId]?.isActive != true }

    fun trackJob(sourceId: String, job: Job) {
        jobs[sourceId] = job
    }

    fun hasActiveJob(sourceId: String): Boolean = jobs[sourceId]?.isActive == true

    fun hasWork(): Boolean = requests.isNotEmpty()

    fun pendingSourceIds(): List<String> = requests.keys.toList()

    /** Whether the user started [sourceId] explicitly despite the network settings. */
    fun ignoresNetworkSettings(sourceId: String): Flow<Boolean> = anyNetwork.map {
        sourceId in it
    }

    /**
     * Lets a download that waits for an allowed network use the current one, until it ends or is
     * paused. Returns false, changing nothing, if [sourceId] isn't waiting for the network.
     */
    fun startOnAnyNetwork(sourceId: String): Boolean {
        val waiting = progress.value[sourceId]?.status == DownloadProgress.STATUS_AWAITING_NETWORK
        if (waiting) anyNetwork.update { it + sourceId }
        return waiting
    }

    /**
     * Used by pause/cancel - stops the transfer coroutine (if any) and drops the pending request.
     */
    fun cancel(sourceId: String, pausedByBatterySaver: Boolean = false) {
        jobs.remove(sourceId)?.cancel()
        forget(sourceId)
        // The partial file stays, so how far the transfer got stays true as well - except while
        // verifying, which counts hashed bytes instead.
        val last =
            progress.value[sourceId]?.takeIf { it.status != DownloadProgress.STATUS_VERIFYING }
        setProgress(
            sourceId,
            DownloadProgress(
                status = DownloadManager.STATUS_PAUSED,
                percent = last?.percent ?: -1,
                downloadedBytes = last?.downloadedBytes ?: 0L,
                totalBytes = last?.totalBytes ?: 0L,
                pausedByBatterySaver = pausedByBatterySaver,
            ),
        )
    }

    fun markFailed(sourceId: String) {
        jobs.remove(sourceId)
        forget(sourceId)
        setProgress(sourceId, DownloadProgress(status = DownloadManager.STATUS_FAILED))
    }

    fun markSucceeded(sourceId: String) {
        jobs.remove(sourceId)
        forget(sourceId)
        setProgress(
            sourceId,
            DownloadProgress(status = DownloadManager.STATUS_SUCCESSFUL, percent = 100),
        )
    }

    /**
     * The service couldn't get itself promoted to a foreground service right now (app is fully
     * backgrounded and there's no already-running instance to hand this off to) - leaves the
     * request pending so it resumes automatically the next time the app is foregrounded or the API
     * 34+ user-initiated job wakes us, but tells the UI to stop implying it's about to start.
     */
    fun markAwaitingForeground(sourceIds: Collection<String>) {
        sourceIds.forEach {
            setProgress(it, DownloadProgress(status = DownloadProgress.STATUS_AWAITING_FOREGROUND))
        }
    }

    private fun forget(sourceId: String) {
        requests.remove(sourceId)
        anyNetwork.update { it - sourceId }
    }

    /**
     * What the transfer reports. A cancelled one can still report once before it stops, which must
     * not replace the paused status: its request is gone by then.
     */
    fun updateProgress(sourceId: String, value: DownloadProgress) {
        progress.update { if (requests.containsKey(sourceId)) it + (sourceId to value) else it }
    }

    fun progressFlow(sourceId: String): Flow<DownloadProgress> = progress.map {
        it[sourceId] ?: DownloadProgress(status = DownloadManager.STATUS_PAUSED)
    }

    /**
     * How far a paused download got before the app was closed. Changes nothing if its status is
     * already known better, e.g. because it goes on by now.
     */
    fun restorePaused(sourceId: String, value: DownloadProgress) {
        progress.update { all ->
            val current = all[sourceId]
            val unknown =
                current == null ||
                    (current.status == DownloadManager.STATUS_PAUSED && current.totalBytes <= 0)
            if (unknown) all + (sourceId to value) else all
        }
    }

    fun knowsSize(sourceId: String): Boolean = (progress.value[sourceId]?.totalBytes ?: 0L) > 0

    private fun setProgress(sourceId: String, value: DownloadProgress) {
        progress.update { it + (sourceId to value) }
    }
}

package dev.pschmitt.jellyfin.api.pvr

import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Thin client for a single Radarr instance. Cheap to construct per-call - [baseUrl] and [apiKey]
 * are resolved by the caller (typically from [dev.pschmitt.jellyfin.security.SecureCredentialStore]
 * and the Radarr settings) rather than injected as a Hilt singleton, since the user can reconfigure
 * either at runtime. Only a single Radarr instance is supported, matching the app's existing
 * single-Jellyfin-server assumption.
 */
class RadarrApi(private val baseUrl: String, private val apiKey: String) {
    private val client by lazy { PvrHttpClient.create(apiKey, PvrService.RADARR) }

    suspend fun getMovie(): List<RadarrMovie> =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "movie")
            json.decodeFromString<List<RadarrMovie>>(execute(url))
        }

    /** The configured movies storage location(s) - see [PvrRootFolderDto]. */
    suspend fun getRootFolders(): List<PvrRootFolderDto> =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "rootfolder")
            json.decodeFromString<List<PvrRootFolderDto>>(execute(url))
        }

    /** Free/total space per mount point Radarr's host can see - see [PvrDiskSpaceDto]. */
    suspend fun getDiskSpace(): List<PvrDiskSpaceDto> =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "diskspace")
            json.decodeFromString<List<PvrDiskSpaceDto>>(execute(url))
        }

    suspend fun getQueue(): List<RadarrQueueItem> =
        withContext(Dispatchers.IO) {
            // Radarr paginates the queue endpoint (default page size 10-20); requesting a large
            // pageSize is the standard workaround to get everything in a single call rather than
            // looping through pages.
            val url = buildUrl("api", "v3", "queue", queryParams = mapOf("pageSize" to "250"))
            val response = json.decodeFromString<RadarrQueueResponse>(execute(url))
            response.records
        }

    suspend fun getCalendar(start: LocalDate, end: LocalDate): List<RadarrCalendarEntry> =
        withContext(Dispatchers.IO) {
            // Radarr's calendar entries are full movie objects (tmdbId already present per
            // entry), so no separate getMovie() call/join is needed, unlike getQueue(). Radarr has
            // no includeSeries-style flag to pass here. LocalDate.toString() already produces the
            // YYYY-MM-DD format this endpoint expects.
            val url =
                buildUrl(
                    "api",
                    "v3",
                    "calendar",
                    queryParams = mapOf("start" to start.toString(), "end" to end.toString()),
                )
            json.decodeFromString<List<RadarrCalendarEntry>>(execute(url))
        }

    /**
     * Triggers an automatic search - Radarr picks and grabs the best release itself. Returns the
     * queued command's id (see [getCommandStatus]), not the result - Radarr answers this as soon as
     * the command is queued, well before the search itself finishes.
     */
    suspend fun searchMovie(movieId: Int): Int =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "command")
            val body =
                json.encodeToString(
                    RadarrCommandRequest(name = "MoviesSearch", movieIds = listOf(movieId))
                )
            json.decodeFromString<PvrCommandResponse>(execute(url, body)).id
        }

    /**
     * Current status ("queued"/"started"/"completed"/"failed"/...) of a command started via
     * [searchMovie].
     */
    suspend fun getCommandStatus(commandId: Int): PvrCommandResponse =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "command", commandId.toString())
            json.decodeFromString<PvrCommandResponse>(execute(url))
        }

    /** Single-movie lookup, e.g. for a human-readable notification title. */
    suspend fun getMovieById(movieId: Int): RadarrMovie =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "movie", movieId.toString())
            json.decodeFromString<RadarrMovie>(execute(url))
        }

    /**
     * Lists candidate releases for a movie (interactive/manual search), without grabbing any.
     * Radarr answers this synchronously only once it has polled every enabled indexer (directly or
     * via Prowlarr), which can comfortably exceed the default read timeout when an indexer is slow
     * - so this call gets a longer, dedicated timeout rather than the shared default.
     *   [readTimeoutMs] comes from `AppPreferences.pvrSearchTimeout` (Settings > Network), since
     *   how long is reasonable to wait depends entirely on the user's indexers.
     */
    suspend fun getReleases(movieId: Int, readTimeoutMs: Long): List<PvrRelease> =
        withContext(Dispatchers.IO) {
            val url =
                buildUrl(
                    "api",
                    "v3",
                    "release",
                    queryParams = mapOf("movieId" to movieId.toString()),
                )
            json.decodeFromString<List<PvrRelease>>(execute(url, readTimeoutMs = readTimeoutMs))
        }

    /** Grabs a specific release returned by [getReleases]. */
    suspend fun grabRelease(guid: String, indexerId: Int): Unit =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "release")
            val body =
                json.encodeToString(PvrGrabReleaseRequest(guid = guid, indexerId = indexerId))
            execute(url, body)
        }

    /**
     * Deletes a movie from Radarr. [deleteFiles] also removes the movie file from disk (the caller
     * is responsible for making sure Jellyfin's own copy is gone first, otherwise this would delete
     * a file Jellyfin still thinks it owns); [addImportExclusion] stops Radarr's import lists from
     * re-adding the movie on their next sync (the same protection a plain delete already gets
     * against a *manual* re-add, extended to automated ones).
     */
    suspend fun deleteMovie(movieId: Int, deleteFiles: Boolean, addImportExclusion: Boolean): Unit =
        withContext(Dispatchers.IO) {
            val url =
                buildUrl(
                    "api",
                    "v3",
                    "movie",
                    movieId.toString(),
                    queryParams =
                        mapOf(
                            "deleteFiles" to deleteFiles.toString(),
                            "addImportExclusion" to addImportExclusion.toString(),
                        ),
                )
            execute(url, delete = true)
        }

    /**
     * Removes a queue item. [removeFromClient] also deletes the download (and its data) in the
     * download client; [blocklist] prevents Radarr from grabbing the same release again. There is
     * deliberately no "pause": the v3 API exposes none - pausing lives in the download client.
     */
    suspend fun deleteQueueItem(
        queueItemId: Int,
        removeFromClient: Boolean,
        blocklist: Boolean,
    ): Unit =
        withContext(Dispatchers.IO) {
            val url =
                buildUrl(
                    "api",
                    "v3",
                    "queue",
                    queueItemId.toString(),
                    queryParams =
                        mapOf(
                            "removeFromClient" to removeFromClient.toString(),
                            "blocklist" to blocklist.toString(),
                        ),
                )
            execute(url, delete = true)
        }

    /**
     * Candidate files for a download Radarr couldn't auto-import (e.g. `trackedDownloadState`
     * `importBlocked`), each with Radarr's own guessed quality mapping and any rejection reasons -
     * see [RadarrManualImportItem].
     */
    suspend fun getManualImportItems(downloadId: String): List<RadarrManualImportItem> =
        withContext(Dispatchers.IO) {
            val url =
                buildUrl(
                    "api",
                    "v3",
                    "manualimport",
                    queryParams = mapOf("downloadId" to downloadId),
                )
            json.decodeFromString<List<RadarrManualImportItem>>(execute(url))
        }

    /** Imports the given files using the (possibly user-adjusted) mapping in each [files] entry. */
    suspend fun triggerManualImport(files: List<RadarrManualImportFile>): Int =
        withContext(Dispatchers.IO) {
            val url = buildUrl("api", "v3", "command")
            val body = json.encodeToString(RadarrManualImportCommandRequest(files = files))
            json.decodeFromString<PvrCommandResponse>(execute(url, body)).id
        }

    private fun buildUrl(
        vararg pathSegments: String,
        queryParams: Map<String, String> = emptyMap(),
    ): String {
        val builder = PvrHttpClient.parseBaseUrl(baseUrl).newBuilder()
        pathSegments.forEach { builder.addPathSegments(it) }
        queryParams.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        return builder.build().toString()
    }

    /**
     * [jsonBody] `null` issues a GET; otherwise a POST with that body as the JSON payload. [delete]
     * issues a DELETE instead. [readTimeoutMs] overrides [PvrHttpClient]'s default read timeout for
     * this call only.
     */
    private fun execute(
        url: String,
        jsonBody: String? = null,
        readTimeoutMs: Long? = null,
        delete: Boolean = false,
    ): String {
        val request =
            Request.Builder()
                .url(url)
                .apply {
                    when {
                        delete -> delete()
                        jsonBody != null ->
                            post(jsonBody.toRequestBody("application/json".toMediaType()))
                        else -> get()
                    }
                }
                .build()
        val callClient =
            if (readTimeoutMs != null) {
                client.newBuilder().readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS).build()
            } else {
                client
            }
        return PvrHttpClient.execute(callClient, request, "Radarr")
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

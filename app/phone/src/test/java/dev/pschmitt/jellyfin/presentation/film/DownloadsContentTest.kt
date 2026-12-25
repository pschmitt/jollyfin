package dev.pschmitt.jellyfin.presentation.film

import android.app.DownloadManager
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyEpisode
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyMovie
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadShowGroup
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsState
import dev.pschmitt.jellyfin.models.JollyfinMovie
import dev.pschmitt.jellyfin.models.JollyfinSourceType
import dev.pschmitt.jellyfin.utils.DownloadProgress
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadsContentTest {
    private fun film(name: String, played: Boolean = false, position: Long = 0): JollyfinMovie =
        dummyMovie.copy(
            id = UUID.randomUUID(),
            name = name,
            played = played,
            runtimeTicks = 6_000_000_000,
            playbackPositionTicks = position,
            sources =
                listOf(
                    dummyMovie.sources
                        .single()
                        .copy(type = JollyfinSourceType.LOCAL, path = "/internal/$name", size = 100)
                ),
        )

    @Test
    fun startedComesFirstAndWatchedLast() {
        val content =
            DownloadsState(
                    movies =
                        listOf(
                            film("Watched", played = true),
                            film("New"),
                            film("Started", position = 600_000_000),
                        )
                )
                .toContent()
        assertEquals(listOf("Started", "New", "Watched"), content.ready.map { it.title })
    }

    @Test
    fun aSeriesIsSplitIntoWhatIsReadyAndWhatIsNot() {
        val done = dummyEpisode.copy(id = UUID.randomUUID())
        val running = dummyEpisode.copy(id = UUID.randomUUID())
        val content =
            DownloadsState(
                    showGroups =
                        listOf(DownloadShowGroup(done.seriesId, "Series", listOf(done, running))),
                    downloadProgress =
                        mapOf(
                            done.id to DownloadProgress(DownloadManager.STATUS_SUCCESSFUL),
                            running.id to DownloadProgress(DownloadManager.STATUS_RUNNING),
                        ),
                )
                .toContent()
        assertEquals(listOf(running.id), content.onTheWay.map { it.item.id })
        assertEquals(listOf(done.id), content.ready.single().items.map { it.id })
    }

    @Test
    fun bytesAreCountedPerVolumeWithoutUnfinishedOnesAsReady() {
        val ready = film("Ready")
        val waiting = film("Waiting")
        val content =
            DownloadsState(
                    movies = listOf(ready, waiting),
                    downloadProgress =
                        mapOf(
                            waiting.id to
                                DownloadProgress(
                                    status = DownloadProgress.STATUS_AWAITING_NETWORK,
                                    downloadedBytes = 30,
                                    totalBytes = 100,
                                )
                        ),
                )
                .toContent()
        assertEquals(100L to 70L, content.bytesOn("/internal"))
        assertEquals(0L to 0L, content.bytesOn("/card"))
        assertEquals(listOf(waiting.id), content.waiting.map { it.item.id })
    }
}

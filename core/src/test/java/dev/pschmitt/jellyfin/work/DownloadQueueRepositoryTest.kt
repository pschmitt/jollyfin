package dev.pschmitt.jellyfin.work

import android.app.DownloadManager
import dev.pschmitt.jellyfin.utils.DownloadProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueRepositoryTest {
    private val repository =
        DownloadQueueRepository().apply {
            enqueue(VideoDownloadRequest(1, "a", "url", "path.download", "path", 100, "Sintel"))
        }

    private fun ignoresSettings() = runBlocking { repository.ignoresNetworkSettings("a").first() }

    @Test
    fun `only a download waiting for the network can be started despite the settings`() {
        repository.updateProgress("a", DownloadProgress(DownloadProgress.STATUS_VERIFYING))
        assertFalse(repository.startOnAnyNetwork("a"))
        assertFalse(ignoresSettings())

        repository.updateProgress("a", DownloadProgress(DownloadProgress.STATUS_AWAITING_NETWORK))
        assertTrue(repository.startOnAnyNetwork("a"))
        assertTrue(ignoresSettings())
    }

    @Test
    fun `pausing takes the permission back`() {
        repository.updateProgress("a", DownloadProgress(DownloadProgress.STATUS_AWAITING_NETWORK))
        repository.startOnAnyNetwork("a")
        repository.cancel("a")
        assertFalse(ignoresSettings())
    }

    @Test
    fun `a last report of the stopped transfer does not undo the pause`() {
        val running = DownloadProgress(DownloadManager.STATUS_RUNNING, percent = 7)
        repository.updateProgress("a", running)
        repository.cancel("a")
        repository.updateProgress("a", running)
        val shown = runBlocking { repository.progressFlow("a").first() }
        assertEquals(DownloadManager.STATUS_PAUSED, shown.status)
        assertEquals(7, shown.percent)
    }
}

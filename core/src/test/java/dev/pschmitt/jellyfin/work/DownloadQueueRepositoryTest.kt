package dev.pschmitt.jellyfin.work

import dev.pschmitt.jellyfin.utils.DownloadProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueRepositoryTest {
    private val repository = DownloadQueueRepository()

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
}

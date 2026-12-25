package dev.pschmitt.jellyfin.utils

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.WorkManager
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.JollyfinSource
import dev.pschmitt.jellyfin.models.JollyfinSourceDto
import dev.pschmitt.jellyfin.models.JollyfinSourceType
import dev.pschmitt.jellyfin.repository.JellyfinRepository
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.stub
import dev.pschmitt.jellyfin.work.DownloadQueueRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What a paused download shows after the app was closed and opened again. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class PausedDownloadProgressTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val itemId = UUID(2, 1)
    private lateinit var partialFile: File

    @Before
    fun setUp() {
        partialFile = folder.newFile("Sintel.mkv.download").apply { writeBytes(ByteArray(280)) }
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
    }

    @Test
    fun `the percentage and the size are back`() {
        val progress = progressAfterRestart { listOf(source(JollyfinSourceType.REMOTE, 1000)) }
        assertEquals(DownloadManager.STATUS_PAUSED, progress?.status)
        assertEquals(28, progress?.percent)
        assertEquals(280L, progress?.downloadedBytes)
        assertEquals(1000L, progress?.totalBytes)
    }

    @Test
    fun `without the server only the transferred bytes are known`() {
        val progress =
            progressAfterRestart(until = { it.downloadedBytes > 0 }) { error("no connection") }
        assertEquals(280L, progress?.downloadedBytes)
        assertEquals(-1, progress?.percent)
    }

    @Test
    fun `offline mode does not take the partial file for the whole`() {
        val progress =
            progressAfterRestart(until = { it.percent >= 0 }) {
                listOf(source(JollyfinSourceType.LOCAL, 280))
            }
        assertEquals(null, progress)
    }

    private fun progressAfterRestart(
        until: (DownloadProgress) -> Boolean = { it.totalBytes > 0 },
        mediaSources: () -> List<JollyfinSource>,
    ): DownloadProgress? {
        val row =
            JollyfinSourceDto(
                id = "file",
                itemId = itemId,
                name = "Sintel",
                type = JollyfinSourceType.LOCAL,
                path = partialFile.path,
                downloadId = 7,
                pausedByUser = true,
            )
        val repository = stub<JellyfinRepository>("getMediaSources" to { mediaSources() })
        val downloader =
            DownloaderImpl(
                context,
                stub<ServerDatabaseDao>("getSourceByDownloadId" to { row }),
                { repository },
                AppPreferences(context.getSharedPreferences("test", Context.MODE_PRIVATE)),
                WorkManager.getInstance(context),
                // New, like after every start of the app.
                DownloadQueueRepository(),
            )
        return runBlocking {
            withTimeoutOrNull(3_000) { downloader.getProgressFlow(7).first(until) }
        }
    }

    private fun source(type: JollyfinSourceType, size: Long) =
        JollyfinSource(
            id = "file",
            name = "Sintel",
            type = type,
            path = "",
            size = size,
            mediaStreams = emptyList(),
        )
}

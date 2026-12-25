package dev.pschmitt.jellyfin.repository

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.api.JellyfinApi
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.stub
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The title at the top of Watch can only be downloaded if the server was asked for what that takes.
 * This server leaves it out unless asked, like a real one.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class HeroItemsRequestTest {
    private val server = MockWebServer()
    private lateinit var repository: JellyfinRepositoryImpl

    @Before
    fun start() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    MockResponse()
                        .setHeader("Content-Type", "application/json")
                        .setBody(
                            items(
                                request.requestUrl
                                    ?.queryParameterValues("fields")
                                    .orEmpty()
                                    .filterNotNull()
                                    .flatMap { it.split(',') }
                            )
                        )
            }
        server.start()
        val context = ApplicationProvider.getApplicationContext<Application>()
        // The device id sent to the server, which Robolectric leaves empty.
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID,
            "test",
        )
        val api = JellyfinApi(context)
        api.api.update(baseUrl = server.url("/").toString(), accessToken = "test")
        api.userId = UUID(1, 1)
        repository =
            JellyfinRepositoryImpl(
                context,
                api,
                stub<ServerDatabaseDao>(),
                AppPreferences(context.getSharedPreferences("test", Context.MODE_PRIVATE)),
            )
    }

    @After fun stop() = server.shutdown()

    @Test
    fun `a started title can be downloaded`() = runBlocking {
        assertDownloadable(repository.getResumeItems())
    }

    @Test
    fun `the next episode can be downloaded`() = runBlocking {
        assertDownloadable(repository.getNextUp())
    }

    private fun assertDownloadable(items: List<JollyfinItem>) {
        assertEquals(1, items.size)
        assertTrue("canDownload", items.single().canDownload)
        assertEquals(listOf("file"), items.single().sources.map { it.id })
    }

    private fun items(fields: List<String>): String {
        val requested = buildString {
            if ("CanDownload" in fields) append(""", "CanDownload": true""")
            if ("MediaSources" in fields) append(""", "MediaSources": [$SOURCE]""")
        }
        return """
            {"Items": [{
                "Id": "00000000000000020000000000000001",
                "Type": "Episode",
                "MediaType": "Video",
                "Name": "Llama Drama",
                "SeriesId": "00000000000000030000000000000001",
                "SeasonId": "00000000000000040000000000000001"
                $requested
            }], "TotalRecordCount": 1, "StartIndex": 0}
        """
    }

    private companion object {
        const val SOURCE =
            """{"Id": "file", "Name": "file", "Protocol": "File", "Type": "Default",
                "Size": 1000, "IsRemote": false, "ReadAtNativeFramerate": false,
                "IgnoreDts": false, "IgnoreIndex": false, "GenPtsInput": false,
                "SupportsTranscoding": true, "SupportsDirectStream": true,
                "SupportsDirectPlay": true, "IsInfiniteStream": false,
                "RequiresOpening": false, "RequiresClosing": false, "RequiresLooping": false,
                "SupportsProbing": true, "TranscodingSubProtocol": "http",
                "HasSegments": false}"""
    }
}

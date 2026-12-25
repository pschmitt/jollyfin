package dev.pschmitt.jellyfin.repository

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.api.JellyfinApi
import dev.pschmitt.jellyfin.api.ServerFeatureDetector
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.PlaySession
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.settings.domain.models.ServerFeatures
import dev.pschmitt.jellyfin.stub
import java.util.Collections
import java.util.UUID
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Telling Silo from Jellyfin, and what the app does differently for it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class SiloServerTest {
    private val server = MockWebServer()
    private val requests = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
    private var identity = SILO
    private lateinit var preferences: AppPreferences
    private lateinit var repository: JellyfinRepositoryImpl

    @Before
    fun start() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.requestUrl!!.encodedPath
                    requests += path to request.body.readUtf8()
                    return when {
                        path.startsWith("/api/v2/") -> identity
                        path.endsWith("/PlaybackInfo") -> json(PLAYBACK_INFO)
                        path.endsWith("/UserData") -> json(USER_DATA)
                        else -> MockResponse().setResponseCode(204)
                    }
                }
            }
        server.start()
        val context = ApplicationProvider.getApplicationContext<Application>()
        // The device id sent to the server, which Robolectric leaves empty.
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ANDROID_ID, "test")
        preferences = AppPreferences(context.getSharedPreferences("test", Context.MODE_PRIVATE))
        preferences.setValue(preferences.currentServer, "server")
        val api = JellyfinApi(context)
        api.api.update(baseUrl = server.url("/").toString(), accessToken = "test")
        api.userId = UUID(1, 1)
        repository = JellyfinRepositoryImpl(context, api, stub<ServerDatabaseDao>(), preferences)
    }

    @After fun stop() = server.shutdown()

    private fun detect() = runBlocking {
        ServerFeatureDetector(preferences) { server.url("/").toString() }.get()
    }

    @Test
    fun `Silo is recognised by the error of its own API`() {
        assertEquals(ServerFeatures.SILO, detect())
        assertEquals(ServerFeatures.SILO, preferences.getServerFeatures("server"))
    }

    @Test
    fun `everything else is Jellyfin`() {
        val others =
            listOf(
                MockResponse().setResponseCode(404),
                json("<html>").setHeader("Content-Type", "text/html"),
                problem("about:blank"),
                problem("https://siloserver.org/docs/api/v2/problems/not_found"),
                problem("").setBody("no JSON"),
                problem("").setBody("[]"),
            )
        for (other in others) {
            identity = other
            assertEquals("$other", ServerFeatures.JELLYFIN, detect())
        }
    }

    @Test
    fun `a server that doesn't answer is what it was last time`() {
        identity = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
        assertEquals(ServerFeatures.JELLYFIN, detect())
        preferences.cacheIsSilo("server", true)
        assertEquals(ServerFeatures.SILO, detect())
        // The same goes for a proxy that is still waiting for it, or a hotel's login page.
        identity = MockResponse().setResponseCode(502)
        assertEquals(ServerFeatures.SILO, detect())
        identity = json("<html>").setHeader("Content-Type", "text/html")
        assertEquals(ServerFeatures.SILO, detect())
    }

    @Test
    fun `a stream from Silo is reported under its play session`() = runBlocking {
        val source = repository.getMediaSources(ITEM, includePath = true).single()
        assertEquals(PlaySession("play", "file"), source.playSession)
        assertTrue(source.path, "playSessionId=play" in source.path)
        assertFalse(source.path, "test" in source.path.substringAfter('?'))

        repository.postPlaybackStart(ITEM, source.playSession)
        repository.postPlaybackProgress(ITEM, 200, false, source.playSession)
        repository.postPlaybackStop(ITEM, 300, 50, source.playSession)

        for (path in listOf("Playing", "Playing/Progress", "Playing/Stopped")) {
            val report = JSONObject(bodiesOf("/Sessions/$path").single())
            assertEquals(path, "play", report.getString("PlaySessionId"))
            assertEquals(path, "file", report.getString("MediaSourceId"))
        }
        assertEquals(emptyList<String>(), bodiesOf(USER_DATA_PATH))
    }

    @Test
    fun `progress of a download is saved on Silo itself`() = runBlocking {
        repository.postPlaybackProgress(ITEM, 200, false)
        repository.postPlaybackStop(ITEM, 300, 50)
        repository.postPlaybackStop(ITEM, 990, 99)

        val saved = bodiesOf(USER_DATA_PATH).map { JSONObject(it) }
        assertEquals(listOf(200, 300, 0), saved.map { it.getInt("PlaybackPositionTicks") })
        // Going on with a film that was watched before doesn't make it unwatched.
        assertEquals(listOf(false, false, true), saved.map { it.optBoolean("Played") })
        assertTrue(saved[0].isNull("Played"))
    }

    @Test
    fun `Silo is not asked for a library scan`() = runBlocking {
        repository.refreshLibrary()
        assertEquals(emptyList<String>(), bodiesOf("/Library/Refresh"))
    }

    @Test
    fun `nothing changes for Jellyfin`() = runBlocking {
        identity = MockResponse().setResponseCode(404)

        val source = repository.getMediaSources(ITEM, includePath = true).single()
        assertNull(source.playSession)
        assertFalse(source.path, "playSessionId" in source.path)

        repository.postPlaybackStop(ITEM, 300, 50)
        assertTrue(
            JSONObject(bodiesOf("/Sessions/Playing/Stopped").single()).isNull("PlaySessionId")
        )
        assertEquals(emptyList<String>(), bodiesOf(USER_DATA_PATH))

        repository.refreshLibrary()
        assertEquals(1, bodiesOf("/Library/Refresh").size)
    }

    private fun bodiesOf(path: String) = requests.filter { it.first == path }.map { it.second }

    private companion object {
        val ITEM = UUID(2, 1)
        val USER_DATA_PATH = "/UserItems/$ITEM/UserData"

        fun json(body: String): MockResponse =
            MockResponse().setHeader("Content-Type", "application/json").setBody(body)

        fun problem(type: String) =
            json("""{"type": "$type", "title": "Not found", "status": 404}""")
                .setHeader("Content-Type", "application/problem+json")
                .setResponseCode(404)

        val SILO = problem("https://siloserver.org/docs/api/v2/problems/jellyfin_compat_endpoint")

        const val PLAYBACK_INFO =
            """{"PlaySessionId": "play", "MediaSources": [
                {"Id": "file", "Name": "file", "Protocol": "File", "Type": "Default",
                "Size": 1000, "IsRemote": false, "ReadAtNativeFramerate": false,
                "IgnoreDts": false, "IgnoreIndex": false, "GenPtsInput": false,
                "SupportsTranscoding": true, "SupportsDirectStream": true,
                "SupportsDirectPlay": true, "IsInfiniteStream": false,
                "RequiresOpening": false, "RequiresClosing": false, "RequiresLooping": false,
                "SupportsProbing": true, "TranscodingSubProtocol": "http",
                "HasSegments": false}]}"""

        const val USER_DATA =
            """{"PlaybackPositionTicks": 0, "PlayCount": 0, "IsFavorite": false,
                "Played": false, "Key": "key", "ItemId": "00000000000000020000000000000001"}"""
    }
}

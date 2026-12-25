package dev.pschmitt.jellyfin.work

import java.io.File
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VideoTransferAuthorizationTest {
    @get:Rule val folder = TemporaryFolder()

    private val server = MockWebServer()

    @Before fun start() = server.start()

    @After fun stop() = server.shutdown()

    private fun download(file: File, authorization: String?) = runBlocking {
        VideoTransferEngine().download(
            server.url("/Videos/1/stream?playSessionId=mine").toString(),
            file.path,
            expectedSize = 4,
            authorization = authorization,
        ) { _, _, _, _ ->
        }
    }

    @Test
    fun `a download signs in, also when it goes on`() {
        server.enqueue(MockResponse().setBody("data"))
        server.enqueue(MockResponse().setResponseCode(206).setBody("ta"))

        download(folder.newFile("new"), "token")
        assertEquals("token", server.takeRequest().getHeader("Authorization"))

        val started = folder.newFile("started").apply { writeText("da") }
        download(started, "token")
        val request = server.takeRequest()
        assertEquals("token", request.getHeader("Authorization"))
        assertEquals("bytes=2-", request.getHeader("Range"))
        assertEquals("data", started.readText())
    }

    @Test
    fun `without a header the request stays as it was`() {
        server.enqueue(MockResponse().setBody("data"))
        download(folder.newFile("new"), null)
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `errors and logs don't reveal what gives access`() {
        server.enqueue(MockResponse().setResponseCode(401))
        val error = assertThrows(Exception::class.java) { download(folder.newFile("new"), "token") }
        assertTrue(error.message.orEmpty().contains("401"))
        assertFalse(error.message.orEmpty().contains("mine"))

        val request =
            VideoDownloadRequest(1, "a", "url", "path.download", "path", 4, "Sintel", "token")
        assertFalse(request.toString().contains("token"))
    }
}

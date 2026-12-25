package dev.pschmitt.jellyfin.api.pvr

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Where the API key, the Basic auth and the custom headers may go. */
class PvrRedirectTest {
    private val service = MockWebServer()
    private val other = MockWebServer()

    @Before
    fun setUp() {
        service.start()
        other.start()
        PvrAdvancedSettings.provider = {
            PvrAdvancedConfig(
                headers = listOf("X-Gate" to "gate-value"),
                basicAuthUsername = "user",
                basicAuthPassword = "example",
            )
        }
    }

    @After
    fun tearDown() {
        PvrAdvancedSettings.provider = { PvrAdvancedConfig() }
        service.shutdown()
        other.shutdown()
    }

    private fun getSeries() = runBlocking {
        runCatching { SonarrApi(service.url("/").toString(), "example-key").getSeries() }
    }

    private fun redirectTo(url: String) =
        MockResponse().setResponseCode(302).setHeader("Location", url)

    @Test
    fun `nothing is sent to another host`() {
        val signIn = other.url("/sign-in").newBuilder().host("127.0.0.1").build()
        service.enqueue(redirectTo(signIn.toString()))
        other.enqueue(MockResponse().setBody("<!DOCTYPE html><title>Sign in</title>"))

        getSeries()

        val sent =
            List(other.requestCount) { other.takeRequest().headers }
                .flatMap { headers ->
                    listOf("X-Api-Key", "X-Gate", "Authorization").filter { headers[it] != null }
                }
        assertEquals("headers the other host got", emptyList<String>(), sent)
        assertEquals("requests to the other host", 0, other.requestCount)
    }

    @Test
    fun `a redirect on the same host is followed with the headers`() {
        service.enqueue(redirectTo("/sonarr/api/v3/series"))
        service.enqueue(MockResponse().setBody("[]"))

        assertEquals(emptyList<SonarrSeries>(), getSeries().getOrThrow())

        service.takeRequest()
        val followed = service.takeRequest()
        assertEquals("/sonarr/api/v3/series", followed.path)
        assertEquals("example-key", followed.getHeader("X-Api-Key"))
        assertEquals("gate-value", followed.getHeader("X-Gate"))
    }
}

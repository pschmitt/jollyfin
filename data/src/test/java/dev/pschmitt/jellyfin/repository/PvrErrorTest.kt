package dev.pschmitt.jellyfin.repository

import dev.pschmitt.jellyfin.api.pvr.RadarrApi
import dev.pschmitt.jellyfin.api.pvr.SeerrApi
import dev.pschmitt.jellyfin.api.pvr.SonarrApi
import dev.pschmitt.jellyfin.models.PvrFailure
import dev.pschmitt.jellyfin.models.PvrFetchError
import dev.pschmitt.jellyfin.models.PvrSource
import dev.pschmitt.jellyfin.models.messages
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class PvrErrorTest {
    private val server = MockWebServer()
    private val address
        get() = server.url("/").toString()

    @Before fun setUp() = server.start()

    @After fun tearDown() = server.shutdown()

    private fun errorFor(
        response: MockResponse,
        name: String = "Sonarr",
        request: suspend () -> Any = { SonarrApi(address, "example-key").getSeries() },
    ): PvrException {
        server.enqueue(response)
        val result = runBlocking { runCatching { request() } }
        return mapPvrError(name, result.exceptionOrNull() ?: error("The request worked"))
    }

    private fun json(code: Int, body: String) =
        MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "application/json")
            .setBody(body)

    private val signInPage =
        MockResponse()
            .setHeader("Content-Type", "text/html; charset=utf-8")
            .setBody("<!DOCTYPE html><title>Sign in</title>")

    @Test
    fun `a redirect to another host is a sign-in page`() {
        val redirect =
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "https://sign-in.example.com/start")
        val error = errorFor(redirect)

        assertEquals(PvrFailure.SIGN_IN_PAGE, error.failure)
        assertEquals(
            "Sonarr is behind a sign-in page, so Jollyfin can't read it.",
            error.message,
        )
    }

    @Test
    fun `a web page instead of JSON is a sign-in page for every service`() {
        val radarr = errorFor(signInPage, "Radarr") { RadarrApi(address, "example-key").getMovie() }
        val seerr = errorFor(signInPage, "Seerr") { SeerrApi(address, "example-key").search("a") }

        assertEquals(PvrFailure.SIGN_IN_PAGE, errorFor(signInPage).failure)
        assertEquals(PvrFailure.SIGN_IN_PAGE, radarr.failure)
        assertEquals("Seerr is behind a sign-in page, so Jollyfin can't read it.", seerr.message)
    }

    @Test
    fun `a refused key is not a sign-in page`() {
        val error = errorFor(json(401, """{"error": "Unauthorized"}"""))

        assertEquals("Sonarr refused the API key. Check it in the settings.", error.message)
        assertEquals(
            PvrFailure.SIGN_IN_PAGE,
            errorFor(signInPage.clone().setResponseCode(401)).failure,
        )
    }

    @Test
    fun `JSON is read as before`() {
        server.enqueue(json(200, """[{"id": 1, "title": "Caminandes"}]"""))

        val series = runBlocking { SonarrApi(address, "example-key").getSeries() }

        assertEquals("Caminandes", series.single().title)
    }

    @Test
    fun `no message carries parser or network text`() {
        assertEquals(
            "Sonarr sent an answer Jollyfin can't read. Check its address in the settings.",
            errorFor(json(200, "pong")).message,
        )
        assertEquals(PvrFailure.UNREADABLE, errorFor(json(200, "")).failure)
        assertEquals(
            "Sonarr took too long to answer. A slow indexer can cause this.",
            mapPvrError("Sonarr", SocketTimeoutException("timeout")).message,
        )
        assertEquals(
            "The address of Sonarr isn't valid. Check it in the settings.",
            errorFor(json(200, "")) { SonarrApi("sonarr", "example-key").getSeries() }.message,
        )
        server.shutdown()
        val unreachable = runBlocking {
            runCatching { SonarrApi(address, "example-key").getSeries() }.exceptionOrNull()
        }
        assertEquals(
            "Jollyfin can't reach Sonarr. Check your connection and its address.",
            mapPvrError("Sonarr", unreachable!!).message,
        )
    }

    @Test
    fun `the explanation of the service is kept`() {
        assertEquals(
            "Sonarr answered with an error (HTTP 500). No download client is available",
            errorFor(json(500, """{"message": "No download client is available"}""")).message,
        )
        assertEquals(
            "Sonarr answered with an error (HTTP 404).",
            errorFor(signInPage.clone().setResponseCode(404)).message,
        )
        assertEquals(
            "Could not find this show in Sonarr",
            mapPvrError("Sonarr", IllegalArgumentException("Could not find this show in Sonarr"))
                .message,
        )
    }

    @Test
    fun `the same trouble is told once`() {
        fun error(source: PvrSource, failure: PvrFailure) =
            PvrFetchError(source, failure.message(listOf(source.label))!!, failure)
        val sonarr = error(PvrSource.SONARR, PvrFailure.SIGN_IN_PAGE)

        assertEquals(
            listOf("Sonarr and Radarr are behind a sign-in page, so Jollyfin can't read them."),
            listOf(sonarr, error(PvrSource.RADARR, PvrFailure.SIGN_IN_PAGE)).messages(),
        )
        assertEquals(
            listOf(
                "Sonarr is behind a sign-in page, so Jollyfin can't read it.",
                "Jollyfin can't reach Radarr. Check your connection and its address.",
            ),
            listOf(sonarr, error(PvrSource.RADARR, PvrFailure.UNREACHABLE)).messages(),
        )
    }
}

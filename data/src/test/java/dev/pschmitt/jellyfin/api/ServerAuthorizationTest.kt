package dev.pschmitt.jellyfin.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerAuthorizationTest {
    private fun header(url: String, baseUrl: String? = "https://films.example.test") =
        authorizationFor(url, baseUrl, "secret")

    @Test
    fun `videos on the server get the token`() {
        val expected = "MediaBrowser Token=\"secret\""
        assertEquals(expected, header("https://films.example.test/Videos/1/stream?static=true"))
        assertEquals(expected, header("https://films.example.test:443/Videos/1/stream"))
        assertEquals(
            expected,
            header("https://example.test/films/Videos/1/stream", "https://example.test/films/"),
        )
    }

    @Test
    fun `nobody else gets the token`() {
        assertNull(header("https://elsewhere.example.test/Videos/1/stream"))
        assertNull(header("http://films.example.test/Videos/1/stream"))
        assertNull(header("https://films.example.test:8443/Videos/1/stream"))
        assertNull(header("https://films.example.test.evil.test/Videos/1/stream"))
        assertNull(header("https://films.example.test@evil.test/Videos/1/stream"))
        assertNull(header("https://example.test/filmsandmore/1", "https://example.test/films"))
    }

    @Test
    fun `files on the phone and missing sign-ins get none`() {
        assertNull(header("/storage/emulated/0/Sintel.mp4"))
        assertNull(header("file:///storage/emulated/0/Sintel.mp4"))
        assertNull(header("https://films.example.test/Videos/1/stream", baseUrl = null))
        assertNull(
            authorizationFor("https://films.example.test/a", "https://films.example.test", null)
        )
    }
}

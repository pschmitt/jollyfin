package dev.pschmitt.jellyfin.player.local.mpv

import org.junit.Assert.assertEquals
import org.junit.Test

class LoadFileCommandTest {
    private fun command(index: Int?, authorization: String?) =
        loadFileCommand("url", "append", index) { authorization }.toList()

    @Test
    fun `without a header the command stays as it was`() {
        assertEquals(listOf("loadfile", "url", "append"), command(null, null))
        assertEquals(listOf("loadfile", "url", "append", "2"), command(2, null))
    }

    @Test
    fun `the header is an option of this file only`() {
        val option = "http-header-fields=%37%Authorization: MediaBrowser Token=\"a\""
        assertEquals(
            listOf("loadfile", "url", "append", "-1", option),
            command(null, "MediaBrowser Token=\"a\""),
        )
        assertEquals(
            listOf("loadfile", "url", "append", "2", option),
            command(2, "MediaBrowser Token=\"a\""),
        )
    }
}

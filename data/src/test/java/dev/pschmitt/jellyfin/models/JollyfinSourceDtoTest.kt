package dev.pschmitt.jellyfin.models

import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JollyfinSourceDtoTest {
    private val unfinished =
        JollyfinSourceDto(
            id = "source",
            itemId = UUID.randomUUID(),
            name = "source",
            type = JollyfinSourceType.LOCAL,
            path = "/downloads/movie.mkv.download",
            downloadId = 1L,
        )

    @Test
    fun `an interrupted download goes on when the app is opened`() {
        assertTrue(unfinished.resumesOnItsOwn())
        assertFalse(unfinished.copy(path = "/downloads/movie.mkv").resumesOnItsOwn())
    }

    @Test
    fun `a paused download stays paused`() {
        assertFalse(unfinished.copy(pausedByUser = true).resumesOnItsOwn())
        assertFalse(unfinished.copy(pausedByBatterySaver = true).resumesOnItsOwn())
    }
}

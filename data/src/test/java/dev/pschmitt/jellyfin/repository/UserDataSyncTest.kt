package dev.pschmitt.jellyfin.repository

import dev.pschmitt.jellyfin.models.JollyfinUserDataDto
import java.util.UUID
import org.jellyfin.sdk.model.DateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserDataSyncTest {
    private val changedAt = DateTime.of(2026, 12, 20, 20, 0)

    private val userData =
        JollyfinUserDataDto(
            userId = UUID.randomUUID(),
            itemId = UUID.randomUUID(),
            played = false,
            favorite = true,
            playbackPositionTicks = 42L,
            toBeSynced = true,
            changedAt = changedAt,
        )

    @Test
    fun `a later playback on another device wins over an old local change`() {
        assertTrue(serverPlayedLater(changedAt, changedAt.plusMinutes(1)))
        assertFalse(serverPlayedLater(changedAt, changedAt.minusMinutes(1)))
    }

    @Test
    fun `a change is sent when the times are unknown`() {
        assertFalse(serverPlayedLater(changedAt, null))
        assertFalse(serverPlayedLater(null, changedAt))
    }

    @Test
    fun `keeping the server's progress still sends the favorite`() {
        val update = userData.toUpdate(keepServerProgress = true)
        assertEquals(true, update.isFavorite)
        assertNull(update.playbackPositionTicks)
        assertNull(update.played)
        assertEquals(42L, userData.toUpdate().playbackPositionTicks)
    }

    @Test
    fun `only refused requests are final`() {
        assertFalse(isTemporaryHttpError(404))
        assertTrue(isTemporaryHttpError(429))
        assertTrue(isTemporaryHttpError(503))
    }
}

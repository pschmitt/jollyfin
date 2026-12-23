package dev.pschmitt.jellyfin.utils

import dev.pschmitt.jellyfin.models.AutoDownloadRuleDto
import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MayDownloadAgainTest {
    private val savedRule =
        AutoDownloadRuleDto(
            id = 7,
            serverId = "server",
            userId = UUID.randomUUID(),
            seriesId = UUID.randomUUID(),
            seasonId = null,
            createdAt = 0L,
        )

    @Test
    fun `a saved rule leaves a deleted episode alone`() {
        assertFalse(mayDownloadAgain(savedRule, deleted = true))
        assertTrue(mayDownloadAgain(savedRule, deleted = false))
    }

    @Test
    fun `an explicit one-off download fetches it again`() {
        assertTrue(mayDownloadAgain(savedRule.copy(id = 0), deleted = true))
    }
}

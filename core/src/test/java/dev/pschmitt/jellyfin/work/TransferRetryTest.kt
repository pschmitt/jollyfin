package dev.pschmitt.jellyfin.work

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransferRetryTest {
    private val dropped = IOException("connection reset")

    @Test
    fun `backs off and gives up after too many failures in a row`() {
        val retry = TransferRetry()
        val delays =
            List(TransferRetry.MAX_FAILURES) { retry.delayAfter(dropped, madeProgress = false) }
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 80_000L), delays)
        assertNull(retry.delayAfter(dropped, madeProgress = false))
    }

    @Test
    fun `progress starts the count over`() {
        val retry = TransferRetry()
        repeat(TransferRetry.MAX_FAILURES) { retry.delayAfter(dropped, madeProgress = false) }
        assertEquals(5_000L, retry.delayAfter(dropped, madeProgress = true))
    }

    @Test
    fun `a refused request is not repeated, a busy server is asked again`() {
        val url = "https://example.com/video"
        assertNull(TransferRetry().delayAfter(HttpStatusException(404, url), false))
        assertNotNull(TransferRetry().delayAfter(HttpStatusException(429, url), false))
        assertNotNull(TransferRetry().delayAfter(HttpStatusException(503, url), false))
    }
}

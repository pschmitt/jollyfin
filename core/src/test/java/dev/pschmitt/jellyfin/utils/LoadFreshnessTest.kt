package dev.pschmitt.jellyfin.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadFreshnessTest {
    @Test
    fun `stale only after the maximum age and never before the first load`() {
        val freshness = LoadFreshness(maxAgeMillis = 1_000)
        assertFalse(freshness.isStale(10_000))
        freshness.started(10_000)
        assertFalse(freshness.isStale(10_999))
        assertTrue(freshness.isStale(11_000))
    }
}

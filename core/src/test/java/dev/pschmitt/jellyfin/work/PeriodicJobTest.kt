package dev.pschmitt.jellyfin.work

import dev.pschmitt.jellyfin.security.FakeSharedPreferences
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodicJobTest {
    private val preferences = AppPreferences(FakeSharedPreferences())

    private fun affectedBy(key: String?) = PeriodicJob.affectedBy(key, preferences)

    @Test
    fun `a new interval applies to every job that uses it`() {
        assertEquals(
            setOf(
                PeriodicJob.AUTO_DOWNLOAD,
                PeriodicJob.PENDING_DOWNLOADS,
                PeriodicJob.AUTO_DELETE_WATCHED,
            ),
            affectedBy(preferences.autoDownloadCheckIntervalMinutes.backendName),
        )
    }

    @Test
    fun `switching a feature on or off schedules only its job`() {
        assertEquals(
            setOf(PeriodicJob.NEW_ITEM_NOTIFICATIONS),
            affectedBy(preferences.newItemNotificationsEnabled.backendName),
        )
        assertEquals(emptySet<PeriodicJob>(), affectedBy(preferences.theme.backendName))
        assertEquals(emptySet<PeriodicJob>(), affectedBy(null))
    }
}

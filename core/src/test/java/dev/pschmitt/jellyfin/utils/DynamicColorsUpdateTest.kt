package dev.pschmitt.jellyfin.utils

import dev.pschmitt.jellyfin.security.FakeSharedPreferences
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dynamic colors used to be on by default; the update must leave the user's own choice alone. */
class DynamicColorsUpdateTest {
    private val stored = FakeSharedPreferences()
    private val preferences = AppPreferences(stored)

    @Test
    fun `switched on by the user stays on`() {
        stored.edit().putBoolean("pref_dynamic_colors", true).apply()
        assertTrue(preferences.getValue(preferences.dynamicColors))
    }

    @Test
    fun `never touched means the app's own colors, and stays untouched`() {
        assertFalse(preferences.getValue(preferences.dynamicColors))
        assertFalse(stored.contains("pref_dynamic_colors"))
    }
}

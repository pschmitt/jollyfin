package dev.pschmitt.jellyfin.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemBackupAgentTest {
    private val settings =
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("backup_agent_test", Context.MODE_PRIVATE)
    private val appPreferences = AppPreferences(settings)

    @After
    fun cleanUp() {
        settings.edit().clear().commit()
    }

    @Test
    fun restoredSettingsLoseWhatBelongsToTheOldDevice() {
        val oldId = appPreferences.getOrCreateThisDeviceId()
        appPreferences.setValue(appPreferences.currentServer, "server")
        appPreferences.setValue(appPreferences.theme, "dark")

        SystemBackupAgent.dropDeviceSettings(appPreferences)

        assertNull(appPreferences.getValue(appPreferences.currentServer))
        assertEquals("dark", appPreferences.getValue(appPreferences.theme))
        assertNotEquals(oldId, appPreferences.getOrCreateThisDeviceId())
    }
}

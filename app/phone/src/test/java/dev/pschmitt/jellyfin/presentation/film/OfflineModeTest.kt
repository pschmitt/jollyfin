package dev.pschmitt.jellyfin.presentation.film

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.core.presentation.downloader.DownloaderViewModel
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.film.presentation.home.HomeCache
import dev.pschmitt.jellyfin.film.presentation.home.HomeViewModel
import dev.pschmitt.jellyfin.presentation.theme.JollyfinTheme
import dev.pschmitt.jellyfin.presentation.utils.LocalOfflineMode
import dev.pschmitt.jellyfin.pvr.PvrConfigResolver
import dev.pschmitt.jellyfin.pvr.PvrConfiguration
import dev.pschmitt.jellyfin.repository.JellyfinRepository
import dev.pschmitt.jellyfin.repository.QueueStatusRepository
import dev.pschmitt.jellyfin.repository.RemoteConfigRepository
import dev.pschmitt.jellyfin.repository.SeerrRepository
import dev.pschmitt.jellyfin.security.SecureCredentialStore
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.setup.domain.ProfileRepository
import dev.pschmitt.jellyfin.setup.domain.SetupRepository
import dev.pschmitt.jellyfin.setup.presentation.profiles.ProfilesViewModel
import dev.pschmitt.jellyfin.stub
import dev.pschmitt.jellyfin.utils.Downloader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Switching offline mode on Watch has to start the app's screen over with the new mode stored:
 * recreate() would keep the view models, and with them the old mode.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class OfflineModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val preferences =
        AppPreferences(context.getSharedPreferences("test", Context.MODE_PRIVATE))

    @Test
    fun `working offline starts over in offline mode`() {
        showWatch(offline = false)
        compose.waitUntil(10_000) { isShown("Work offline") }
        compose.onNodeWithText("Work offline").performClick()
        assertStartedOver(offline = true)
    }

    @Test
    fun `the offline button starts over online`() {
        showWatch(offline = true)
        compose.onNodeWithText("Offline").performClick()
        assertStartedOver(offline = false)
    }

    private fun isShown(text: String) =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun assertStartedOver(offline: Boolean) {
        compose.waitForIdle()
        assertEquals(offline, preferences.getValue(preferences.offlineMode))
        val started = shadowOf(context).nextStartedActivity
        assertNotNull("the activity was not started again", started)
        assertNotEquals(0, started.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    private fun showWatch(offline: Boolean) {
        preferences.setValue(preferences.offlineMode, offline)
        val database = stub<ServerDatabaseDao>()
        val downloader = stub<Downloader>()
        val credentials =
            SecureCredentialStore(
                context.getSharedPreferences("secret", Context.MODE_PRIVATE),
                preferences,
            )
        val noServer = { _: List<Any?> -> error("no connection") }
        val home =
            HomeViewModel(
                stub<JellyfinRepository>(
                    "getSuggestions" to noServer,
                    "getResumeItems" to noServer,
                    "getNextUp" to noServer,
                ),
                preferences,
                database,
                downloader,
                stub<SeerrRepository>(),
                PvrConfiguration(PvrConfigResolver(database, preferences, credentials)),
                stub<QueueStatusRepository>("refreshNow" to { Unit }),
                HomeCache(),
            )
        val profiles =
            ProfilesViewModel(
                stub<ProfileRepository>("getProfiles" to { emptyList<Any>() }),
                stub<SetupRepository>("getServers" to { emptyList<Any>() }),
            )
        val downloads = DownloaderViewModel(downloader, preferences, stub<RemoteConfigRepository>())
        compose.setContent {
            CompositionLocalProvider(LocalOfflineMode provides offline) {
                JollyfinTheme {
                    HomeScreen(
                        onLibraryClick = {},
                        onSettingsClick = {},
                        onManageServers = {},
                        onItemClick = {},
                        viewModel = home,
                        profilesViewModel = profiles,
                        downloaderViewModel = downloads,
                    )
                }
            }
        }
    }
}

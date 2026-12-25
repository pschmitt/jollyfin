package dev.pschmitt.jellyfin.presentation.film

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.film.presentation.home.HomeCache
import dev.pschmitt.jellyfin.film.presentation.home.HomeViewModel
import dev.pschmitt.jellyfin.models.PvrQueueSnapshot
import dev.pschmitt.jellyfin.pvr.PvrConfigResolver
import dev.pschmitt.jellyfin.pvr.PvrConfiguration
import dev.pschmitt.jellyfin.repository.JellyfinRepository
import dev.pschmitt.jellyfin.repository.QueueStatusRepository
import dev.pschmitt.jellyfin.repository.SeerrRepository
import dev.pschmitt.jellyfin.security.SecureCredentialStore
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.stub
import dev.pschmitt.jellyfin.utils.Downloader
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Without the server, Watch has to say so, even if the queue changes in the same moment. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class HomeLoadingTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val preferences =
        AppPreferences(context.getSharedPreferences("test", Context.MODE_PRIVATE))
    private val attempts = AtomicInteger()

    @Test
    fun `queue updates don't undo the end of loading`() {
        val home = home()
        repeat(200) { round ->
            home.loadData()
            assertTrue("round $round didn't start", waitUntil { attempts.get() == round + 1 })
            assertTrue(
                "round $round is still loading or lost its error: ${home.state.value}",
                waitUntil { home.state.value.run { !isLoading && error != null } },
            )
        }
        home.viewModelScope.cancel()
    }

    /** Lets the queue updates, which arrive on the main thread, in while waiting. */
    private fun waitUntil(condition: () -> Boolean): Boolean {
        val end = System.nanoTime() + 5_000_000_000
        while (!condition()) {
            if (System.nanoTime() > end) return false
            shadowOf(Looper.getMainLooper()).runOneTask()
        }
        return true
    }

    private fun home(): HomeViewModel {
        val database = stub<ServerDatabaseDao>()
        val credentials =
            SecureCredentialStore(
                context.getSharedPreferences("secret", Context.MODE_PRIVATE),
                preferences,
            )
        val updates = flow { while (true) emit(PvrQueueSnapshot()) }.flowOn(Dispatchers.Default)
        return HomeViewModel(
            stub<JellyfinRepository>(
                "getSuggestions" to
                    { _: List<Any?> ->
                        attempts.incrementAndGet()
                        error("no connection")
                    }
            ),
            preferences,
            database,
            stub<Downloader>(),
            stub<SeerrRepository>(),
            PvrConfiguration(PvrConfigResolver(database, preferences, credentials)),
            stub<QueueStatusRepository>(
                "refreshNow" to { Unit },
                "getQueueSnapshotFlow" to { updates },
            ),
            HomeCache(),
        )
    }
}

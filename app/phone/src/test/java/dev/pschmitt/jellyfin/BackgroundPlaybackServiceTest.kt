package dev.pschmitt.jellyfin

import android.app.Application
import android.os.Looper
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Android starts and stops the service later than the players ask for it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class BackgroundPlaybackServiceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val sessions = mutableListOf<MediaSession>()

    @After
    fun tearDown() {
        sessions.forEach { BackgroundPlaybackService.stop(context, it) }
        sessions.forEach { it.release() }
    }

    private fun session(): MediaSession {
        val player =
            object : SimpleBasePlayer(Looper.getMainLooper()) {
                override fun getState() = State.Builder().build()
            }
        return MediaSession.Builder(context, player)
            .setId(UUID.randomUUID().toString())
            .build()
            .also { sessions += it }
    }

    private fun service() =
        Robolectric.buildService(BackgroundPlaybackService::class.java).create().startCommand(0, 1)

    private val ServiceController<BackgroundPlaybackService>.hosted
        get() = get().sessions

    @Test
    fun `closing a player and opening it again right away`() {
        val first = session()
        BackgroundPlaybackService.start(context, first)
        val old = service()

        BackgroundPlaybackService.stop(context, first)
        first.release()
        val second = session()
        BackgroundPlaybackService.start(context, second)
        // Only now does Android get to stopping the service and starting it anew.
        old.destroy()

        assertEquals(listOf(second), service().hosted)
    }

    @Test
    fun `a new session while the service is running`() {
        val first = session()
        BackgroundPlaybackService.start(context, first)
        val service = service()

        val second = session()
        BackgroundPlaybackService.start(context, second)
        service.startCommand(0, 2)

        assertEquals(listOf(second), service.hosted)
    }

    @Test
    fun `an old player that stops late leaves the new one alone`() {
        val first = session()
        BackgroundPlaybackService.start(context, first)
        val service = service()
        val second = session()
        BackgroundPlaybackService.start(context, second)

        BackgroundPlaybackService.stop(context, first)
        first.release()
        service.startCommand(0, 2)

        assertEquals(listOf(second), service.hosted)
    }
}

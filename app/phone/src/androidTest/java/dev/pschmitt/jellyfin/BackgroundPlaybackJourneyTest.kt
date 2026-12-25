package dev.pschmitt.jellyfin

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.jellyfin.sdk.model.serializer.toUUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The player and its media session while videos are opened and closed quickly, with the screen off,
 * from Home and in picture-in-picture. Needs the app to be signed in: run it with
 * `ci/jellyfin/playback-journey.sh background`.
 */
@RunWith(AndroidJUnit4::class)
class BackgroundPlaybackJourneyTest : JourneyTest() {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val films =
        checkNotNull(InstrumentationRegistry.getArguments().getString("films")).split(",").map {
            it.toUUID().toString()
        }

    @Test
    fun quickReopening() = journey {
        open(films[0])
        waitForPlayer("playing") { it != null }
        dismissFullScreenHint()
        repeat(20) { round ->
            // The new player starts before Android has got rid of the old one, or shortly after.
            val pause = (round % 5) * 150L
            if (round % 2 == 0) {
                instrumentation.runOnMainSync { player()?.finish() }
            } else {
                pressBackAndWait()
            }
            Thread.sleep(pause)
            open(films[round % 2])
            Thread.sleep(pause * 2)
        }
        checkPlayback()
    }

    @Test
    fun switchingFilms() = journey {
        open(films[0])
        checkPlayback()
        // In the player that is there.
        open(films[1])
        Thread.sleep(3_000)
        checkPlayback()
        // In a new one that starts while the old one still has to stop.
        instrumentation.runOnMainSync {
            player()?.finish()
            context.startActivity(intentFor(films[0]))
        }
        Thread.sleep(3_000)
        checkPlayback()
    }

    @Test
    fun screenOff() = journey {
        open(films[0])
        waitForPlayer("playing") { it != null }
        device.sleep()
        try {
            repeat(4) {
                Thread.sleep(15_000)
                assertTrue("playing with the screen off", playerPosition() != null)
                // Keeps the short trailer from ending, and shows that the controls work.
                repeat(4) { press("rewind") }
            }
            checkNotification()
        } finally {
            device.wakeUp()
            device.executeShellCommand("wm dismiss-keyguard")
        }
        Thread.sleep(3_000)
        checkPlayback()
    }

    @Test
    fun homeAndBack() = journey {
        setPictureInPicture(false)
        open(films[0])
        waitForPlayer("playing") { it != null }
        repeat(3) {
            device.pressHome()
            waitForPlayer("stopped") { it == null }
            // What tapping the notification or the app in the overview does.
            context.startActivity(
                Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            waitForPlayer("playing again") { it != null }
        }
        checkPlayback()
    }

    @Test
    fun pictureInPicture() = journey {
        setPictureInPicture(true)
        open(films[0])
        waitForPlayer("playing") { it != null }
        Thread.sleep(2_000)
        device.pressHome()
        Thread.sleep(3_000)
        var small = false
        instrumentation.runOnMainSync { small = player()?.isInPictureInPictureMode == true }
        assertTrue("in picture-in-picture", small)
        assertTrue("playing in picture-in-picture", playerPosition() != null)
        checkNotification()
        captureE2eScreenshot("picture-in-picture")
        open(films[1])
        Thread.sleep(3_000)
        checkPlayback()
    }

    @Test
    fun closingMpv() = journey {
        withMpv {
            repeat(12) { round ->
                open(films[round % 2])
                waitUntil("the player is there") { stageOfPlayer() == Stage.RESUMED }
                if (round == 0) dismissFullScreenHint()
                // From a film that is still loading to one that has been playing for a while.
                Thread.sleep(500L + round % 4 * 3_000L)
                if (round / 4 == 1) press("pause")
                device.pressBack()
                waitUntil("Back has closed the player, round $round") { stageOfPlayer() == null }
            }
        }
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
    }

    /**
     * On a slow emulator the app can handle Back only after the next film has been opened, and Back
     * then closes that one. A user can't open a film before the player has gone.
     */
    private fun pressBackAndWait() {
        var old: Activity? = null
        instrumentation.runOnMainSync { old = player() }
        device.pressBack()
        val end = SystemClock.elapsedRealtime() + 5_000
        while (old?.isFinishing == false && SystemClock.elapsedRealtime() < end) Thread.sleep(20)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!condition()) {
            if (System.currentTimeMillis() > end) throw AssertionError("Not true: $what")
            Thread.sleep(200)
        }
    }

    private fun stageOfPlayer(): Stage? {
        var stage: Stage? = null
        instrumentation.runOnMainSync {
            stage =
                player()?.let(ActivityLifecycleMonitorRegistry.getInstance()::getLifecycleStageOf)
        }
        return stage
    }

    private fun setPictureInPicture(enabled: Boolean) {
        context
            .getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("pref_player_picture_in_picture_gesture", enabled)
            .commit()
    }

    private fun intentFor(film: String) =
        Intent(context, PlayerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("itemId", film)
            .putExtra("itemKind", "Movie")
            .putExtra("startFromBeginning", true)

    private fun open(film: String) = context.startActivity(intentFor(film))

    /** The last player that isn't on its way out. Only on the main thread. */
    private fun player(): Activity? =
        listOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED, Stage.CREATED)
            .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
            .firstOrNull { it is PlayerActivity && !it.isFinishing }

    private fun checkPlayback() {
        waitForPlayer("playing") { it != null }
        checkNotification()
        pressInNotification("Pause")
        waitForPlayer("paused") { it == null }
        pressInNotification("Play")
        waitForPlayer("playing again") { it != null }
    }

    /** Android shows it some time after the player has started, and must not add or drop one. */
    private fun checkNotification() {
        val start = SystemClock.elapsedRealtime()
        while (playerNotifications().size != 1) {
            val waited = SystemClock.elapsedRealtime() - start
            if (waited > 15_000) {
                Log.i(TAG, "notification missing after $waited ms")
                throw AssertionError("${playerNotifications().size} notifications after $waited ms")
            }
            Thread.sleep(50)
        }
        Log.i(TAG, "notification after ${SystemClock.elapsedRealtime() - start} ms")
        Thread.sleep(2_000)
        assertEquals("notifications 2 s later", 1, playerNotifications().size)
    }

    private fun pressInNotification(title: String) {
        compose.waitUntil("$title is in the notification", 15_000) { action(title) != null }
        checkNotNull(action(title)).actionIntent.send()
    }

    private fun action(title: String): Notification.Action? =
        playerNotifications().firstOrNull()?.actions?.firstOrNull {
            it.title.toString().equals(title, ignoreCase = true)
        }

    private fun playerNotifications(): List<Notification> =
        context
            .getSystemService(NotificationManager::class.java)
            .activeNotifications
            .map { it.notification }
            .filter { it.extras.containsKey(Notification.EXTRA_MEDIA_SESSION) }

    private companion object {
        const val TAG = "BackgroundJourney"
    }
}

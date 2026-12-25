package dev.pschmitt.jellyfin

import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Downloading from Watch, a paused download after the app was closed, and offline mode, against the
 * disposable Jellyfin fixture. The steps build on each other and need the app to be closed and the
 * server to go away in between: run them with `ci/jellyfin/offline-journey.sh`, not on their own.
 */
@RunWith(AndroidJUnit4::class)
class OfflineJourneyTest : JourneyTest() {
    @Test
    fun step1_pauseADownload() = journey {
        signIn()
        waitFor("the download button") { description("Download") }
        waitFor("a title that was only just started") { text("Just started") }
        capture("watch-download-button")

        click("Find") { text("Find") }
        waitFor("Find") { compose.onAllNodesWithTag("e2e-find-screen") }
        capture("find")
        click("Watch") { text("Watch") }

        click("Download") { description("Download") }
        compose.waitForIdle()
        Thread.sleep(1_000)
        // Only asked where there is more than one storage.
        if (isShown(text("Internal"))) click("Internal") { text("Internal") }
        openDownloads()
        waitFor("a running download") { text("% ") }
        Thread.sleep(3_000)
        click("Pause") { description("Pause") }
        waitFor("the paused download") { text(PAUSED_AT) }
        capture("on-this-phone-paused")
    }

    @Test
    fun step2_pausedDownloadAfterRestart() = journey {
        openDownloads()
        waitFor("how far the download got") { text(PAUSED_AT) }
        waitFor("what is still missing") { text("on the way") }
        capture("on-this-phone-paused-after-restart")
    }

    @Test
    fun step2_playPausedDownload() = journey {
        startFromWatch()
        waitForPlayer("playing") { it != null }
        captureE2eScreenshot("player-paused-download")
        leavePlayer()
        openDownloads()
        waitFor("the download, still paused") { text(PAUSED_AT) }
    }

    @Test
    fun step2_playRunningDownload() = journey {
        openDownloads()
        click("Resume") { description("Resume") }
        waitFor("the running download") { description("Pause") }
        click("Watch") { text("Watch") }
        startFromWatch()
        waitForPlayer("playing") { it != null }
        captureE2eScreenshot("player-running-download")
        leavePlayer()
        openDownloads()
        // Not finished in the meantime, so what was playing came from the server.
        click("Pause") { description("Pause") }
        waitFor("the paused download") { text(PAUSED_AT) }
    }

    /** Offline, with a download that isn't finished. */
    @Test
    fun step3_nothingToPlay() = journey {
        waitFor("offline mode") { exactText("Offline") }
        InstrumentationRegistry.getInstrumentation()
            .uiAutomation
            .executeAndWaitForEvent(
                { startFromWatch() },
                { event ->
                    event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
                        event.text.any { "Could not start this video" in it }
                },
                20_000,
            )
        Thread.sleep(500)
        captureE2eScreenshot("nothing-to-play")
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
    }

    @Test
    fun step3_workOfflineAndBack() = journey {
        waitFor("the notice") { text(NO_CONNECTION) }
        capture("watch-no-connection")

        click("Work offline") { text("Work offline") }
        waitFor("offline mode") { exactText("Offline") }
        waitUntilGone("the notice") { text(NO_CONNECTION) }
        capture("watch-offline")

        // The server is still away, so going online shows the notice again.
        click("Offline") { exactText("Offline") }
        waitFor("the notice") { text(NO_CONNECTION) }
        waitUntilGone("offline mode") { exactText("Offline") }
        capture("watch-online-again")

        click("Work offline") { text("Work offline") }
        waitFor("offline mode") { exactText("Offline") }
    }

    /** The app starts in offline mode here, and everything has to notice that it ends. */
    @Test
    fun step4_goOnlineAndFinishTheDownload() = journey {
        waitFor("offline mode") { exactText("Offline") }
        // What is on the phone moves the page around once it is loaded.
        Thread.sleep(3_000)
        click("Offline") { exactText("Offline") }
        waitUntilGone("offline mode") { exactText("Offline") }
        waitFor("the library") { compose.onAllNodesWithTag("e2e-item-card") }
        capture("watch-back-online")

        openDownloads()
        click("Resume") { description("Resume") }
        waitFor("the finished download", 180_000) { text("Ready to watch") }
        capture("on-this-phone-finished")
    }

    private companion object {
        const val PAUSED_AT = "Paused by you at"
    }
}

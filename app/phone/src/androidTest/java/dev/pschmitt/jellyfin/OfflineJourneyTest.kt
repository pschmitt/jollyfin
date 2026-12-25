package dev.pschmitt.jellyfin

import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Downloading from Watch, a paused download after the app was closed, and offline mode, against the
 * disposable Jellyfin fixture. The steps build on each other and need the app to be closed and the
 * server to go away in between: run them with `ci/jellyfin/offline-journey.sh`, not on their own.
 */
@RunWith(AndroidJUnit4::class)
class OfflineJourneyTest {
    @get:Rule val anrDismissRule = AnrDismissRule()

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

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
        click("Offline") { exactText("Offline") }
        waitUntilGone("offline mode") { exactText("Offline") }
        waitFor("the library") { compose.onAllNodesWithTag("e2e-item-card") }
        capture("watch-back-online")

        openDownloads()
        click("Resume") { description("Resume") }
        waitFor("the finished download", 180_000) { text("Ready to watch") }
        capture("on-this-phone-finished")
    }

    private fun signIn() {
        click("Continue") { text("Continue") }
        click("the add server button") { compose.onAllNodesWithTag("e2e-add-server-fab") }
        type("e2e-server-url", "http://127.0.0.1:8096")
        dismissKeyboard()
        click("Connect") { compose.onAllNodesWithTag("e2e-connect-button") }
        click("the add user button") { compose.onAllNodesWithTag("e2e-add-user-fab") }
        type("e2e-username", "admin")
        type("e2e-password", "adminpass123")
        dismissKeyboard()
        click("Log in") { compose.onAllNodesWithTag("e2e-login-button") }
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
    }

    private fun openDownloads() = click("On this phone") { text("On this phone") }

    private fun text(value: String) =
        compose.onAllNodesWithText(value, substring = true, useUnmergedTree = true)

    private fun exactText(value: String) = compose.onAllNodesWithText(value, useUnmergedTree = true)

    private fun description(value: String) =
        compose.onAllNodesWithContentDescription(value, useUnmergedTree = true)

    private fun type(tag: String, value: String) {
        waitFor(tag) { compose.onAllNodesWithTag(tag) }
        compose.onAllNodesWithTag(tag).onFirst().performTextInput(value)
    }

    // Too early, before the keyboard is up, Back would leave the page instead.
    private fun dismissKeyboard() {
        Thread.sleep(700)
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
    }

    /** Clicks once the node is there; the last one, as the navigation bar comes after the page. */
    private fun click(name: String, nodes: () -> SemanticsNodeInteractionCollection) {
        waitFor(name, nodes = nodes)
        repeat(4) {
            if (runCatching { nodes().onLast().performClick() }.isSuccess) {
                // Pages crossfade for 300 ms.
                Thread.sleep(500)
                return
            }
            Thread.sleep(1_000)
        }
        nodes().onLast().performClick()
    }

    private fun isShown(nodes: SemanticsNodeInteractionCollection): Boolean =
        runCatching {
                nodes.fetchSemanticsNodes().indices.any { nodes[it].isDisplayed() }
            }
            .getOrDefault(false)

    private fun waitFor(
        name: String,
        timeoutMillis: Long = 60_000,
        nodes: () -> SemanticsNodeInteractionCollection,
    ) = compose.waitUntil("$name is shown", timeoutMillis) { isShown(nodes()) }

    private fun waitUntilGone(name: String, nodes: () -> SemanticsNodeInteractionCollection) =
        compose.waitUntil("$name is gone", 30_000) { !isShown(nodes()) }

    private fun capture(name: String) {
        // Pictures fade in after everything else is there.
        Thread.sleep(1_500)
        captureE2eScreenshot(name)
    }

    private fun journey(steps: () -> Unit) {
        try {
            steps()
        } catch (t: Throwable) {
            captureE2eScreenshot("FAILURE_journey")
            throw t
        }
    }

    private companion object {
        const val PAUSED_AT = "Paused by you at"
        const val NO_CONNECTION = "No connection to the server"
    }
}

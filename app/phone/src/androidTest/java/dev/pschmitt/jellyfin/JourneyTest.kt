package dev.pschmitt.jellyfin

import android.content.Context
import android.util.Log
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule

/**
 * What the journeys through the real app have in common. Run them with the scripts in ci/jellyfin.
 */
abstract class JourneyTest {
    @get:Rule val anrDismissRule = AnrDismissRule()

    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    protected val device: UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    protected fun openSignIn() {
        click("Continue") { text("Continue") }
        click("the add server button") { compose.onAllNodesWithTag("e2e-add-server-fab") }
        type("e2e-server-url", "http://127.0.0.1:8096")
        dismissKeyboard()
        click("Connect") { compose.onAllNodesWithTag("e2e-connect-button") }
        click("the add user button") { compose.onAllNodesWithTag("e2e-add-user-fab") }
    }

    protected fun signIn() {
        openSignIn()
        type("e2e-username", "admin")
        type("e2e-password", "adminpass123")
        dismissKeyboard()
        click("Log in") { compose.onAllNodesWithTag("e2e-login-button") }
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
    }

    protected fun openDownloads() {
        click("On this phone") { text("On this phone") }
        waitUntilGone("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
    }

    protected fun text(value: String) =
        compose.onAllNodesWithText(value, substring = true, useUnmergedTree = true)

    protected fun exactText(value: String) =
        compose.onAllNodesWithText(value, useUnmergedTree = true)

    protected fun description(value: String) =
        compose.onAllNodesWithContentDescription(value, useUnmergedTree = true)

    protected fun type(tag: String, value: String) {
        waitFor(tag) { compose.onAllNodesWithTag(tag) }
        compose.onAllNodesWithTag(tag).onFirst().performTextInput(value)
    }

    // Without a keyboard, Back would leave the page instead.
    protected fun dismissKeyboard() {
        repeat(20) {
            if ("mInputShown=true" in device.executeShellCommand("dumpsys input_method")) {
                // It may still be sliding in.
                Thread.sleep(700)
                device.pressBack()
                Thread.sleep(700)
                return
            }
            Thread.sleep(500)
        }
    }

    /** Clicks once the node is there; the last one, as the navigation bar comes after the page. */
    protected fun click(name: String, nodes: () -> SemanticsNodeInteractionCollection) {
        waitFor(name, nodes = nodes)
        repeat(4) {
            val before = bounds(nodes)
            if (runCatching { nodes().onLast().tap() }.isSuccess) {
                // Pages crossfade for 300 ms.
                Thread.sleep(500)
                // Tells a tap that missed from one that did nothing.
                Log.i("Journey", "tapped $name at $before, now ${bounds(nodes)}")
                return
            }
            Thread.sleep(1_000)
        }
        nodes().onLast().tap()
    }

    /**
     * performClick() reads the position on this thread, using memory that the app's own reads on
     * the UI thread overwrite. Now and then that sends the tap somewhere else.
     */
    private fun SemanticsNodeInteraction.tap() = performTouchInput {
        // Kept for the click.
        compose.runOnUiThread { visibleSize }
        click()
    }

    private fun bounds(nodes: () -> SemanticsNodeInteractionCollection): String =
        runCatching {
                val found = nodes().fetchSemanticsNodes()
                compose.runOnUiThread { found.map { it.boundsInRoot }.toString() }
            }
            .getOrDefault("unknown")

    protected fun isShown(nodes: SemanticsNodeInteractionCollection): Boolean =
        runCatching {
                nodes.fetchSemanticsNodes().indices.any { nodes[it].isDisplayed() }
            }
            .getOrDefault(false)

    protected fun waitFor(
        name: String,
        timeoutMillis: Long = 60_000,
        nodes: () -> SemanticsNodeInteractionCollection,
    ) = compose.waitUntil("$name is shown", timeoutMillis) { isShown(nodes()) }

    protected fun waitUntilGone(name: String, nodes: () -> SemanticsNodeInteractionCollection) =
        compose.waitUntil("$name is gone", 30_000) { !isShown(nodes()) }

    protected fun startFromWatch() {
        waitFor("a started film") { compose.onAllNodesWithTag("e2e-home-resume") }
        // The page may still be replacing what it knew from last time.
        Thread.sleep(5_000)
        click("Play") { compose.onAllNodesWithTag("e2e-home-resume") }
    }

    protected fun leavePlayer() {
        dismissFullScreenHint()
        press("pause")
        device.pressBack()
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
        // The last report goes out after the player is gone.
        Thread.sleep(3_000)
    }

    protected fun withMpv(steps: () -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences =
            context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
        preferences.edit().putString("pref_player_backend", "mpv").commit()
        try {
            steps()
        } finally {
            preferences.edit().remove("pref_player_backend").commit()
        }
    }

    protected fun press(key: String) {
        device.executeShellCommand("cmd media_session dispatch $key")
        Thread.sleep(1_000)
    }

    /**
     * The first time an app is shown in full screen, Android explains how to leave it. Until that
     * is answered, it takes every Back.
     */
    protected fun dismissFullScreenHint() {
        val setting = "settings get secure immersive_mode_confirmations"
        if ("confirmed" in device.executeShellCommand(setting)) return
        val hint = device.wait(Until.findObject(By.text("Got it")), 10_000) ?: return
        hint.click()
        // A slow emulator needs a few seconds to take it away, and it still gets Back until then.
        device.wait(Until.gone(By.text("Got it")), 15_000)
        Thread.sleep(1_000)
    }

    protected fun waitForPlayer(what: String, condition: (Long?) -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < end) {
            if (condition(playerPosition())) return
            Thread.sleep(500)
        }
        throw AssertionError("The player is not $what; at ${playerPosition()}")
    }

    /** Where our media session last said it is, or null while it isn't playing. */
    protected fun playerPosition(): Long? =
        device
            .executeShellCommand("dumpsys media_session")
            .let { Regex("state=(?:PLAYING\\()?3\\)?, position=(\\d+)").find(it) }
            ?.let { it.groupValues[1].toLong() }

    protected fun capture(name: String) {
        // Pictures fade in after everything else is there.
        Thread.sleep(1_500)
        captureE2eScreenshot(name)
    }

    protected fun journey(steps: () -> Unit) {
        try {
            steps()
        } catch (t: Throwable) {
            captureE2eScreenshot("FAILURE_${System.currentTimeMillis() / 1000}")
            throw t
        }
    }

    protected companion object {
        const val NO_CONNECTION = "No connection to the server"
    }
}

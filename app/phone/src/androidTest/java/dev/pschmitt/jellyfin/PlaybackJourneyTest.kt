package dev.pschmitt.jellyfin

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Signing in with Quick Connect, finding a film and playing it - streamed, from the phone and
 * offline. Run it with `ci/jellyfin/playback-journey.sh`, which also checks what the server has
 * recorded.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackJourneyTest : JourneyTest() {
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test
    fun step1_quickConnect() = journey {
        openSignIn()
        click("Quick Connect") { text("Quick Connect") }
        var code: String? = null
        compose.waitUntil("the code is shown", 30_000) {
            code = shownTexts().firstOrNull { it.matches(Regex("[0-9]{6}")) }
            code != null
        }
        capture("quick-connect")
        approve(checkNotNull(code))
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
        waitFor("the library") { compose.onAllNodesWithTag("e2e-item-card") }
        capture("watch")
    }

    @Test
    fun step2_findAndDetails() = journey {
        click("Find") { text("Find") }
        waitFor("Find") { compose.onAllNodesWithTag("e2e-find-screen") }
        waitFor("a film") { text("Sintel") }
        click("the time filter") { text("30 min") }
        Thread.sleep(3_000)
        waitFor("a film that fits") { text("Sintel") }
        capture("find-30-minutes")
        click("Sintel") { text("Sintel") }
        waitFor("the film") { compose.onAllNodesWithTag("e2e-movie-title") }
        capture("film")
    }

    @Test fun step3_playAndSeek() = journey { playFromWatch("player") }

    @Test
    fun step3_playWithMpv() = journey {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences =
            context.getSharedPreferences(
                "${context.packageName}_preferences",
                Context.MODE_PRIVATE,
            )
        preferences.edit().putString("pref_player_backend", "mpv").commit()
        try {
            startFromWatch()
            // The media session doesn't show mpv as playing in the emulator. The server knows how
            // far it got.
            Thread.sleep(15_000)
            captureE2eScreenshot("player-mpv")
            leavePlayer()
        } finally {
            preferences.edit().remove("pref_player_backend").commit()
        }
    }

    @Test fun step4_playDownloaded() = journey { playFromWatch("player-downloaded") }

    @Test
    fun step5_playOffline() = journey {
        click("Work offline") { text("Work offline") }
        waitFor("offline mode") { exactText("Offline") }
        waitUntilGone("the notice") { text(NO_CONNECTION) }
        playFromWatch("player-offline")
    }

    @Test
    fun step6_backOnline() = journey {
        click("Offline") { exactText("Offline") }
        waitUntilGone("offline mode") { exactText("Offline") }
        // Sending what happened offline is a job of its own.
        Thread.sleep(20_000)
        capture("watch-after-offline")
    }

    private fun playFromWatch(screenshot: String) {
        startFromWatch()
        waitForPlayer("playing") { it != null }
        Thread.sleep(3_000)
        captureE2eScreenshot(screenshot)

        val before = checkNotNull(playerPosition()) { "stopped playing" }
        press("rewind")
        waitForPlayer("back") { it != null && it < before }
        press("fast-forward")
        waitForPlayer("forward") { it != null && it > before }
        // The trailer is short, and near its end it would count as watched.
        repeat(3) { press("rewind") }
        Thread.sleep(3_000)
        assertTrue("still playing", playerPosition() != null)
        leavePlayer()
    }

    private fun startFromWatch() {
        waitFor("a started film") { compose.onAllNodesWithTag("e2e-home-resume") }
        // The page may still be replacing what it knew from last time.
        Thread.sleep(5_000)
        click("Play") { compose.onAllNodesWithTag("e2e-home-resume") }
    }

    private fun leavePlayer() {
        press("pause")
        repeat(4) {
            if (!isShown(compose.onAllNodesWithTag("e2e-home-screen"))) {
                device.pressBack()
                Thread.sleep(3_000)
            }
        }
        waitFor("Watch") { compose.onAllNodesWithTag("e2e-home-screen") }
        // The last report goes out after the player is gone.
        Thread.sleep(3_000)
    }

    private fun press(key: String) {
        device.executeShellCommand("cmd media_session dispatch $key")
        Thread.sleep(1_000)
    }

    private fun waitForPlayer(what: String, condition: (Long?) -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < end) {
            if (condition(playerPosition())) return
            Thread.sleep(500)
        }
        throw AssertionError("The player is not $what; at ${playerPosition()}")
    }

    /** Where our media session last said it is, or null while it isn't playing. */
    private fun playerPosition(): Long? =
        device
            .executeShellCommand("dumpsys media_session")
            .let { Regex("state=(?:PLAYING\\()?3\\)?, position=(\\d+)").find(it) }
            ?.let { it.groupValues[1].toLong() }

    private fun shownTexts(): List<String> =
        runCatching {
                text("").fetchSemanticsNodes().flatMap { node ->
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                }
            }
            .getOrDefault(emptyList())

    /** What the user does in another app that is signed in already. */
    private fun approve(code: String) {
        val login =
            JSONObject(
                post(
                    "/Users/AuthenticateByName",
                    CLIENT,
                    """{"Username": "admin", "Pw": "adminpass123"}""",
                )
            )
        val token = login.getString("AccessToken")
        post("/QuickConnect/Authorize?code=$code", "$CLIENT, Token=\"$token\"", "")
    }

    private fun post(path: String, authorization: String, body: String): String {
        val connection = URL("http://127.0.0.1:8096$path").openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Authorization", authorization)
        connection.setRequestProperty("Content-Type", "application/json")
        connection.outputStream.use { it.write(body.toByteArray()) }
        assertEquals(path.substringBefore('?'), 200, connection.responseCode)
        return connection.inputStream.use { it.readBytes().decodeToString() }
    }

    private companion object {
        const val CLIENT = """MediaBrowser Client="ci", Device="ci", DeviceId="ci2", Version="1""""
    }
}

package dev.pschmitt.jellyfin

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.pschmitt.jellyfin.errorreporting.SentryReporting
import io.sentry.Sentry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SentryReportingIntegrationTest {
    @Test
    fun enabledPreferenceSendsScrubbedEventAndDisabledPreferenceBlocksIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences(context.packageName + "_preferences", 0)
        val marker = "SENTRY_E2E_JOLLYFIN_PRIVATE_SENTINEL"

        preferences.edit().putBoolean("pref_send_error_reports", true).commit()
        SentryReporting.apply(context, preferences.getBoolean("pref_send_error_reports", false))
        val enabledId = Sentry.captureException(IllegalStateException(marker))
        Sentry.flush(10_000)
        Log.i("SentryE2E", "jollyfin enabled event id: $enabledId")
        assertNotEquals("00000000000000000000000000000000", enabledId.toString())

        preferences.edit().putBoolean("pref_send_error_reports", false).commit()
        SentryReporting.apply(context, preferences.getBoolean("pref_send_error_reports", true))
        val disabledId = Sentry.captureException(IllegalStateException(marker))
        Log.i("SentryE2E", "jollyfin disabled event id: $disabledId")
        assertEquals("00000000000000000000000000000000", disabledId.toString())
    }
}

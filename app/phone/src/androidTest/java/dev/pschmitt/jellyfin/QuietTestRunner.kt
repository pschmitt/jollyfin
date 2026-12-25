package dev.pschmitt.jellyfin

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner

/** Keeps crashes of test runs out of the error reports, which are on by default. */
class QuietTestRunner : AndroidJUnitRunner() {
    override fun callApplicationOnCreate(app: Application) {
        app.getSharedPreferences("${app.packageName}_preferences", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("pref_send_error_reports", false)
            .commit()
        super.callApplicationOnCreate(app)
    }
}

package dev.pschmitt.jellyfin.security

import android.content.SharedPreferences
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Qualifier
import timber.log.Timber

/**
 * Qualifies the [SharedPreferences] instance backed by Jetpack Security's
 * `EncryptedSharedPreferences` - distinguishes it from the plain, unqualified `SharedPreferences`
 * `SharedPreferencesModule` already provides for
 * [dev.pschmitt.jellyfin.settings.domain.AppPreferences].
 */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class EncryptedPrefs

/**
 * Small, generic encrypted key/value store - deliberately not Sonarr/Radarr-specific, so it can be
 * reused for other secrets later (e.g. migrating the plaintext Jellyfin access token stored in
 * `User.kt`, which is out of scope for now).
 */
class SecureCredentialStore
@Inject
constructor(
    @EncryptedPrefs private val prefs: SharedPreferences,
    private val appPreferences: AppPreferences,
) {
    /**
     * A single value that can't be decrypted counts as missing and is removed: the key for the
     * values was read when the store was opened, so trying again would not help.
     */
    fun getString(key: String): String? =
        try {
            prefs.getString(key, null)
        } catch (e: SecurityException) {
            if (e.cause !is GeneralSecurityException) throw e
            Timber.e(e, "Dropping a saved credential that can't be decrypted")
            remove(key)
            appPreferences.setValue(appPreferences.credentialsLost, true)
            null
        }

    fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }

    fun remove(key: String) = prefs.edit().remove(key).apply()

    /**
     * Same as [putString] but blocks until the write hits disk. Restoring a backup forces a full
     * process restart right after writing these (see `RestoreBackupScreen.kt`), which races
     * [putString]'s async `apply()` write and can silently lose the just-restored value - same
     * rationale as `BackupManager.restorePreferences()`'s `editor.commit()`. Not the default for
     * [putString] itself since that's called on every keystroke while editing an API key in
     * Settings, where a synchronous encrypted write per keystroke would be janky.
     */
    fun putStringBlocking(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.commit()
    }

    fun contains(key: String): Boolean = prefs.contains(key)
}

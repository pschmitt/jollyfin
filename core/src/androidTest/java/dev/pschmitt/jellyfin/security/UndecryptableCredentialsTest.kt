package dev.pschmitt.jellyfin.security

import android.content.Context
import androidx.security.crypto.MasterKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.pschmitt.jellyfin.di.SecureCredentialStoreModule
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import java.security.KeyStore
import java.security.ProviderException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The state after Android restored the encrypted file on a device that doesn't have its key. */
@RunWith(AndroidJUnit4::class)
class UndecryptableCredentialsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = context.getSharedPreferences("undecryptable_test", Context.MODE_PRIVATE)
    private val appPreferences = AppPreferences(settings)
    private val rawPrefs
        get() = context.getSharedPreferences(EncryptedPrefsFile.NAME, Context.MODE_PRIVATE)

    @Before
    @After
    fun cleanUp() {
        settings.edit().clear().commit()
        context.deleteSharedPreferences(EncryptedPrefsFile.NAME)
        deleteMasterKey()
    }

    @Test
    fun startsWithAnEmptyStoreWhenTheKeyIsAnother() {
        openStore().putStringBlocking("sonarr_api_key", "secret")
        settings.edit().putString("pref_theme", "dark").commit()
        deleteMasterKey()

        val store = openStore()

        assertNull(store.getString("sonarr_api_key"))
        assertFalse(store.contains("sonarr_api_key"))
        assertTrue(appPreferences.getValue(appPreferences.credentialsLost))
        assertEquals("dark", settings.getString("pref_theme", null))

        store.putStringBlocking("sonarr_api_key", "new")
        assertEquals("new", openStore().getString("sonarr_api_key"))
    }

    @Test
    fun startsWithAnEmptyStoreWhenTheFileIsDamaged() {
        openStore().putStringBlocking("sonarr_api_key", "secret")
        val editor = rawPrefs.edit()
        rawPrefs.all.keys
            .filter { it.endsWith("keyset__") }
            .forEach { editor.putString(it, "00ff") }
        editor.commit()

        assertNull(openStore().getString("sonarr_api_key"))
        assertTrue(appPreferences.getValue(appPreferences.credentialsLost))
    }

    @Test
    fun keepsReadableCredentials() {
        openStore().putStringBlocking("sonarr_api_key", "secret")

        assertEquals("secret", openStore().getString("sonarr_api_key"))
        assertFalse(appPreferences.getValue(appPreferences.credentialsLost))
    }

    @Test
    fun keepsTheFileWhenTheKeystoreFails() {
        openStore().putStringBlocking("sonarr_api_key", "secret")

        assertThrows(ProviderException::class.java) {
            EncryptedPrefsFile.open(
                context,
                onReset = { error("must not reset") },
                create = { throw ProviderException("Keystore operation failed") },
            )
        }

        assertEquals("secret", openStore().getString("sonarr_api_key"))
    }

    @Test
    fun dropsOnlyTheValueThatCannotBeRead() {
        val store = openStore()
        store.putStringBlocking("sonarr_api_key", "one")
        val sonarrEntry = rawPrefs.all.keys.single { !it.startsWith("__androidx") }
        store.putStringBlocking("radarr_api_key", "two")
        val radarrValue =
            rawPrefs.all.entries.single {
                !it.key.startsWith("__androidx") && it.key != sonarrEntry
            }
        // A value is bound to its entry, so one that belongs elsewhere fails to decrypt.
        rawPrefs.edit().putString(sonarrEntry, radarrValue.value as String).commit()

        assertNull(store.getString("sonarr_api_key"))
        assertFalse(store.contains("sonarr_api_key"))
        assertEquals("two", store.getString("radarr_api_key"))
        assertTrue(appPreferences.getValue(appPreferences.credentialsLost))
    }

    private fun openStore() =
        SecureCredentialStore(
            SecureCredentialStoreModule.provideEncryptedSharedPreferences(context, appPreferences),
            appPreferences,
        )

    private fun deleteMasterKey() {
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
            deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
        }
    }
}

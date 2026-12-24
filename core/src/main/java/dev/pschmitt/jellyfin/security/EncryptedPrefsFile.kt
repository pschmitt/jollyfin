package dev.pschmitt.jellyfin.security

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.KeyStoreException
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.IOException
import java.security.KeyStore
import javax.crypto.AEADBadTagException

/**
 * Opens the file behind [SecureCredentialStore]. Its key lives in the Android Keystore and never
 * leaves the device, so a copy of the file from a backup or another phone can't be decrypted.
 */
object EncryptedPrefsFile {
    const val NAME = "jollyfin_secure_prefs"
    private const val TAG = "EncryptedPrefsFile"
    private const val RETRY_DELAY_MILLIS = 200L

    /**
     * If the content can't be decrypted for good, starts over with an empty file and calls
     * [onReset]. Every other error is thrown and leaves the file alone: the Keystore can fail
     * temporarily, and that must not cost the user their saved credentials.
     */
    fun open(
        context: Context,
        onReset: () -> Unit,
        create: (Context) -> SharedPreferences = ::create,
    ): SharedPreferences {
        try {
            return create(context)
        } catch (e: Exception) {
            if (!e.meansUnreadable()) throw e
            Log.w(TAG, "Could not decrypt the saved credentials, trying once more", e)
        }
        Thread.sleep(RETRY_DELAY_MILLIS)
        try {
            return create(context)
        } catch (e: Exception) {
            if (!e.meansUnreadable()) throw e
            Log.e(TAG, "Saved credentials can't be decrypted, starting with an empty store", e)
            onReset()
            context.deleteSharedPreferences(NAME)
            if (e.meansKeyUnusable()) deleteMasterKey()
        }
        return create(context)
    }

    private fun create(context: Context): SharedPreferences {
        val masterKey =
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()

        return EncryptedSharedPreferences.create(
            context,
            NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    // Used for this file only.
    private fun deleteMasterKey() {
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
            deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
        }
    }
}

/**
 * Whether opening the encrypted file failed because of what is in it (encrypted with another key,
 * or damaged: Tink reports that as an [IOException]) or because its key is gone for good.
 */
internal fun Throwable.meansUnreadable(): Boolean =
    this is IOException || causes().any { it is AEADBadTagException } || meansKeyUnusable()

private fun Throwable.meansKeyUnusable(): Boolean =
    causes().any {
        it is KeyPermanentlyInvalidatedException ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                it is KeyStoreException &&
                it.numericErrorCode == KeyStoreException.ERROR_KEY_CORRUPTED)
    }

private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { it.cause }.take(10)

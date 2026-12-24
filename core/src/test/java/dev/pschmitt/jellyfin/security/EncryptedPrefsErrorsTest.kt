package dev.pschmitt.jellyfin.security

import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EncryptedPrefsErrorsTest {
    @Test
    fun `content from another key or damaged content is unreadable`() {
        assertTrue(AEADBadTagException().meansUnreadable())
        assertTrue(GeneralSecurityException(AEADBadTagException()).meansUnreadable())
        assertTrue(IOException("invalid keyset").meansUnreadable())
    }

    @Test
    fun `Keystore trouble is not a reason to drop credentials`() {
        assertFalse(ProviderException("Keystore operation failed").meansUnreadable())
        assertFalse(KeyStoreException("system error").meansUnreadable())
        assertFalse(InvalidKeyException(KeyStoreException("busy")).meansUnreadable())
        assertFalse(IllegalStateException(IOException("keystore not loaded")).meansUnreadable())
    }
}

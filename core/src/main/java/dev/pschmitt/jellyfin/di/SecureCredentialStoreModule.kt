package dev.pschmitt.jellyfin.di

import android.content.Context
import android.content.SharedPreferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.pschmitt.jellyfin.security.EncryptedPrefs
import dev.pschmitt.jellyfin.security.EncryptedPrefsFile
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecureCredentialStoreModule {
    // Qualified with @EncryptedPrefs to avoid colliding with the unqualified, plaintext
    // SharedPreferences binding SharedPreferencesModule provides for AppPreferences - Hilt would
    // otherwise see two providers for the same SharedPreferences type and fail to resolve either.
    @EncryptedPrefs
    @Singleton
    @Provides
    fun provideEncryptedSharedPreferences(
        @ApplicationContext context: Context,
        appPreferences: AppPreferences,
    ): SharedPreferences =
        EncryptedPrefsFile.open(
            context,
            onReset = { appPreferences.setValue(appPreferences.credentialsLost, true) },
        )
}

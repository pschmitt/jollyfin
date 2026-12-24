package dev.pschmitt.jellyfin.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.content.Context
import android.os.ParcelFileDescriptor
import dev.pschmitt.jellyfin.settings.domain.AppPreferences

/**
 * Android's own backup and phone-to-phone transfer (not the backup file from Settings, that is
 * [BackupManager]). Which files are part of it is set in res/xml/data_extraction_rules.xml. This
 * drops the few settings in the restored file that only make sense on the old device.
 */
class SystemBackupAgent : BackupAgent() {
    // Not called: the manifest sets fullBackupOnly.
    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput?,
        newState: ParcelFileDescriptor?,
    ) = Unit

    override fun onRestore(
        data: BackupDataInput?,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?,
    ) = Unit

    override fun onRestoreFinished() {
        val prefs = getSharedPreferences(packageName + "_preferences", Context.MODE_PRIVATE)
        dropDeviceSettings(AppPreferences(prefs))
    }

    companion object {
        fun dropDeviceSettings(appPreferences: AppPreferences) {
            appPreferences.sharedPreferences
                .edit()
                // Two phones with one id would be a single device to remote management.
                .remove(appPreferences.thisDeviceId.backendName)
                // These point into the database, which is not restored.
                .remove(appPreferences.currentServer.backendName)
                .remove(appPreferences.currentProfileId.backendName)
                .remove(appPreferences.pendingRestoreDownloads.backendName)
                // Access to the folder was granted on the old device only.
                .remove(appPreferences.autoBackupFolderUri.backendName)
                .remove(appPreferences.credentialsLost.backendName)
                .commit()
        }
    }
}

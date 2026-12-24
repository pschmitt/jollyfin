package dev.pschmitt.jellyfin.presentation.settings.profiles

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.pschmitt.jellyfin.api.pvr.PvrService
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.viewmodels.LostCredentials

@Composable
fun LostCredentialsDialog(
    lost: LostCredentials,
    onOpenProfiles: () -> Unit,
    onDismiss: () -> Unit,
) {
    val services = lost.services.map { stringResource(it.nameRes()) }
    val paragraphs =
        listOfNotNull(
            stringResource(CoreR.string.lost_credentials_text),
            services
                .takeIf { it.isNotEmpty() }
                ?.let {
                    stringResource(CoreR.string.lost_credentials_services, it.joinToString(", "))
                },
            if (lost.cliToken) stringResource(CoreR.string.lost_credentials_cli) else null,
        )
    AlertDialog(
        title = { Text(text = stringResource(CoreR.string.lost_credentials_title)) },
        text = { Text(text = paragraphs.joinToString("\n\n")) },
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onOpenProfiles) {
                Text(text = stringResource(CoreR.string.lost_credentials_open))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = stringResource(CoreR.string.close)) }
        },
    )
}

private fun PvrService.nameRes(): Int =
    when (this) {
        PvrService.SONARR -> CoreR.string.integrations_sonarr
        PvrService.RADARR -> CoreR.string.integrations_radarr
        PvrService.SEERR -> CoreR.string.integrations_seerr
    }

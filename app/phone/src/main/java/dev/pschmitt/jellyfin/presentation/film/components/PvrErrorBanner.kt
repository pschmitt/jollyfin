package dev.pschmitt.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.presentation.theme.JollyfinTheme

/**
 * Says in one box why Sonarr, Radarr or Seerr could not be used, instead of passing off what is
 * missing as an empty list. The [messages] name the service (see `mapPvrError`).
 */
@Composable
fun PvrErrorBanner(messages: List<String>, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (messages.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp)) {
            messages.forEach { message ->
                Row(
                    modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_alert_circle),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(text = message, style = MaterialTheme.typography.bodyMedium)
                }
            }
            TextButton(
                onClick = onRetry,
                modifier = Modifier.align(Alignment.End),
                colors =
                    ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_refresh_cw),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(CoreR.string.pvr_try_again))
            }
        }
    }
}

@Composable
@Preview
private fun PvrErrorBannerPreview() {
    JollyfinTheme {
        PvrErrorBanner(
            messages = listOf("Sonarr is behind a sign-in page, so Jollyfin can't read it."),
            onRetry = {},
        )
    }
}

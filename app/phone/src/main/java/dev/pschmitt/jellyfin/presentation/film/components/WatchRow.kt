package dev.pschmitt.jellyfin.presentation.film.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.models.JollyfinEpisode
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinShow

/** "45 min", "2 h" or "1 h 50 min". */
@Composable
fun durationText(minutes: Int): String =
    when {
        minutes < 60 -> stringResource(CoreR.string.time_minutes, minutes)
        minutes % 60 == 0 -> stringResource(CoreR.string.time_hours, minutes / 60)
        else -> stringResource(CoreR.string.time_hours_minutes, minutes / 60, minutes % 60)
    }

/** What people call the item: an episode goes by its series. */
val JollyfinItem.watchTitle: String
    get() = if (this is JollyfinEpisode) seriesName else name

/** "S1:E2 - Pilot" for an episode, null for everything else. */
@Composable
fun episodeText(item: JollyfinItem): String? =
    (item as? JollyfinEpisode)?.let {
        stringResource(
            CoreR.string.episode_name_extended,
            it.parentIndexNumber,
            it.indexNumber,
            it.name,
        )
    }

/** A landscape picture of the item, whether it comes from the server or from this device. */
@Composable
fun WideImage(item: JollyfinItem, modifier: Modifier = Modifier, large: Boolean = false) {
    val context = LocalContext.current
    val images = item.images
    val uri =
        when {
            item !is JollyfinEpisode -> images.backdrop ?: images.primary
            large -> images.showBackdrop ?: images.backdrop ?: images.primary
            else -> images.primary ?: images.showBackdrop
        }
    // Pictures of downloads are stored as a path inside the app's own files directory.
    val model =
        if (uri != null && uri.scheme == null) {
            Uri.Builder()
                .appendEncodedPath("${context.filesDir}")
                .appendEncodedPath(uri.path)
                .build()
        } else {
            uri
        }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        // Stays visible if there is no picture or it can't be loaded.
        Icon(
            painter =
                painterResource(
                    if (item is JollyfinShow || item is JollyfinEpisode) CoreR.drawable.ic_tv
                    else CoreR.drawable.ic_film
                ),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(if (large) 56.dp else 24.dp),
        )
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** How far something got. Purely visual: the text next to it says the same. */
@Composable
fun WatchedBar(fraction: Float, height: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                .background(MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.primary)
        )
    }
}

/** Picture, title and one line about it - the row used on Watch and Find. */
@Composable
fun WatchRow(
    item: JollyfinItem,
    supportingText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageSize: DpSize = DpSize(116.dp, 70.dp),
    imageRadius: Dp = 8.dp,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(imageSize).clip(RoundedCornerShape(imageRadius))) {
            WideImage(item = item, modifier = Modifier.fillMaxSize())
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.watchTitle,
                style = titleStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            listOfNotNull(episodeText(item), supportingText).forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

@Composable
fun PlayIconButton(item: JollyfinItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = painterResource(CoreR.drawable.ic_play_filled),
            contentDescription = stringResource(CoreR.string.action_play_item, item.watchTitle),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** Folds the rest of a long list in or out. */
@Composable
fun ShowMoreButton(
    hiddenCount: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        ButtonContent(
            icon = if (expanded) CoreR.drawable.ic_chevron_up else CoreR.drawable.ic_chevron_down,
            text =
                if (expanded) stringResource(CoreR.string.action_show_less)
                else stringResource(CoreR.string.action_show_more, hiddenCount),
        )
    }
}

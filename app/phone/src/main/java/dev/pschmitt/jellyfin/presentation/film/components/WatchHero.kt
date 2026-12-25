package dev.pschmitt.jellyfin.presentation.film.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.utils.isStarted
import dev.pschmitt.jellyfin.utils.minutesLeft
import dev.pschmitt.jellyfin.utils.ticksToMinutes
import dev.pschmitt.jellyfin.utils.watchedFraction

/** What the button next to "Resume" does. */
enum class HeroDownload {
    /** The item can't be downloaded, so there is no button. */
    UNAVAILABLE,
    AVAILABLE,
    RUNNING,
    DONE,
}

/** An icon and its label, for every button on the redesigned pages. */
@Composable
fun ButtonContent(@DrawableRes icon: Int, text: String) {
    Icon(painter = painterResource(icon), contentDescription = null, Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text = text, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The top of the Watch page: the title that was watched last, one tap away from going on. */
@Composable
fun WatchHero(
    item: JollyfinItem,
    download: HeroDownload,
    imageHeight: Dp,
    itemsPadding: PaddingValues,
    onPlayClick: () -> Unit,
    onItemClick: () -> Unit,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        WideImage(
            item = item,
            large = true,
            modifier = Modifier.fillMaxWidth().height(imageHeight).clickable(onClick = onItemClick),
        )
        Column(modifier = Modifier.padding(itemsPadding).padding(top = 18.dp)) {
            Text(
                text = item.watchTitle,
                // Long titles would otherwise push the button off a small screen.
                style =
                    if (item.watchTitle.length <= 16) MaterialTheme.typography.displayMedium
                    else MaterialTheme.typography.displaySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onItemClick).semantics { heading() },
            )
            Spacer(Modifier.height(8.dp))
            listOfNotNull(
                    episodeText(item),
                    when {
                        !item.isStarted -> stringResource(CoreR.string.home_up_next)
                        ticksToMinutes(item.playbackPositionTicks) == 0 ->
                            stringResource(CoreR.string.home_just_started)
                        else ->
                            stringResource(
                                CoreR.string.home_stopped_at,
                                durationText(ticksToMinutes(item.playbackPositionTicks)),
                            )
                    },
                )
                .forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            Spacer(Modifier.height(12.dp))
            if (item.isStarted) {
                WatchedBar(fraction = item.watchedFraction, height = 5.dp)
                Spacer(Modifier.height(14.dp))
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.widthIn(max = 480.dp),
            ) {
                Button(
                    onClick = onPlayClick,
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.weight(1f).height(56.dp).testTag("e2e-home-resume"),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_play_filled),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = playText(item),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HeroDownloadButton(download = download, onClick = onDownloadClick)
            }
        }
    }
}

@Composable
private fun playText(item: JollyfinItem): String {
    val minutes = item.minutesLeft?.let { durationText(it) }
    return when {
        minutes == null -> stringResource(CoreR.string.action_play)
        item.isStarted -> stringResource(CoreR.string.action_resume_left, minutes)
        else -> stringResource(CoreR.string.action_play_length, minutes)
    }
}

@Composable
private fun HeroDownloadButton(download: HeroDownload, onClick: () -> Unit) {
    if (download == HeroDownload.UNAVAILABLE) return
    OutlinedIconButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(56.dp),
    ) {
        if (download == HeroDownload.RUNNING) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp), strokeWidth = 2.dp)
        }
        Icon(
            painter =
                painterResource(
                    if (download == HeroDownload.DONE) CoreR.drawable.ic_check
                    else CoreR.drawable.ic_download
                ),
            contentDescription =
                stringResource(
                    when (download) {
                        HeroDownload.DONE -> CoreR.string.downloads_ready
                        HeroDownload.RUNNING -> CoreR.string.downloads_on_the_way
                        else -> CoreR.string.download_button_description
                    }
                ),
            modifier = Modifier.size(if (download == HeroDownload.RUNNING) 18.dp else 22.dp),
        )
    }
}

/** Takes the hero's place while nothing was started. */
@Composable
fun WatchEmptyHero(onFindClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(CoreR.string.home_empty_title),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(CoreR.string.home_empty_message),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onFindClick,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.padding(top = 6.dp).height(56.dp),
        ) {
            ButtonContent(
                icon = CoreR.drawable.ic_search,
                text = stringResource(CoreR.string.home_empty_action),
            )
        }
    }
}

/** Says that the server can't be reached, with the two ways to go on. */
@Composable
fun ConnectionNotice(
    message: String?,
    onRetryClick: () -> Unit,
    onOfflineClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(CoreR.string.home_no_connection),
                style = MaterialTheme.typography.titleMedium,
            )
            if (!message.isNullOrBlank()) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoticeButton(
                    icon = CoreR.drawable.ic_rotate_ccw,
                    text = stringResource(CoreR.string.retry),
                    onClick = onRetryClick,
                )
                NoticeButton(
                    icon = CoreR.drawable.ic_server_off,
                    text = stringResource(CoreR.string.action_work_offline),
                    onClick = onOfflineClick,
                )
            }
        }
    }
}

/** A button on a yellow card, where the usual colors would be unreadable. */
@Composable
fun NoticeButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.onTertiaryContainer),
        colors =
            ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        ButtonContent(icon = icon, text = text)
    }
}

/**
 * Search and settings, floating over the picture at the top of the Watch page. In offline mode also
 * the way back online.
 */
@Composable
fun WatchActions(
    isOffline: Boolean,
    onOfflineClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isOffline) {
                Row(
                    modifier =
                        Modifier.height(48.dp)
                            .clickable(
                                onClickLabel = stringResource(CoreR.string.offline_mode_go_online),
                                role = Role.Button,
                                onClick = onOfflineClick,
                            )
                            .padding(start = 14.dp, end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_server_off),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(CoreR.string.home_offline),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            IconButton(onClick = onSearchClick, modifier = Modifier.size(48.dp)) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_search),
                    contentDescription = stringResource(CoreR.string.action_search),
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.size(48.dp).testTag("e2e-settings-button"),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_settings),
                    contentDescription = stringResource(CoreR.string.title_settings),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

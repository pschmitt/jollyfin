package dev.pschmitt.jellyfin.presentation.film

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.film.presentation.search.SearchAction
import dev.pschmitt.jellyfin.film.presentation.search.SearchState
import dev.pschmitt.jellyfin.film.presentation.search.SearchViewModel
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinPerson
import dev.pschmitt.jellyfin.models.JollyfinShow
import dev.pschmitt.jellyfin.models.SeerrMediaType
import dev.pschmitt.jellyfin.models.SeerrSearchItem
import dev.pschmitt.jellyfin.presentation.film.components.PlayIconButton
import dev.pschmitt.jellyfin.presentation.film.components.PvrErrorBanner
import dev.pschmitt.jellyfin.presentation.film.components.SectionServiceIcons
import dev.pschmitt.jellyfin.presentation.film.components.SeerrResultRow
import dev.pschmitt.jellyfin.presentation.film.components.WatchRow
import dev.pschmitt.jellyfin.presentation.film.components.durationText
import dev.pschmitt.jellyfin.presentation.utils.LocalOfflineMode
import dev.pschmitt.jellyfin.presentation.utils.isPlayable
import dev.pschmitt.jellyfin.presentation.utils.playItem
import dev.pschmitt.jellyfin.presentation.utils.rememberSafePadding
import dev.pschmitt.jellyfin.utils.isStarted
import dev.pschmitt.jellyfin.utils.minutesLeft
import kotlinx.coroutines.delay

private val TIME_CHOICES = listOf(null, 30, 60, 120)

@Composable
fun FindScreen(
    onItemClick: (JollyfinItem) -> Unit,
    onPersonClick: (JollyfinPerson) -> Unit,
    onSeerrItemClick: (SeerrSearchItem) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    FindScreenLayout(
        state = state,
        onPlayClick = context::playItem,
        onAction = { action ->
            when (action) {
                is SearchAction.OnItemClick -> onItemClick(action.item)
                is SearchAction.OnPersonClick -> onPersonClick(action.person)
                is SearchAction.OnSeerrItemClick -> onSeerrItemClick(action.item)
                else -> viewModel.onAction(action)
            }
        },
    )
}

@Composable
internal fun FindScreenLayout(
    state: SearchState,
    onPlayClick: (JollyfinItem) -> Unit,
    onAction: (SearchAction) -> Unit,
) {
    val safePadding = rememberSafePadding(handleStartInsets = false)
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf(state.query) }
    var maxMinutes by rememberSaveable { mutableStateOf(state.maxMinutes) }

    LaunchedEffect(query) {
        // Wait for a pause in typing, but not after clearing the field.
        if (query.isNotBlank()) delay(minOf(50L + query.length * 50L, 300L))
        onAction(SearchAction.Search(query))
    }
    LaunchedEffect(maxMinutes) {
        if (maxMinutes != state.maxMinutes) onAction(SearchAction.SetMaxMinutes(maxMinutes))
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(
                    start = safePadding.start + 20.dp,
                    top = safePadding.top + 14.dp,
                    end = safePadding.end + 20.dp,
                )
                .testTag("e2e-find-screen")
    ) {
        Text(
            text = stringResource(CoreR.string.nav_find),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.size(10.dp))
        FindField(
            query = query,
            canClear = query.isNotEmpty() || maxMinutes != null,
            onQueryChange = { query = it },
            onClear = {
                query = ""
                maxMinutes = null
            },
            onSubmit = { focusManager.clearFocus() },
        )
        Spacer(Modifier.size(14.dp))
        TimeFilter(selected = maxMinutes, onSelect = { maxMinutes = it })
        Text(
            text = summary(state, isOffline = LocalOfflineMode.current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier.padding(top = 14.dp, bottom = 4.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                },
        )
        Results(
            state = state,
            bottomPadding = safePadding.bottom + 16.dp,
            onPlayClick = onPlayClick,
            onAction = onAction,
        )
    }
}

@Composable
private fun FindField(
    query: String,
    canClear: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
) {
    val label = stringResource(CoreR.string.find_field_label)
    val style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp)
    val fieldColor = MaterialTheme.colorScheme.surfaceContainerHighest
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier.fillMaxWidth().testTag("e2e-find-field").semantics {
                contentDescription = label
            },
        textStyle = style.copy(fontWeight = FontWeight.SemiBold),
        placeholder = {
            Text(
                text = stringResource(CoreR.string.find_placeholder),
                style = style.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(painter = painterResource(CoreR.drawable.ic_search), contentDescription = null)
        },
        trailingIcon =
            if (canClear) {
                {
                    IconButton(onClick = onClear) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_x),
                            contentDescription = stringResource(CoreR.string.find_clear),
                        )
                    }
                }
            } else {
                null
            },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        shape = MaterialTheme.shapes.large,
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = fieldColor,
                unfocusedContainerColor = fieldColor,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    )
}

@Composable
private fun TimeFilter(selected: Int?, onSelect: (Int?) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(CoreR.drawable.ic_clock),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(CoreR.string.find_i_have),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        )
    }
    Row(
        modifier = Modifier.padding(top = 8.dp).widthIn(max = 560.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TIME_CHOICES.forEach { minutes ->
            val isSelected = minutes == selected
            Box(
                modifier =
                    Modifier.weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(minutes) },
                        )
                        .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text =
                        minutes?.let { durationText(it) }
                            ?: stringResource(CoreR.string.find_any_time),
                    style = MaterialTheme.typography.labelLarge,
                    color =
                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One line that says what the list below is, or why it is empty. */
@Composable
private fun summary(state: SearchState, isOffline: Boolean): String {
    val count = state.visibleItems.size
    val startedFirst = state.visibleItems.any { it.isStarted }
    return when {
        state.loading -> stringResource(CoreR.string.find_looking)
        state.failed -> stringResource(CoreR.string.find_failed)
        count > 0 && state.maxMinutes != null ->
            pluralStringResource(
                if (startedFirst) CoreR.plurals.find_fit_started_first else CoreR.plurals.find_fit,
                count,
                count,
            )
        count > 0 && state.query.isNotBlank() ->
            pluralStringResource(
                if (startedFirst) CoreR.plurals.find_titles_started_first
                else CoreR.plurals.find_titles,
                count,
                count,
            )
        count > 0 -> stringResource(CoreR.string.find_nothing_yet)
        state.query.isBlank() && isOffline && state.maxMinutes == null ->
            stringResource(CoreR.string.find_nothing_offline)
        state.maxMinutes != null -> stringResource(CoreR.string.find_nothing_fits)
        state.query.isBlank() -> stringResource(CoreR.string.find_nothing_yet)
        state.people.isNotEmpty() -> stringResource(CoreR.string.find_people)
        else -> stringResource(CoreR.string.find_nothing_found)
    }
}

@Composable
private fun Results(
    state: SearchState,
    bottomPadding: Dp,
    onPlayClick: (JollyfinItem) -> Unit,
    onAction: (SearchAction) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding),
    ) {
        items(items = state.visibleItems, key = { it.id }) { item ->
            WatchRow(
                item = item,
                supportingText = resultText(item),
                onClick = { onAction(SearchAction.OnItemClick(item)) },
                imageSize = DpSize(132.dp, 79.dp),
                imageRadius = 10.dp,
                titleStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                modifier = Modifier.animateItem(),
            ) {
                if (item.isPlayable) {
                    PlayIconButton(item = item, onClick = { onPlayClick(item) })
                }
            }
        }
        // People and things that aren't on the server yet have no length to compare.
        if (state.maxMinutes == null) {
            if (state.people.isNotEmpty()) {
                item(key = "people") {
                    Text(
                        text = stringResource(CoreR.string.find_people),
                        style = MaterialTheme.typography.titleLarge,
                        modifier =
                            Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                items(items = state.people, key = { "person-${it.id}" }) { person ->
                    PersonRow(
                        person = person,
                        onClick = { onAction(SearchAction.OnPersonClick(person)) },
                    )
                }
            }
            state.seerrError?.let { message ->
                item(key = "seerr-error") {
                    PvrErrorBanner(
                        messages = listOf(message),
                        onRetry = { onAction(SearchAction.Search(state.query)) },
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
            if (state.seerrResults.isNotEmpty()) {
                item(key = "seerr") {
                    Row(
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionServiceIcons(listOf(CoreR.drawable.ic_seerr))
                        Text(
                            text = stringResource(CoreR.string.media_seerr_section),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                }
                items(
                    items = state.seerrResults,
                    key = { "seerr-${it.mediaType}-${it.tmdbId}" },
                ) { item ->
                    SeerrResultRow(
                        item = item,
                        requestedThisSession = false,
                        queueStatus =
                            if (item.mediaType == SeerrMediaType.MOVIE) {
                                state.radarrQueueStatus[item.tmdbId]
                            } else {
                                null
                            },
                        onClick = { onAction(SearchAction.OnSeerrItemClick(item)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun resultText(item: JollyfinItem): String? {
    val minutes = item.minutesLeft?.let { durationText(it) }
    return when {
        item is JollyfinShow -> stringResource(CoreR.string.find_series)
        minutes == null -> null
        item.isStarted -> stringResource(CoreR.string.find_started, minutes)
        else -> minutes
    }
}

@Composable
private fun PersonRow(person: JollyfinPerson, onClick: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier.size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_user),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
            person.images.primary?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column {
            Text(text = person.name, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(CoreR.string.find_person),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

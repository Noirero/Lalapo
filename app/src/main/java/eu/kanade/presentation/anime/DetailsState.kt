package eu.kanade.presentation.anime

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.ui.anime.AnimeViewModel
import kotlinx.coroutines.launch
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.source.model.StubSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.isLocal

internal data class DetailsOptions(
    val layout: String,
    val offline: Boolean,
    val next: Episode?,
    val openSettings: (Int) -> Unit,
    val reset: suspend () -> Boolean,
)

internal enum class DetailsEmpty { Episodes, Seasons, Filtered, Offline, Source }

internal fun DetailsOptions.canPlay(state: AnimeViewModel.State.Success, episode: Episode): Boolean =
    state.anime.isLocal() || (!offline && state.source !is StubSource) ||
        state.episodes.any { it.id == episode.id && it.isDownloaded }

internal fun detailsEmpty(
    type: FetchType,
    visible: Int,
    refreshing: Boolean,
    stub: Boolean,
    offlineWithoutFiles: Boolean,
    filtered: Boolean,
): DetailsEmpty? = when {
    refreshing -> null
    visible == 0 && filtered && !offlineWithoutFiles -> DetailsEmpty.Filtered
    stub -> DetailsEmpty.Source
    visible > 0 -> null
    offlineWithoutFiles -> DetailsEmpty.Offline
    type == FetchType.Seasons -> DetailsEmpty.Seasons
    else -> DetailsEmpty.Episodes
}

@Composable
internal fun DetailsNotice(
    state: AnimeViewModel.State.Success,
    options: DetailsOptions,
    refresh: () -> Unit,
) {
    val empty = remember(state, options.offline) {
        val seasons = state.anime.fetchType == FetchType.Seasons
        val visible = if (seasons) state.processedSeasons.size else state.processedEpisodes.size
        val noFiles = options.offline && !state.anime.isLocal() && if (seasons) {
            state.seasons.none { it.downloadCount > 0 || it.isLocal }
        } else {
            state.episodes.none { it.isDownloaded }
        }
        detailsEmpty(
            state.anime.fetchType,
            visible,
            state.isRefreshingData,
            state.source is StubSource,
            noFiles,
            state.filterActive,
        )
    } ?: return
    DetailsMessage(empty, options.reset, refresh)
}

@Composable
internal fun DetailsMessage(empty: DetailsEmpty, reset: suspend () -> Boolean, refresh: () -> Unit) {
    val scope = rememberCoroutineScope()
    var resetting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val label = when (empty) {
        DetailsEmpty.Episodes -> AMMR.strings.details_no_episodes
        DetailsEmpty.Seasons -> AMMR.strings.details_no_seasons
        DetailsEmpty.Filtered -> AMMR.strings.details_filtered
        DetailsEmpty.Source -> AMMR.strings.details_source
        DetailsEmpty.Offline -> AMMR.strings.details_offline
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (failed) Text(stringResource(AMMR.strings.details_reset_failed))
            if (empty == DetailsEmpty.Filtered) {
                Button(
                    modifier = Modifier.heightIn(min = 48.dp),
                    enabled = !resetting,
                    onClick = {
                        resetting = true
                        scope.launch {
                            failed = !reset()
                            resetting = false
                        }
                    },
                ) { Text(stringResource(AMMR.strings.details_reset)) }
            } else if (empty != DetailsEmpty.Offline && empty != DetailsEmpty.Source) {
                Button(onClick = refresh, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(MR.strings.action_retry))
                }
            }
        }
    }
}

@Composable
internal fun DetailsSnackbar(host: SnackbarHostState, refresh: () -> Unit) {
    // The existing source fetch posts a plain snackbar. Preserve tracker and library prompts verbatim.
    val notices = listOf(
        stringResource(AYMR.strings.episode_settings_updated),
        stringResource(AYMR.strings.season_settings_updated),
        stringResource(AMMR.strings.episode_update_failed),
        stringResource(AYMR.strings.no_episodes_error),
        stringResource(AYMR.strings.no_seasons_error),
    )
    SnackbarHost(host) { data ->
        val message = data.visuals
        if (message.withDismissAction || message.actionLabel != null || message.message in notices) {
            Snackbar(data)
        } else {
            Snackbar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                action = {
                    TextButton(onClick = {
                        data.dismiss()
                        refresh()
                    }) { Text(stringResource(MR.strings.action_retry)) }
                },
            ) {
                Text(stringResource(AMMR.strings.details_retry) + "\n" + message.message)
            }
        }
    }
}

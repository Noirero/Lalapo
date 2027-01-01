package eu.kanade.presentation.anime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.presentation.anime.components.watchingProgress
import eu.kanade.presentation.components.DownloadDropdownMenu
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun DetailsLoading(layout: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.statusBarsPadding().fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = if (layout == ThemeKeys.COMPACT) 180.dp else 320.dp)
                .background(colors.surfaceContainer, MaterialTheme.shapes.large),
        )
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
    }
}

@Composable
internal fun DetailsHero(
    anime: Anime,
    sourceName: String,
    layout: String,
    top: Dp,
    onCover: () -> Unit,
    airing: String? = null,
    search: (String, Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val centered = layout == ThemeKeys.EXPRESSIVE
    val placeholder = ColorPainter(colors.surfaceVariant)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = top + 6.dp, bottom = 10.dp)) {
        val width = if (centered) 172.dp else minOf(132.dp, maxWidth * 0.33f)
        val wideCards = centered || maxWidth - width >= 228.dp
        val cover: @Composable () -> Unit = {
            AsyncImage(
                model = anime,
                contentDescription = stringResource(AMMR.strings.details_cover),
                placeholder = placeholder,
                error = placeholder,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(width).aspectRatio(0.74f).clip(MaterialTheme.shapes.large)
                    .border(1.dp, colors.outline.copy(alpha = 0.65f), MaterialTheme.shapes.large)
                    .clickable(onClick = onCover),
            )
        }
        val info: @Composable () -> Unit = {
            Column(
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                @Composable
                fun label(text: String, style: TextStyle, global: Boolean) {
                    Box(
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).combinedClickable(
                            onClick = { search(text, global) },
                            onLongClick = { context.copyToClipboard(text, text) },
                        ),
                        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
                    ) {
                        Text(
                            text,
                            color = colors.onSurface,
                            style = style,
                            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                        )
                    }
                }
                label(
                    anime.title.ifBlank {
                        stringResource(MR.strings.unknown_title)
                    },
                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    true,
                )
                if (anime.ogTitle.isNotBlank() && anime.ogTitle != anime.title) {
                    label(anime.ogTitle, MaterialTheme.typography.bodyMedium, true)
                }
                for (name in listOfNotNull(anime.author, anime.artist).filter { it.isNotBlank() }.distinct()) {
                    label(name, MaterialTheme.typography.titleMedium, true)
                }
                if (wideCards) DetailsMetadata(sourceName, anime.status.toInt(), airing, search)
            }
        }
        if (centered) {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                cover()
                info()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Top) {
                    cover()
                    info()
                }
                if (!wideCards) DetailsMetadata(sourceName, anime.status.toInt(), airing, search)
            }
        }
    }
}

@Composable
private fun DetailsMetadata(source: String, status: Int, airing: String?, search: (String, Boolean) -> Unit) {
    val label = when (status) {
        SAnime.ONGOING -> MR.strings.ongoing
        SAnime.COMPLETED -> MR.strings.completed
        SAnime.LICENSED -> MR.strings.licensed
        SAnime.PUBLISHING_FINISHED -> MR.strings.publishing_finished
        SAnime.CANCELLED -> MR.strings.cancelled
        SAnime.ON_HIATUS -> MR.strings.on_hiatus
        SAnime.UPCOMING -> AYMR.strings.upcoming
        else -> MR.strings.unknown
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        val card = Modifier.weight(1f).fillMaxHeight()
        DetailsSurface(card, MaterialTheme.shapes.large) {
            Column(
                Modifier.fillMaxHeight().clickable(enabled = source.isNotBlank()) { search(source, false) }
                    .heightIn(min = 64.dp).padding(10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(AMMR.strings.details_source_label), style = MaterialTheme.typography.labelMedium)
                Text(source.ifBlank { stringResource(MR.strings.unknown) }, style = MaterialTheme.typography.titleSmall)
            }
        }
        DetailsSurface(card, MaterialTheme.shapes.large) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.Center) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        when (status) {
                            SAnime.COMPLETED -> Icons.Outlined.Done
                            SAnime.ONGOING -> Icons.Outlined.Sync
                            else -> Icons.Outlined.Info
                        },
                        null,
                        Modifier.size(16.dp),
                    )
                    Text(stringResource(MR.strings.status), style = MaterialTheme.typography.labelMedium)
                }
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                if (airing != null) Text(airing, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun DetailsActions(
    favorite: Boolean,
    type: FetchType,
    next: Episode?,
    started: Boolean,
    total: Int,
    trackingCount: Int,
    syncing: Boolean,
    onLibrary: () -> Unit,
    onWatch: () -> Unit,
    onTracker: (() -> Unit)?,
    onDownload: ((DownloadAction) -> Unit)?,
    onShare: (() -> Unit)?,
) {
    val button = Modifier.heightIn(min = 52.dp)
    val padding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = onLibrary,
            modifier = button.weight(1f).fillMaxHeight(),
            shape = MaterialTheme.shapes.large,
            contentPadding = padding,
        ) {
            Icon(if (favorite) Icons.Outlined.Done else Icons.Outlined.Add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(if (favorite) MR.strings.in_library else MR.strings.add_to_library),
                textAlign = TextAlign.Center,
            )
        }
        if (type == FetchType.Episodes && (next != null || total == 0)) {
            val label = when {
                next == null -> AMMR.strings.details_unavailable
                started || next.lastSecondSeen > 0 -> AMMR.strings.details_continue
                total == 1 -> AMMR.strings.details_play
                else -> AMMR.strings.details_start
            }
            Button(
                onClick = onWatch,
                enabled = next != null,
                modifier = button.weight(1f).fillMaxHeight(),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                contentPadding = padding,
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(label), textAlign = TextAlign.Center)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onTracker != null) {
            SecondaryAction(
                if (syncing || trackingCount == 0) Icons.Outlined.Sync else Icons.Outlined.Done,
                if (trackingCount == 0) {
                    stringResource(MR.strings.manga_tracking_tab)
                } else {
                    pluralStringResource(MR.plurals.num_trackers, trackingCount, trackingCount)
                },
                Modifier.weight(1f),
                onTracker,
            )
        }
        if (onDownload != null) {
            var open by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                SecondaryAction(
                    Icons.Outlined.Download,
                    stringResource(MR.strings.action_download),
                    Modifier.fillMaxWidth(),
                ) {
                    open = true
                }
                DownloadDropdownMenu(expanded = open, onDismissRequest = {
                    open = false
                }, onDownloadClicked = onDownload)
            }
        }
        if (onShare != null) {
            SecondaryAction(Icons.Outlined.Share, stringResource(MR.strings.action_share), Modifier.weight(1f), onShare)
        }
    }
}

@Composable
private fun SecondaryAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(4.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 4.dp), textAlign = TextAlign.Center)
    }
}

@Composable
internal fun DetailsProgress(watched: Int, total: Int, next: Episode?) {
    val colors = MaterialTheme.colorScheme
    DetailsSurface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(Icons.Outlined.OndemandVideo, null, Modifier.size(20.dp))
                Text(
                    pluralStringResource(AYMR.plurals.anime_num_episodes, total, total),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Box(Modifier.width(1.dp).height(22.dp).background(colors.outlineVariant))
                Icon(Icons.Outlined.Visibility, null, Modifier.size(20.dp))
                Text(
                    stringResource(AMMR.strings.details_watched_count, watched),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                LinearProgressIndicator(
                    progress = { watchingProgress(watched, total) },
                    modifier = Modifier.weight(0.65f).height(6.dp).clip(CircleShape),
                    color = colors.primary,
                    trackColor = colors.primary.copy(alpha = 0.24f),
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
            }
            if (next != null && next.name.isNotBlank()) {
                Text(
                    stringResource(AMMR.strings.details_next, next.name),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

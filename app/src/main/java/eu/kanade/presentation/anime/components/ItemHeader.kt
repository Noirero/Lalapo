package eu.kanade.presentation.anime.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.anime.DetailsSurface
import eu.kanade.tachiyomi.animesource.model.FetchType
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.SECONDARY_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ItemHeader(
    enabled: Boolean,
    itemCount: Int?,
    missingItemsCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // AY -->
    fetchType: FetchType = FetchType.Episodes,
    enhanced: Boolean = false,
    onSettings: ((Int) -> Unit)? = null,
    filterActive: Boolean = false,
    // <-- AY
) {
    val count = if (itemCount == null) {
        stringResource(AYMR.strings.episodes)
    } else {
        val pluralCount = when (fetchType) {
            FetchType.Seasons -> AYMR.plurals.anime_num_seasons
            FetchType.Episodes -> AYMR.plurals.anime_num_episodes
        }
        pluralStringResource(pluralCount, count = itemCount, itemCount)
    }
    if (enhanced && onSettings != null) {
        Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    count,
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    enabled = enabled,
                    onClick = onClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                ) {
                    Text(stringResource(AMMR.strings.details_manage))
                }
            }
            DetailsSurface(Modifier.fillMaxWidth(), MaterialTheme.shapes.extraLarge) {
                Column {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val labels = listOf(MR.strings.action_filter, MR.strings.action_sort, MR.strings.action_display)
                        val icons = listOf(
                            if (filterActive) Icons.Filled.FilterAlt else Icons.Outlined.FilterList,
                            Icons.AutoMirrored.Outlined.Sort,
                            Icons.Outlined.ViewList,
                        )
                        labels.forEachIndexed { index, label ->
                            if (index > 0) VerticalDivider(Modifier.height(24.dp))
                            TextButton(
                                onClick = { onSettings(index) },
                                enabled = enabled,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                val filtering = index == 0 && filterActive
                                if (LocalDensity.current.fontScale <= 1.3f || filtering) {
                                    val active = if (filtering) {
                                        stringResource(AMMR.strings.details_filter_active)
                                    } else {
                                        null
                                    }
                                    Icon(icons[index], active, Modifier.padding(end = 4.dp).size(18.dp))
                                }
                                Text(stringResource(label), textAlign = TextAlign.Center)
                            }
                        }
                    }
                    if (missingItemsCount > 0) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
                            MissingEpisodesWarning(fetchType, missingItemsCount, true)
                        }
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                onClick = onClick,
            )
            .then(if (enhanced) Modifier.heightIn(min = 48.dp) else Modifier)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.extraSmall),
    ) {
        Text(
            text = count,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )

        MissingEpisodesWarning(fetchType, missingItemsCount, enhanced)
    }
}

@Composable
private fun MissingEpisodesWarning(fetchType: FetchType, count: Int, enhanced: Boolean) {
    if (count == 0) {
        return
    }

    // AM -->
    val pluralRes = when (fetchType) {
        FetchType.Seasons -> AMMR.plurals.missing_seasons
        FetchType.Episodes -> AMMR.plurals.missing_episodes
    }
    // <-- AM
    Text(
        text = pluralStringResource(pluralRes, count = count, count),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error.copy(alpha = if (enhanced) 1f else SECONDARY_ALPHA),
    )
}

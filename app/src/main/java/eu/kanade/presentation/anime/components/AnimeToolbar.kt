package eu.kanade.presentation.anime.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.anime.DetailsSurface
import eu.kanade.presentation.anime.DownloadAction
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.DownloadDropdownMenu
import eu.kanade.presentation.components.UpIcon
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun AnimeToolbar(
    title: String,
    hasFilters: Boolean,
    navigateUp: () -> Unit,
    onClickFilter: () -> Unit,
    onClickShare: (() -> Unit)?,
    onClickDownload: ((DownloadAction) -> Unit)?,
    onClickEditCategory: (() -> Unit)?,
    onClickRefresh: () -> Unit,
    onClickMigrate: (() -> Unit)?,
    // AY -->
    onClickSettings: (() -> Unit)?,
    onClickSkipIntro: (() -> Unit)?,
    // <-- AY
    onClickEditNotes: () -> Unit,
    // AM (CUSTOM_INFORMATION) -->
    onClickEditInfo: (() -> Unit)?,
    // <-- AM (CUSTOM_INFORMATION)

    // For action mode
    actionModeCounter: Int,
    onCancelActionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,

    titleAlphaProvider: () -> Float,
    backgroundAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
    enhanced: Boolean = false,
    onWeb: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onInterval: (() -> Unit)? = null,
) {
    val isActionMode = actionModeCounter > 0
    val grouped = enhanced && !isActionMode
    val actions: @Composable RowScope.() -> Unit = {
        var downloadExpanded by remember { mutableStateOf(false) }
        if (onClickDownload != null) {
            val onDismissRequest = { downloadExpanded = false }
            DownloadDropdownMenu(
                expanded = downloadExpanded,
                onDismissRequest = onDismissRequest,
                onDownloadClicked = onClickDownload,
            )
        }

        val filterTint = when {
            !hasFilters -> LocalContentColor.current
            enhanced -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.active
        }
        AppBarActions(
            grouped = grouped,
            actions = buildList {
                if (isActionMode) {
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_select_all),
                            icon = Icons.Outlined.SelectAll,
                            onClick = onSelectAll,
                        ),
                    )
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_select_inverse),
                            icon = Icons.Outlined.FlipToBack,
                            onClick = onInvertSelection,
                        ),
                    )
                    return@buildList
                }
                if (onClickDownload != null) {
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.manga_download),
                            icon = Icons.Outlined.Download,
                            onClick = { downloadExpanded = !downloadExpanded },
                        ),
                    )
                }
                add(
                    AppBar.Action(
                        title = stringResource(
                            if (enhanced &&
                                hasFilters
                            ) {
                                AMMR.strings.details_filter_active
                            } else {
                                MR.strings.action_filter
                            },
                        ),
                        icon = if (enhanced && hasFilters) Icons.Filled.FilterAlt else Icons.Outlined.FilterList,
                        iconTint = filterTint,
                        onClick = onClickFilter,
                    ),
                )
                if (enhanced) {
                    onClickShare?.let {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_share),
                                icon = Icons.Outlined.Share,
                                onClick = it,
                            ),
                        )
                    }
                    onWeb?.let {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_open_in_web_view),
                                onClick = it,
                            ),
                        )
                    }
                    onCopy?.let {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_copy_link),
                                onClick = it,
                            ),
                        )
                    }
                    onInterval?.let {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_set_interval),
                                onClick = it,
                            ),
                        )
                    }
                }
                // AY -->
                if (onClickSkipIntro != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(AYMR.strings.action_change_intro_length),
                            onClick = onClickSkipIntro,
                        ),
                    )
                }
                // <-- AY
                add(
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_webview_refresh),
                        onClick = onClickRefresh,
                    ),
                )
                if (onClickEditCategory != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_edit_categories),
                            onClick = onClickEditCategory,
                        ),
                    )
                }
                if (onClickMigrate != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_migrate),
                            onClick = onClickMigrate,
                        ),
                    )
                }
                if (!enhanced && onClickShare != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_share),
                            onClick = onClickShare,
                        ),
                    )
                }
                // AM (CUSTOM_INFORMATION) -->
                if (onClickEditInfo != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(AMMR.strings.action_edit_info),
                            onClick = onClickEditInfo,
                        ),
                    )
                }
                // <-- AM (CUSTOM_INFORMATION)
                add(
                    AppBar.OverflowAction(
                        title = stringResource(MR.strings.action_notes),
                        onClick = onClickEditNotes,
                    ),
                )
                // AY -->
                if (onClickSettings != null) {
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(AYMR.strings.settings),
                            onClick = onClickSettings,
                        ),
                    )
                }
                // <-- AY
            },
        )
    }
    if (grouped) {
        TopAppBar(
            modifier = modifier.padding(horizontal = 12.dp),
            title = {},
            navigationIcon = {
                DetailsSurface(shape = CircleShape) {
                    IconButton(onClick = navigateUp, modifier = Modifier.size(48.dp)) { UpIcon() }
                }
            },
            actions = {
                DetailsSurface(shape = CircleShape) {
                    Row(content = actions)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
        return
    }
    AppBar(
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, modifier = Modifier.alpha(titleAlphaProvider()))
            }
        },
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme
            .surfaceColorAtElevation(3.dp)
            .copy(alpha = if (isActionMode) 1f else backgroundAlphaProvider()),
        navigateUp = navigateUp,
        actions = actions,
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
    )
}

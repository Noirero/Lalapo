package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.LocalPersonalWallpaper
import eu.kanade.presentation.theme.LocalWallpaperSelection
import eu.kanade.presentation.theme.ModernThemeDefinitions
import eu.kanade.presentation.theme.PaletteSelection
import eu.kanade.presentation.theme.artworkPreset
import eu.kanade.presentation.theme.expressiveColors
import eu.kanade.presentation.theme.modernWallpaperResource
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.ink
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun ModernPicker(
    preset: PalettePreset?,
    source: PaletteSource,
    accent: String,
    amoled: Boolean,
    onPreset: (PalettePreset) -> Unit,
    onPalette: (PaletteSource) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val dynamic = remember(context, dark) { context.expressiveColors(dark) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = preset?.ordinal ?: 0)
    val shape = MaterialTheme.shapes.medium
    Text(
        stringResource(AMMR.strings.theme_swipe),
        Modifier.padding(horizontal = PrefsHorizontalPadding),
        style = MaterialTheme.typography.bodySmall,
    )
    LazyRow(
        modifier = Modifier.selectableGroup(),
        state = state,
        contentPadding = PaddingValues(horizontal = PrefsHorizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(PalettePreset.entries, key = { it.id }) { item ->
            val selected = item == preset
            Column(
                Modifier.width(92.dp).clip(shape)
                    .selectable(selected, role = Role.RadioButton) { onPreset(item) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(144.dp).clip(shape)
                        .then(if (selected) Modifier.border(3.dp, colors.primary, shape) else Modifier),
                ) {
                    Artwork(item, accent, Modifier.matchParentSize())
                    if (selected) {
                        Icon(
                            Icons.Default.Check,
                            null,
                            Modifier.align(Alignment.TopEnd).padding(7.dp)
                                .background(colors.primary, CircleShape).padding(3.dp).size(18.dp),
                            tint = colors.onPrimary,
                        )
                    }
                }
                Text(item.title(), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    if (preset == null) {
        Text(stringResource(AMMR.strings.theme_choose_visual), Modifier.padding(horizontal = PrefsHorizontalPadding))
        return
    }
    val selection = LocalWallpaperSelection.current ?: PaletteSelection(preset, source, accent)
    var open by rememberSaveable { mutableStateOf(false) }
    val panel = colors.surfaceContainer.copy(alpha = 1f)
    Surface(
        modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
        shape = shape,
        color = panel,
        contentColor = panel.ink(colors.onSurface),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Swatches(colors)
            Column(Modifier.weight(1f)) {
                Text(stringResource(AMMR.strings.theme_palette), style = MaterialTheme.typography.titleMedium)
                Text(source.title(), style = MaterialTheme.typography.bodyMedium)
                if (source == PaletteSource.EXPRESSIVE && dynamic == null) {
                    Text(stringResource(AMMR.strings.theme_unavailable))
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
        }
    }
    if (open) {
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val surface = colors.surface.copy(alpha = 1f)
            Surface(Modifier.fillMaxSize(), color = surface, contentColor = surface.ink(colors.onSurface)) {
                Column(Modifier.safeDrawingPadding()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { open = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(MR.strings.action_close))
                        }
                        Text(stringResource(AMMR.strings.theme_palette), style = MaterialTheme.typography.titleLarge)
                    }
                    LazyColumn(
                        Modifier.selectableGroup(),
                        contentPadding = PaddingValues(PrefsHorizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().background(panel, shape).padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Artwork(preset, accent, Modifier.size(56.dp, 88.dp).clip(MaterialTheme.shapes.small))
                                Column {
                                    Text(
                                        preset.title(),
                                        color = panel.ink(colors.onSurface),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        stringResource(AMMR.strings.theme_explanation),
                                        color = panel.ink(colors.onSurface),
                                    )
                                }
                            }
                        }
                        items(PaletteSource.entries, key = { it.id }) { option ->
                            val enabled = option != PaletteSource.EXPRESSIVE || dynamic != null
                            val selected = option == source
                            val fill = if (selected) colors.primaryContainer else surface
                            val ink = fill.ink(if (selected) colors.onPrimaryContainer else colors.onSurface)
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(fill)
                                    .border(1.dp, if (selected) colors.primary else colors.outlineVariant, shape)
                                    .selectable(selected, enabled, Role.RadioButton) {
                                        onPalette(option)
                                        open = false
                                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (enabled) {
                                    val preview = remember(selection, option, dark, amoled, dynamic) {
                                        selection.copy(source = option).resolve(dark, amoled, dynamic).scheme
                                    }
                                    Swatches(preview)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(option.title(), color = ink)
                                    if (!enabled) {
                                        Text(
                                            stringResource(AMMR.strings.theme_unavailable),
                                            color = ink,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                                RadioButton(selected, onClick = null, enabled = enabled)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Swatches(scheme: ColorScheme) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (color in listOf(scheme.primary, scheme.secondary, scheme.tertiary)) {
            Box(Modifier.size(14.dp, 24.dp).background(color, CircleShape))
        }
    }
}

@Composable
private fun Artwork(preset: PalettePreset, accent: String, modifier: Modifier) {
    val personal = LocalPersonalWallpaper.current
    if (preset == PalettePreset.CUSTOM && personal != null) {
        Image(personal.images.preview.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
        return
    }
    val definition = ModernThemeDefinitions.find(preset.artworkPreset)
    val image = modernWallpaperResource(true, definition?.artworkIdentity)
    if (image != null) {
        AsyncImage(model = image, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        val dark = isSystemInDarkTheme()
        val gradient = remember(accent, dark) {
            val scheme = PaletteSelection(preset, PaletteSource.MATCH_THEME, accent).resolve(dark, false, null).scheme
            Brush.linearGradient(listOf(scheme.primary, scheme.secondary, scheme.tertiary))
        }
        Box(modifier.background(gradient))
    }
}

private fun PalettePreset.title() = name.lowercase().replaceFirstChar { it.uppercase() }

@Composable
private fun PaletteSource.title(): String {
    val name = when (this) {
        PaletteSource.MATCH_THEME -> return stringResource(AMMR.strings.theme_match)
        PaletteSource.MONOCHROME -> stringResource(AMMR.strings.theme_monochrome)
        PaletteSource.BLOOD_ECLIPSE -> stringResource(AMMR.strings.theme_blood_eclipse)
        PaletteSource.OCEAN_TRENCH -> stringResource(AMMR.strings.theme_ocean_trench)
        else -> id.substringAfter('.').replaceFirstChar { it.uppercase() }
    }
    return stringResource(AMMR.strings.theme_classic_palette, name)
}

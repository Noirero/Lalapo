package eu.kanade.presentation.more.settings.widget

import android.app.Activity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import eu.kanade.domain.ui.ThemeKeys
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.theme.ModernThemeDefinitions
import eu.kanade.presentation.theme.TachiyomiTheme
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.ink
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** One preference owner and one selection hierarchy, reused by Settings and Onboarding. */
@Composable
internal fun AppearanceSelectionWidget(uiPreferences: UiPreferences) {
    val context = LocalContext.current
    val themeMode by uiPreferences.themeMode.collectAsState()
    val designStyle by uiPreferences.designStyle.collectAsState()
    val classicTheme by uiPreferences.appTheme.collectAsState()
    val modernPreset by uiPreferences.modernThemePreset.collectAsState()
    val amoled by uiPreferences.themeDarkAmoled.collectAsState()
    val visualId by uiPreferences.visualId.collectAsState()
    val paletteId by uiPreferences.paletteId.collectAsState()
    val accent by uiPreferences.customAccent.collectAsState()
    val preset = PalettePreset.fromId(visualId)
    val classic = designStyle == DesignStyle.CLASSIC
    val previous = classic || preset == null
    var expanded by rememberSaveable(previous) { mutableStateOf(previous) }

    val recreate: () -> Unit = {
        (context as? Activity)?.let(ActivityCompat::recreate)
    }

    val surface = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    Surface(color = surface, contentColor = surface.ink(MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            SelectionLabel(stringResource(AMMR.strings.theme_style))
            DesignStyleSelector(designStyle) { selected ->
                uiPreferences.initialThemeDefault.delete()
                if (selected == DesignStyle.MODERN && classic && !uiPreferences.visualId.isSet() &&
                    !uiPreferences.modernThemePreset.isSet()
                ) {
                    uiPreferences.visualId.set(PalettePreset.LALAPO.id)
                }
                uiPreferences.designStyle.set(selected)
            }
            SelectionLabel(stringResource(AMMR.strings.theme_mode))
            AppThemeModePreferenceWidget(
                value = themeMode,
                onItemClick = { selected ->
                    uiPreferences.themeMode.set(selected)
                    setAppCompatDelegateThemeMode(selected)
                },
            )

            if (!classic) {
                SelectionLabel(stringResource(AMMR.strings.theme_visual))
                ModernPicker(
                    preset,
                    PaletteSource.fromId(paletteId),
                    accent,
                    amoled,
                    onPreset = {
                        uiPreferences.initialThemeDefault.delete()
                        uiPreferences.visualId.set(it.id)
                    },
                    onPalette = {
                        uiPreferences.initialThemeDefault.delete()
                        uiPreferences.paletteId.set(it.id)
                    },
                )
                if (preset == PalettePreset.CUSTOM) {
                    AccentEditor(accent) { uiPreferences.customAccent.set(it) }
                    WallpaperEditor(uiPreferences, PaletteSource.fromId(paletteId))
                }
            }

            SelectionLabel(stringResource(AMMR.strings.details_layout))
            DetailsLayoutPicker(uiPreferences)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .toggleable(amoled, enabled = themeMode != ThemeMode.LIGHT, role = Role.Switch) {
                        uiPreferences.themeDarkAmoled.set(it)
                        recreate()
                    }.padding(horizontal = PrefsHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(AMMR.strings.theme_amoled), Modifier.weight(1f))
                Switch(checked = amoled, onCheckedChange = null, enabled = themeMode != ThemeMode.LIGHT)
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { expanded = !expanded }
                    .padding(horizontal = PrefsHorizontalPadding, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(AMMR.strings.theme_previous),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
            }
            if (expanded && classic) {
                AppThemePreferenceWidget(
                    value = classicTheme,
                    amoled = amoled,
                    onItemClick = { selected ->
                        uiPreferences.initialThemeDefault.delete()
                        uiPreferences.appTheme.set(selected)
                        recreate()
                    },
                )
            } else if (expanded) {
                ModernThemePreferenceWidget(
                    value = modernPreset.takeIf { previous },
                    amoled = amoled,
                    onItemClick = { selected ->
                        uiPreferences.initialThemeDefault.delete()
                        uiPreferences.modernThemePreset.set(selected)
                        uiPreferences.visualId.set(ThemeKeys.PREVIOUS)
                    },
                )
                if (previous && modernPreset == ModernThemePreset.CUSTOM) {
                    CustomModernColorEditor(uiPreferences = uiPreferences, onApplied = recreate)
                }
            }
        }
    }
}

@Composable
private fun SelectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(
            start = PrefsHorizontalPadding,
            end = PrefsHorizontalPadding,
            top = 12.dp,
            bottom = 4.dp,
        ),
    )
}

@Composable
private fun DesignStyleSelector(
    selected: DesignStyle,
    onSelect: (DesignStyle) -> Unit,
) {
    val styles = DesignStyle.entries
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PrefsHorizontalPadding),
    ) {
        styles.forEachIndexed { index, style ->
            SegmentedButton(
                colors = themeSegmentColors(),
                modifier = Modifier.heightIn(min = 48.dp),
                selected = selected == style,
                onClick = { onSelect(style) },
                shape = SegmentedButtonDefaults.itemShape(index, styles.size),
            ) {
                Text(
                    stringResource(
                        if (style ==
                            DesignStyle.CLASSIC
                        ) {
                            AMMR.strings.theme_classic
                        } else {
                            AMMR.strings.theme_modern
                        },
                    ),
                )
            }
        }
    }
}

/**
 * Preview parameters never inherit the global DesignStyle or the other style's selection.
 * Production and previews use the same TachiyomiTheme resolver.
 */
internal data class AppearancePreviewSelection(
    val designStyle: DesignStyle,
    val appTheme: AppTheme,
    val modernPreset: ModernThemePreset,
) {
    companion object {
        fun classic(theme: AppTheme) = AppearancePreviewSelection(
            DesignStyle.CLASSIC,
            theme,
            ModernThemePreset.LALAPO,
        )

        fun modern(preset: ModernThemePreset) = AppearancePreviewSelection(
            DesignStyle.MODERN,
            AppTheme.DEFAULT,
            preset,
        )
    }
}

@Composable
private fun ModernThemePreferenceWidget(
    value: ModernThemePreset?,
    amoled: Boolean,
    onItemClick: (ModernThemePreset) -> Unit,
) {
    val authored = remember {
        ModernThemePreset.entries.filter {
            it == ModernThemePreset.CUSTOM || ModernThemeDefinitions.find(it) != null
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = PrefsHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(authored, key = { it.name }) { preset ->
            val preview = AppearancePreviewSelection.modern(preset)
            Column(modifier = Modifier.width(114.dp).padding(top = 8.dp)) {
                TachiyomiTheme(
                    appTheme = preview.appTheme,
                    designStyle = preview.designStyle,
                    modernThemePreset = preview.modernPreset,
                    amoled = amoled,
                    wallpaperEnabled = false,
                ) {
                    AppThemePreviewItem(
                        selected = value == preset,
                        onClick = { onItemClick(preset) },
                    )
                }
                Text(
                    text = preset.name.lowercase().replaceFirstChar { it.uppercase() },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

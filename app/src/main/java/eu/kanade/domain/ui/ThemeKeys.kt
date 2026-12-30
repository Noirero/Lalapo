package eu.kanade.domain.ui

import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.presentation.theme.normalizeCustomHex
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import tachiyomi.core.common.preference.Preference

/** Keep the old names and types readable by previous releases. No translated labels on disk. */
internal object ThemeKeys {
    const val MODE = "pref_theme_mode_key"
    const val CLASSIC = "pref_app_theme"
    const val AMOLED = "pref_theme_dark_amoled_key"
    const val STYLE = "pref_design_style"
    const val LEGACY = "pref_modern_appearance"
    const val PRESET = "pref_modern_theme_preset"
    const val PRIMARY = "pref_modern_custom_primary"
    const val SECONDARY = "pref_modern_custom_secondary_override"
    const val TERTIARY = "pref_modern_custom_tertiary_override"
    const val VISUAL = "pref_modern_visual_id"
    const val PALETTE = "pref_modern_palette_id"
    const val ACCENT = "pref_modern_accent"
    const val WALLPAPER_EXPECTED = "pref_modern_wallpaper_expected"
    const val WALLPAPER_SYNC = "pref_modern_wallpaper_sync"
    const val WALLPAPER_INTENSITY = "pref_modern_wallpaper_intensity"
    const val DETAILS = "pref_anime_details_layout"
    const val COMPACT = "details.compact"
    const val EXPRESSIVE = "details.expressive"
    const val PREVIOUS = "previous"
    val initialDefault = Preference.appStateKey("initial_modern_default")

    val all = setOf(
        MODE, CLASSIC, AMOLED, STYLE, LEGACY, PRESET, PRIMARY, SECONDARY, TERTIARY, VISUAL, PALETTE, ACCENT,
        WALLPAPER_EXPECTED, WALLPAPER_SYNC, WALLPAPER_INTENSITY, DETAILS,
    )

    fun initialTheme(values: Map<String, *>, installed: Long, updated: Long): Map<String, String> {
        if (installed <= 0 || installed != updated ||
            Preference.appStateKey("last_version_code") in values || "last_version_code" in values ||
            Preference.appStateKey("onboarding_complete") in values || values.keys.any { it in all }
        ) {
            return emptyMap()
        }
        return mapOf(VISUAL to PalettePreset.LALAPO.id, STYLE to DesignStyle.MODERN.name, DETAILS to COMPACT)
    }

    fun valid(key: String, value: Any?): Boolean = when (key) {
        MODE -> ThemeMode.entries.any { it.name == value }
        CLASSIC -> AppTheme.entries.any { it.name == value }
        STYLE -> DesignStyle.entries.any { it.name == value }
        PRESET -> ModernThemePreset.entries.any { it.name == value }
        VISUAL -> value == PREVIOUS || PalettePreset.entries.any { it.id == value }
        DETAILS -> value == COMPACT || value == EXPRESSIVE || value == PREVIOUS
        PALETTE -> PaletteSource.entries.any { it.id == value }
        PRIMARY, ACCENT -> value is String && normalizeCustomHex(value) != null
        SECONDARY, TERTIARY -> value == "" || (value is String && normalizeCustomHex(value) != null)
        WALLPAPER_INTENSITY -> Intensity.entries.any { it.name == value }
        AMOLED, LEGACY, WALLPAPER_EXPECTED, WALLPAPER_SYNC -> value is Boolean
        else -> false
    }
}

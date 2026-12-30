package eu.kanade.domain.ui

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.isDynamicColorAvailable
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Inject
@SingleIn(AppScope::class)
class UiPreferences(
    preferenceStore: PreferenceStore,
) {

    val themeMode: Preference<ThemeMode> = preferenceStore.getEnum(ThemeKeys.MODE, ThemeMode.SYSTEM)

    val appTheme: Preference<AppTheme> = preferenceStore.getEnum(
        ThemeKeys.CLASSIC,
        if (DeviceUtil.isDynamicColorAvailable) {
            AppTheme.MONET
        } else {
            AppTheme.DEFAULT
        },
    )

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean(ThemeKeys.AMOLED, false)

    val designStyle: Preference<DesignStyle> = preferenceStore.getEnum(ThemeKeys.STYLE, DesignStyle.CLASSIC)

    internal val visualId = preferenceStore.getString(ThemeKeys.VISUAL, ThemeKeys.PREVIOUS)
    internal val detailsLayout = preferenceStore.getString(ThemeKeys.DETAILS, ThemeKeys.PREVIOUS)
    internal val paletteId = preferenceStore.getString(ThemeKeys.PALETTE, PaletteSource.MATCH_THEME.id)
    internal val customAccent = preferenceStore.getString(ThemeKeys.ACCENT, "#5B6CFF")
    internal val wallpaperExpected = preferenceStore.getBoolean(ThemeKeys.WALLPAPER_EXPECTED, false)
    internal val wallpaperSync = preferenceStore.getBoolean(ThemeKeys.WALLPAPER_SYNC, true)
    internal val wallpaperIntensity = preferenceStore.getEnum(ThemeKeys.WALLPAPER_INTENSITY, Intensity.BALANCED)
    internal val initialThemeDefault = preferenceStore.getBoolean(ThemeKeys.initialDefault, false)

    val modernThemePreset: Preference<ModernThemePreset> = preferenceStore.getEnum(
        ThemeKeys.PRESET,
        ModernThemePreset.LALAPO,
    )

    // Custom v1: opaque RGB HEX; empty string means AUTO (no override).
    val modernCustomPrimary: Preference<String> = preferenceStore.getString(ThemeKeys.PRIMARY, "#485CE0")
    val modernCustomSecondaryOverride: Preference<String> =
        preferenceStore.getString(ThemeKeys.SECONDARY, "")
    val modernCustomTertiaryOverride: Preference<String> =
        preferenceStore.getString(ThemeKeys.TERTIARY, "")

    // Read only by the formal preference migration; never the active appearance selector.
    internal val legacyModernAppearance: Preference<Boolean> = preferenceStore.getBoolean(
        ThemeKeys.LEGACY,
        false,
    )

    val relativeTime: Preference<Boolean> = preferenceStore.getBoolean("relative_time_v2", true)

    val dateFormat: Preference<String> = preferenceStore.getString("app_date_format", "")

    val tabletUiMode: Preference<TabletUiMode> = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    // AY -->
    val startScreen: Preference<StartScreen> = preferenceStore.getEnum("start_screen", StartScreen.ANIME)
    // <-- AY

    val imagesInDescription: Preference<Boolean> = preferenceStore.getBoolean("pref_render_images_description", true)

    companion object {
        fun dateFormat(format: String): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            else -> DateTimeFormatter.ofPattern(format, Locale.getDefault())
        }
    }
}

package eu.kanade.tachiyomi.ui.base.delegate

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.presentation.theme.PaletteSelection
import eu.kanade.presentation.theme.WallpaperStore
import eu.kanade.presentation.theme.componentColors
import eu.kanade.presentation.theme.expressiveColors
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.tachiyomi.R
import mihon.app.di.appGraph

/** View-only entry points have no composition. Read the same selection at inflation time. */
internal fun Context.currentComponentScheme(): ColorScheme? {
    val preferences = appGraph.uiPreferences
    val selection = PaletteSelection.read(
        preferences.designStyle.get(),
        preferences.visualId.get(),
        preferences.paletteId.get(),
        preferences.customAccent.get(),
    ) ?: return null
    val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val dynamic = if (selection.source == PaletteSource.EXPRESSIVE) expressiveColors(dark) else null
    val active = if (selection.preset == PalettePreset.CUSTOM && preferences.wallpaperSync.get()) {
        selection.copy(
            image = WallpaperStore.get(this).state.value.revision?.seeds,
            intensity = preferences.wallpaperIntensity.get(),
        )
    } else {
        selection
    }
    return active.resolve(dark, preferences.themeDarkAmoled.get(), dynamic).scheme.componentColors()
}

interface ThemingDelegate {
    fun applyAppTheme(activity: Activity)

    companion object {
        fun getThemeResIds(appTheme: AppTheme, isAmoled: Boolean): List<Int> {
            return buildList(2) {
                add(themeResources.getOrDefault(appTheme, R.style.Theme_Tachiyomi))
                if (isAmoled) add(R.style.ThemeOverlay_Tachiyomi_Amoled)
            }
        }
    }
}

class ThemingDelegateImpl : ThemingDelegate {
    override fun applyAppTheme(activity: Activity) {
        val uiPreferences = activity.appGraph.uiPreferences
        ThemingDelegate.getThemeResIds(uiPreferences.appTheme.get(), uiPreferences.themeDarkAmoled.get())
            .forEach(activity::setTheme)
    }
}

private val themeResources: Map<AppTheme, Int> = mapOf(
    AppTheme.MONET to R.style.Theme_Tachiyomi_Monet,
    AppTheme.CATPPUCCIN to R.style.Theme_Tachiyomi_Catppuccin,
    AppTheme.TOKYONIGHT to R.style.Theme_Tachiyomi_TokyoNight,
    // AY -->
    AppTheme.CLOUDFLARE to R.style.Theme_Tachiyomi_Cloudflare,
    // <-- AY
    AppTheme.GREEN_APPLE to R.style.Theme_Tachiyomi_GreenApple,
    AppTheme.LAVENDER to R.style.Theme_Tachiyomi_Lavender,
    AppTheme.MIDNIGHT_DUSK to R.style.Theme_Tachiyomi_MidnightDusk,
    AppTheme.MONOCHROME to R.style.Theme_Tachiyomi_Monochrome,
    AppTheme.NORD to R.style.Theme_Tachiyomi_Nord,
    AppTheme.STRAWBERRY_DAIQUIRI to R.style.Theme_Tachiyomi_StrawberryDaiquiri,
    AppTheme.TAKO to R.style.Theme_Tachiyomi_Tako,
    AppTheme.TEALTURQUOISE to R.style.Theme_Tachiyomi_TealTurquoise,
    AppTheme.YINYANG to R.style.Theme_Tachiyomi_YinYang,
    AppTheme.YOTSUBA to R.style.Theme_Tachiyomi_Yotsuba,
    AppTheme.TIDAL_WAVE to R.style.Theme_Tachiyomi_TidalWave,
)

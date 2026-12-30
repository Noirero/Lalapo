package eu.kanade.presentation.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.theme.palette.CustomPalette
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PaletteEffects
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.Seeds
import eu.kanade.presentation.theme.palette.resolvePalette
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.isDynamicColorAvailable

internal fun Context.expressiveColors(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !DeviceUtil.isDynamicColorAvailable) return null
    return if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
}

internal val PalettePreset.artworkPreset get() = ModernThemePreset.valueOf(name)

/** A visual ID opts in. A palette or accent alone can never switch an existing installation. */
internal data class PaletteSelection(
    val preset: PalettePreset,
    val source: PaletteSource,
    val accent: String,
    val image: Seeds? = null,
    val intensity: Intensity = Intensity.BALANCED,
) {
    fun resolve(dark: Boolean, amoled: Boolean, dynamic: ColorScheme?) = resolvePalette(
        style = DesignStyle.MODERN,
        preset = preset,
        source = source,
        dark = dark,
        amoled = amoled,
        custom = CustomPalette(manual = accent, image = image, intensity = intensity),
        expressive = dynamic,
        legacy = { error("A selected preset always resolves a Modern palette") },
    )

    companion object {
        fun read(style: DesignStyle, visualId: String, paletteId: String, accent: String): PaletteSelection? {
            if (style != DesignStyle.MODERN) return null
            val preset = PalettePreset.fromId(visualId) ?: return null
            return PaletteSelection(preset, PaletteSource.fromId(paletteId), accent)
        }
    }
}

internal fun PaletteEffects.asVisualPalette(scheme: ColorScheme): ModernVisualPalette {
    val components = scheme.componentColors()
    val panels =
        readableGradient(listOf(surfaceGradientStart, surfaceGradientMiddle, surfaceGradientEnd), components.onSurface)
    val action = readableGradient(listOf(accentGradientStart, accentGradientMiddle, accentGradientEnd), onButton)
    val active = readableGradient(listOf(activeGradientStart, activeGradientEnd), onButton)
    return ModernVisualPalette(
        isModern = true,
        componentScheme = components,
        backgroundGradientStart = backgroundGradientStart,
        backgroundGradientMiddle = backgroundGradientMiddle,
        backgroundGradientEnd = backgroundGradientEnd,
        surfaceGradientStart = panels.first(),
        surfaceGradientMiddle = panels[1],
        surfaceGradientEnd = panels.last(),
        accentGradientStart = action.first(),
        accentGradientMiddle = action[1],
        accentGradientEnd = action.last(),
        activeGradientStart = active.first(),
        activeGradientEnd = active.last(),
        borderHighlight = borderHighlight,
        glow = glow,
        accentGradientContentColor = onButton,
        glassSurfaceAlpha = 1f,
    )
}

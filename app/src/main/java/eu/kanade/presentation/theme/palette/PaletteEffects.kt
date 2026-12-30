package eu.kanade.presentation.theme.palette

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt

internal data class PaletteEffects(
    val effectLevel: EffectLevel,
    val selectedSurface: Color,
    val border: Color,
    val borderHighlight: Color,
    val glow: Color,
    val chip: Color,
    val button: Color,
    val onButton: Color,
    val backgroundGradientStart: Color,
    val backgroundGradientMiddle: Color,
    val backgroundGradientEnd: Color,
    val surfaceGradientStart: Color,
    val surfaceGradientMiddle: Color,
    val surfaceGradientEnd: Color,
    val iconGradientStart: Color,
    val iconGradientEnd: Color,
    val onIconGradient: Color,
    val accentGradientStart: Color,
    val accentGradientMiddle: Color,
    val accentGradientEnd: Color,
    val activeGradientStart: Color,
    val activeGradientEnd: Color,
) {
    val gradientStrength get() = effectLevel.strength

    // Decorative highlights are translucent. Use this opaque stroke for essential control boundaries.
    fun controlBorderOn(fill: Color) = border.controlOn(fill)
}

internal fun ColorScheme.effects(level: EffectLevel, precise: Boolean, black: Boolean): PaletteEffects {
    val k = level.strength
    fun mix(a: Color, b: Color, weight: Float) =
        if (precise) preciseMix(a, b, weight) else lerp(a, b, weight)

    // Keep authored stops when possible. A single foreground must work across the whole control.
    fun legible(stop: Color, text: Color, anchor: Color): Color {
        var fill = stop
        repeat(8) {
            if (text.contrastOn(fill) >= 4.5f) return fill
            fill = mix(fill, anchor, 0.18f)
        }
        return anchor
    }

    fun body(tone: Color, amount: Float) = if (black) {
        Color.Black
    } else {
        legible(mix(background, tone, k * amount), onBackground, background)
    }
    fun panel(base: Color, tone: Color, amount: Float) = legible(mix(base, tone, k * amount), onSurface, surface)
    fun action(a: Color, b: Color, amount: Float) = legible(mix(a, b, amount), onPrimary, primary)
    val icon = mix(primaryContainer, primary, 0.34f + k * 0.22f)
    val ink = icon.ink(onPrimaryContainer)
    return PaletteEffects(
        effectLevel = level,
        selectedSurface = primaryContainer,
        border = outline,
        borderHighlight = mix(outline, secondary, 0.22f + k * 0.26f).copy(alpha = level.highlight),
        glow = mix(primary, secondary, 0.34f).copy(alpha = level.glow),
        chip = secondaryContainer,
        button = primary,
        onButton = onPrimary,
        backgroundGradientStart = body(primary, 0.22f),
        backgroundGradientMiddle = body(secondary, 0.12f),
        backgroundGradientEnd = body(tertiary, 0.18f),
        surfaceGradientStart = panel(surfaceContainer, primary, 0.28f),
        surfaceGradientMiddle = panel(surfaceContainerHigh, tertiary, 0.10f),
        surfaceGradientEnd = panel(surfaceContainerHigh, secondary, 0.32f),
        iconGradientStart = icon,
        iconGradientEnd = legible(mix(primaryContainer, secondary, 0.10f + k * 0.34f), ink, icon),
        onIconGradient = ink,
        accentGradientStart = primary,
        accentGradientMiddle = action(primary, secondary, 0.34f + k * 0.32f),
        accentGradientEnd = action(secondary, tertiary, 0.12f + k * 0.40f),
        activeGradientStart = action(primary, secondary, k * 0.42f),
        activeGradientEnd = action(secondary, tertiary, 0.08f + k * 0.44f),
    )
}

// Oklab interpolation for opaque sRGB. Work in cube-root LMS to avoid half-float rounding in Compose.
private fun preciseMix(a: Color, b: Color, weight: Float): Color {
    fun Float.linear() = if (this <= 0.04045f) this / 12.92 else ((this + 0.055) / 1.055).pow(2.4)
    fun Color.lms(r: Double, g: Double, blueWeight: Double) =
        cbrt(red.linear() * r + green.linear() * g + blue.linear() * blueWeight)
    fun channel(r: Double, g: Double, blue: Double): Double {
        val start = a.lms(r, g, blue)
        val value = start + weight * (b.lms(r, g, blue) - start)
        return value * value * value
    }
    fun srgb(value: Double): Int {
        val encoded = if (value > 0.0031308) 1.055 * value.pow(1.0 / 2.4) - 0.055 else value * 12.92
        return (encoded * 255).roundToInt().coerceIn(0, 255)
    }
    val l = channel(0.4122214708, 0.5363325363, 0.0514459929)
    val m = channel(0.2119034982, 0.6806995451, 0.1073969566)
    val s = channel(0.0883024619, 0.2817188376, 0.6299787005)
    return Color(
        srgb(l * 4.0767416621 - m * 3.3077115913 + s * 0.2309699292),
        srgb(m * 2.6097574011 - l * 1.2684380046 - s * 0.3413193965),
        srgb(s * 1.707614701 - m * 0.7034186147 - l * 0.0041960863),
    )
}

package eu.kanade.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import eu.kanade.presentation.theme.palette.contrastOn
import eu.kanade.presentation.theme.palette.ink

/** Material uses primary for both text links and solid controls. Check the actual panel family. */
internal fun ColorScheme.componentColors(): ColorScheme {
    val panels = listOf(
        background, surface, surfaceVariant, surfaceContainerLowest, surfaceContainerLow,
        surfaceContainer, surfaceContainerHigh, surfaceContainerHighest, surfaceBright, surfaceDim,
    )
    val dark = surface.luminance() < 0.5f
    val panel = if (dark) panels.maxBy { it.luminance() } else panels.minBy { it.luminance() }
    val limitingPanel = panel.pressed(onSurface)
    val p = primary.readableOn(limitingPanel)
    val s = secondary.readableOn(limitingPanel)
    val t = tertiary.readableOn(limitingPanel)
    val e = error.readableOn(limitingPanel)

    // A ripple moves the fill towards its label. Retain authored colors when the pressed pair passes.
    fun Color.containerFor(label: Color) = readableGradient(listOf(this), label).single()
    return copy(
        primary = p,
        onPrimary = p.ink(onPrimary),
        primaryContainer = primaryContainer.containerFor(onPrimaryContainer),
        secondary = s,
        onSecondary = s.ink(onSecondary),
        secondaryContainer = secondaryContainer.containerFor(onSecondaryContainer),
        tertiary = t,
        onTertiary = t.ink(onTertiary),
        tertiaryContainer = tertiaryContainer.containerFor(onTertiaryContainer),
        surfaceTint = p,
        onSurface = onSurface.readableOn(limitingPanel),
        onSurfaceVariant = onSurfaceVariant.readableOn(limitingPanel),
        onBackground = onBackground.readableOn(limitingPanel),
        outline = outline.readableOn(limitingPanel, 3f),
        inversePrimary = inversePrimary.readableOn(inverseSurface.pressed(inverseOnSurface)),
        outlineVariant = outlineVariant.readableOn(limitingPanel, 3f),
        error = e,
        onError = e.ink(onError),
        errorContainer = errorContainer.containerFor(onErrorContainer),
    )
}

internal fun ColorScheme.pageBackdrop() = background.copy(alpha = 0.88f)

// Black and white bound every channel of the artwork, including busy images.
internal fun ColorScheme.artworkWash(): Color {
    val worst = if (onSurface.luminance() < 0.18f) Color.Black else Color.White
    for (step in 1..20) {
        val wash = surface.copy(alpha = step / 20f)
        val fill = wash.compositeOver(worst)
        if (onSurface.contrastOn(fill.pressed(onSurface)) >= 4.65f) return wash
    }
    return surface.copy(alpha = 1f)
}

internal fun Color.pressed(ink: Color) = ink.copy(alpha = 0.12f).compositeOver(this)

internal fun Color.readableOn(fill: Color, minimum: Float = 4.5f): Color {
    val target = fill.ink()
    var result = this
    repeat(16) {
        if (result.contrastOn(fill) >= minimum) return result
        result = lerp(result, target, 0.12f)
    }
    return target
}

// Check the least favorable RGB channels across the entire gradient, including pressed state.
// For dark ink the lower channel bounds are limiting; light ink needs the upper bounds.
internal fun List<Color>.gradientLimit(ink: Color): Color {
    fun bound(channel: (Color) -> Float) = if (ink.luminance() < 0.18f) minOf(channel) else maxOf(channel)
    return Color(bound { it.red }, bound { it.green }, bound { it.blue })
}

internal fun readableGradient(stops: List<Color>, ink: Color): List<Color> {
    val darkInk = ink.luminance() < 0.18f
    val target = if (darkInk) Color.White else Color.Black
    val limit = stops.gradientLimit(ink)
    for (step in 0..20) {
        val fraction = step / 20f
        val fill = target.copy(alpha = fraction).compositeOver(limit)
        if (ink.contrastOn(fill.pressed(ink)) >= 4.55f) {
            return if (step == 0) stops else stops.map { target.copy(alpha = fraction).compositeOver(it) }
        }
    }
    return stops.map { target }
}

internal fun ModernVisualPalette.forSession(privateSession: Boolean): ModernVisualPalette =
    if (componentScheme != null && privateSession != wallpaperHidden) copy(wallpaperHidden = privateSession) else this

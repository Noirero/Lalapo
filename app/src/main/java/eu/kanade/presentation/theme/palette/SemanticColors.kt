package eu.kanade.presentation.theme.palette

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

internal fun Color.contrastOn(fill: Color): Float {
    val a = luminance() + 0.05f
    val b = fill.luminance() + 0.05f
    return maxOf(a, b) / minOf(a, b)
}

internal fun Color.ink(preferred: Color = Color.Unspecified): Color {
    if (preferred != Color.Unspecified && preferred.contrastOn(this) >= 4.5f) return preferred
    val dark = Color(0xFF0A0A10)
    val white = Color.White.contrastOn(this)
    val black = dark.contrastOn(this)
    return when {
        white >= black && white >= 4.5f -> Color.White
        black >= 4.5f -> dark
        else -> Color.Black
    }
}

internal fun Color.controlOn(fill: Color): Color {
    val target = if (Color.White.contrastOn(fill) > Color.Black.contrastOn(fill)) Color.White else Color.Black
    var result = this
    repeat(8) {
        if (result.contrastOn(fill) >= 3f) return result
        result = lerp(result, target, 0.16f)
    }
    return if (result.contrastOn(fill) >= 3f) result else target
}

internal fun Seeds.scheme(dark: Boolean, black: Boolean, tint: Float): ColorScheme {
    val base = when {
        black -> Color.Black
        dark -> Color(0xFF121218)
        else -> Color.White
    }
    val p = primary.controlOn(base)
    val s = secondary.controlOn(base)
    val t = tertiary.controlOn(base)
    val body = when {
        black -> Color.Black
        dark -> lerp(Color(0xFF0B0B10), p, tint * 0.10f)
        else -> lerp(Color(0xFFFAF9FC), p, tint * 0.045f)
    }
    val panel = if (black) Color.Black else lerp(base, p, tint * if (dark) 0.14f else 0.035f)
    val normal = when {
        black -> Color.Black
        dark -> lerp(Color(0xFF16151B), p, tint * 0.12f)
        else -> lerp(Color(0xFFF5F2F6), p, tint * 0.07f)
    }
    val high = when {
        black -> Color(0xFF080808)
        dark -> lerp(Color(0xFF1D1B22), s, tint * 0.16f)
        else -> lerp(Color(0xFFEDE9EF), s, tint * 0.11f)
    }
    val selected = if (dark) {
        lerp(Color(0xFF24212A), p, 0.25f + tint * 0.20f)
    } else {
        lerp(Color(0xFFF1EDF3), p, 0.11f + tint * 0.16f)
    }
    val chip = if (dark) {
        lerp(Color(0xFF18181F), s, 0.09f + tint * 0.17f)
    } else {
        lerp(Color(0xFFF3F1F5), s, 0.065f + tint * 0.12f)
    }
    val accent = if (dark) lerp(high, t, 0.24f) else lerp(normal, t, 0.13f)
    val inverse = if (dark) lerp(Color(0xFFF2EEF4), p, 0.025f) else lerp(Color(0xFF2E2B31), p, 0.035f)

    // Every role is assigned here or in withFixedAccents; the factory contributes no default hues.
    return lightColorScheme(
        primary = p,
        onPrimary = p.ink(),
        primaryContainer = selected,
        onPrimaryContainer = selected.ink(),
        secondary = s,
        onSecondary = s.ink(),
        secondaryContainer = chip,
        onSecondaryContainer = chip.ink(),
        tertiary = t,
        onTertiary = t.ink(),
        tertiaryContainer = accent,
        onTertiaryContainer = accent.ink(),
        background = body,
        onBackground = if (dark) Color(0xFFF7F5F8) else Color(0xFF1C1A20),
        surface = panel,
        onSurface = if (dark) Color(0xFFF5F3F6) else Color(0xFF211E24),
        surfaceTint = p,
        surfaceVariant = if (dark) {
            lerp(
                Color(0xFF202028),
                s,
                tint * 0.18f,
            )
        } else {
            lerp(Color(0xFFEEEAF0), s, tint * 0.10f)
        },
        onSurfaceVariant = if (dark) Color(0xFFCEC9D1) else Color(0xFF625F68),
        surfaceContainerLowest = if (dark) lerp(body, Color.Black, 0.18f) else lerp(panel, Color.White, 0.88f),
        surfaceContainerLow = lerp(panel, normal, 0.45f),
        surfaceContainer = normal,
        surfaceContainerHigh = high,
        surfaceContainerHighest = lerp(high, if (dark) Color.White else Color.Black, 0.055f),
        surfaceDim = if (dark) body else lerp(high, Color.Black, 0.06f),
        surfaceBright = if (dark) lerp(high, Color.White, 0.12f) else lerp(panel, Color.White, 0.72f),
        outline = if (dark) lerp(Color(0xFF6E6A74), p, tint * 0.25f) else lerp(Color(0xFF817C86), p, tint * 0.16f),
        outlineVariant = if (dark) {
            lerp(
                Color(0xFF38343D),
                p,
                tint * 0.13f,
            )
        } else {
            lerp(Color(0xFFD8D3DB), p, tint * 0.10f)
        },
        inverseSurface = inverse,
        inverseOnSurface = inverse.ink(),
        inversePrimary = p.controlOn(inverse),
        error = if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A),
        onError = if (dark) Color(0xFF690005) else Color.White,
        errorContainer = if (dark) Color(0xFF93000A) else Color(0xFFFFDAD6),
        onErrorContainer = if (dark) Color(0xFFFFDAD6) else Color(0xFF410002),
        scrim = Color.Black,
    ).withFixedAccents(this)
}

// Fixed roles stay light across mode changes and must never inherit the factory's purple accents.
internal fun ColorScheme.withFixedAccents(seeds: Seeds = Seeds(primary, secondary, tertiary)): ColorScheme {
    fun fixed(seed: Color) = lerp(seed, Color.White, 0.76f)
    fun dim(seed: Color) = lerp(seed, Color.White, 0.55f)
    val p = dim(seeds.primary)
    val s = dim(seeds.secondary)
    val t = dim(seeds.tertiary)
    return copy(
        primaryFixed = fixed(seeds.primary),
        primaryFixedDim = p,
        onPrimaryFixed = p.ink(),
        onPrimaryFixedVariant = p.ink(seeds.primary),
        secondaryFixed = fixed(seeds.secondary),
        secondaryFixedDim = s,
        onSecondaryFixed = s.ink(),
        onSecondaryFixedVariant = s.ink(seeds.secondary),
        tertiaryFixed = fixed(seeds.tertiary),
        tertiaryFixedDim = t,
        onTertiaryFixed = t.ink(),
        onTertiaryFixedVariant = t.ink(seeds.tertiary),
    )
}

internal fun ColorScheme.amoled() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF080808),
    surfaceContainerHighest = Color(0xFF101010),
    surfaceBright = Color(0xFF181818),
)

internal fun ColorScheme.readableRoles() = copy(
    onPrimary = primary.ink(onPrimary),
    onSecondary = secondary.ink(onSecondary),
    onTertiary = tertiary.ink(onTertiary),
    onPrimaryContainer = primaryContainer.ink(onPrimaryContainer),
    onSecondaryContainer = secondaryContainer.ink(onSecondaryContainer),
    onTertiaryContainer = tertiaryContainer.ink(onTertiaryContainer),
    onBackground = background.ink(onBackground),
    onSurface = surface.ink(onSurface),
    onSurfaceVariant = surfaceVariant.ink(onSurfaceVariant),
    onError = error.ink(onError),
    onErrorContainer = errorContainer.ink(onErrorContainer),
    inverseOnSurface = inverseSurface.ink(inverseOnSurface),
    inversePrimary = inversePrimary.controlOn(inverseSurface),
    outline = outline.controlOn(surface),
    surfaceTint = primary,
    scrim = Color.Black,
)

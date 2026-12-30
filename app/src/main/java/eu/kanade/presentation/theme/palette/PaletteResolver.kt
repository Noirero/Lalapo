package eu.kanade.presentation.theme.palette

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.presentation.theme.customHexColor
import kotlin.math.abs
import kotlin.math.roundToInt

// Storage IDs are independent of enum names, localized labels and existing AppTheme/ModernThemePreset keys.
internal enum class PalettePreset(val id: String, val seeds: Seeds? = null) {
    LALAPO("modern.lalapo", Seeds(0x5B6CFF, 0x20C9E8, 0xFF5CC8)),
    SAKURA("modern.sakura", Seeds(0xE85D9E, 0xF58AAB, 0xFFB38A)),
    VIOLET("modern.violet", Seeds(0x7C5CFF, 0xA56EFF, 0xD994FF)),
    CYAN("modern.cyan", Seeds(0x16AFC4, 0x35CFE2, 0x42A5FF)),
    EMERALD("modern.emerald", Seeds(0x2FA97D, 0x39C7A0, 0x72E6BB)),
    AMBER("modern.amber", Seeds(0xC47B1C, 0xE9A62A, 0xFFCC59)),
    CUSTOM("modern.custom"),
    ;

    companion object {
        // Null delegates to the existing theme path. Never reinterpret a legacy ID as opt-in.
        fun fromId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

internal enum class PaletteSource(val id: String, val precise: Boolean = false) {
    MATCH_THEME("palette.match"),
    TOTORO("palette.totoro"),
    EXPRESSIVE("palette.expressive"),
    MIKU("palette.miku"),
    ASUKA("palette.asuka"),
    MION("palette.mion"),
    RIKKA("palette.rikka"),
    SAKURA("palette.sakura"),
    MAMIMI("palette.mamimi"),
    KANADE("palette.kanade"),
    ITSUKA("palette.itsuka"),
    SHANA("palette.shana"),
    LIME("palette.remon"),
    AMBER("palette.amber"),
    SKY("palette.sky"),
    MONOCHROME("palette.monochrome", true),
    BLOOD_ECLIPSE("palette.blood_eclipse", true),
    OCEAN_TRENCH("palette.ocean_trench", true),
    ;

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: MATCH_THEME
    }
}

internal enum class EffectLevel(val tint: Float, val strength: Float, val highlight: Float, val glow: Float) {
    LIGHT(0.025f, 0.07f, 0.16f, 0.04f),
    BALANCED(0.12f, 0.24f, 0.34f, 0.16f),
    FULL(0.20f, 0.38f, 0.52f, 0.28f),
}

internal data class PaletteColors(val scheme: ColorScheme, val effects: PaletteEffects?)

/** Expressive is the device scheme for this mode, or null when dynamic colors are unavailable. */
internal fun resolvePalette(
    style: DesignStyle,
    preset: PalettePreset?,
    source: PaletteSource,
    dark: Boolean,
    amoled: Boolean,
    level: EffectLevel = EffectLevel.BALANCED,
    custom: CustomPalette = CustomPalette(),
    expressive: ColorScheme? = null,
    legacy: () -> ColorScheme,
): PaletteColors {
    if (style == DesignStyle.CLASSIC || preset == null) return PaletteColors(legacy(), null)

    val black = dark && amoled
    val independent = source.classicColors(dark, expressive)
    val colors = when {
        independent == null -> (preset.seeds ?: custom.seeds()).scheme(dark, black, level.tint)
        source == PaletteSource.EXPRESSIVE -> independent.withFixedAccents()
        else -> independent
    }
    val scheme = (if (black) colors.amoled() else colors).readableRoles()
    return PaletteColors(scheme, scheme.effects(level, source.precise, black))
}

internal data class Seeds(val primary: Color, val secondary: Color, val tertiary: Color) {
    constructor(p: Int, s: Int, t: Int) : this(Color(p or -0x1000000), Color(s or -0x1000000), Color(t or -0x1000000))
}

internal enum class Intensity(val saturation: Float, val lightness: Float, val neutral: Float) {
    SOFT(0.72f, 0.60f, 0.78f),
    BALANCED(0.92f, 0.56f, 0.86f),
    VIVID(1.12f, 0.53f, 0.94f),
}

/** The caller supplies a complete sample only for an available image. No file or preference access. */
internal data class CustomPalette(
    val manual: String? = null,
    val sync: Boolean = true,
    val image: Seeds? = null,
    val intensity: Intensity = Intensity.BALANCED,
) {
    fun seeds(): Seeds {
        if (sync && image != null) {
            return Seeds(tune(image.primary), tune(image.secondary), tune(image.tertiary))
        }
        val primary = manual?.let(::customHexColor) ?: requireNotNull(PalettePreset.LALAPO.seeds).primary
        val (h, s, l) = primary.hsl()
        fun companion(offset: Float, scale: Float, floor: Float, lift: Float, limit: Float): Color {
            val neutral = s <= 0.08f
            return Color.hsl(
                if (neutral) 0f else (h + offset + 360f) % 360f,
                if (neutral) 0f else maxOf(floor, s * scale),
                minOf(limit, l + lift),
            )
        }
        return Seeds(primary, companion(34f, 0.92f, 0.45f, 0.07f, 0.72f), companion(-42f, 0.86f, 0.5f, 0.11f, 0.78f))
    }

    private fun tune(color: Color): Color = with(color) {
        val r = (red * 255).roundToInt()
        val g = (green * 255).roundToInt()
        val b = (blue * 255).roundToInt()
        if (maxOf(r, g, b) - minOf(r, g, b) <= 18) {
            val mean = (r + g + b) / 765f
            val lightness = mean * intensity.neutral + (1f - intensity.neutral) * 0.5f
            val channel = (lightness.coerceIn(0.04f, 0.96f) * 255).toInt()
            return Color(channel, channel, channel)
        }
        val (h, s, l) = hsl()
        Color.hsl(
            h,
            (s * intensity.saturation).coerceIn(0.30f, 0.92f),
            (l * 0.45f + intensity.lightness * 0.55f).coerceIn(0.40f, 0.70f),
        )
    }
}

private fun Color.hsl(): Triple<Float, Float, Float> {
    val high = maxOf(red, green, blue)
    val low = minOf(red, green, blue)
    val lightness = (high + low) / 2f
    val range = high - low
    if (range == 0f) return Triple(0f, 0f, lightness)
    val sector = when (high) {
        red -> (green - blue) / range
        green -> (blue - red) / range + 2f
        else -> (red - green) / range + 4f
    }
    return Triple((sector * 60f + 360f) % 360f, range / (1f - abs(2f * lightness - 1f)), lightness)
}

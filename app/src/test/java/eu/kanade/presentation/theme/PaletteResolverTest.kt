package eu.kanade.presentation.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import eu.kanade.domain.ui.model.DesignStyle
import eu.kanade.domain.ui.model.ModernThemePreset
import eu.kanade.presentation.theme.colorscheme.MonetCompatColorScheme
import eu.kanade.presentation.theme.colorscheme.MonochromeColorScheme
import eu.kanade.presentation.theme.palette.CustomPalette
import eu.kanade.presentation.theme.palette.EffectLevel
import eu.kanade.presentation.theme.palette.Intensity
import eu.kanade.presentation.theme.palette.PaletteColors
import eu.kanade.presentation.theme.palette.PalettePreset
import eu.kanade.presentation.theme.palette.PaletteSource
import eu.kanade.presentation.theme.palette.Seeds
import eu.kanade.presentation.theme.palette.resolvePalette
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PaletteResolverTest {

    @Test
    fun `saved visual source and accent drive scheme and effects without changing artwork`() {
        val accent = "#DD1122"
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            val dynamic = MonetCompatColorScheme.generateColorSchemeFromSeed(Color(0xFF228844), dark)
            for (preset in PalettePreset.entries) {
                for (source in PaletteSource.entries) {
                    val selection =
                        requireNotNull(PaletteSelection.read(DesignStyle.MODERN, preset.id, source.id, accent))
                    assertEquals(preset.name, selection.preset.artworkPreset.name)
                    val expected =
                        modern(preset, source, dark, amoled, custom = CustomPalette(accent), expressive = dynamic)
                    val actual = selection.resolve(dark, amoled, dynamic)
                    assertEquals(expected.scheme.primary, actual.scheme.primary)
                    assertEquals(expected.scheme.surface, actual.scheme.surface)
                    assertEquals(expected.effects, actual.effects)
                    val fx = requireNotNull(actual.effects)
                    val visual = fx.asVisualPalette(actual.scheme)
                    assertEquals(fx.onButton, visual.accentGradientContentColor)
                    assertEquals(expected.scheme.componentColors().primary, visual.componentScheme?.primary)
                    assertEquals(fx.glow, visual.glow)
                    assertTrue(visual.isModern)
                    if (source == PaletteSource.EXPRESSIVE) {
                        val fallback = selection.copy(source = PaletteSource.MATCH_THEME)
                        assertEquals(
                            fallback.resolve(dark, amoled, null).effects,
                            selection.resolve(dark, amoled, null).effects,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `old Classic Modern and unknown selections never opt into color replacement`() {
        assertNull(PaletteSelection.read(DesignStyle.CLASSIC, "modern.emerald", "palette.sky", "#123456"))
        for (id in ModernThemePreset.entries.map { it.name } + listOf("previous", "unknown", "")) {
            assertNull(PaletteSelection.read(DesignStyle.MODERN, id, "palette.sky", "#123456"))
        }
        val custom = requireNotNull(PaletteSelection.read(DesignStyle.MODERN, "modern.custom", "future", "#DD1122"))
        assertEquals(PaletteSource.MATCH_THEME, custom.source)
        assertEquals(Color(0xFFDD1122), custom.resolve(true, false, null).scheme.primary)
    }

    private fun modern(
        preset: PalettePreset = PalettePreset.VIOLET,
        source: PaletteSource = PaletteSource.MATCH_THEME,
        dark: Boolean = false,
        amoled: Boolean = false,
        level: EffectLevel = EffectLevel.BALANCED,
        custom: CustomPalette = CustomPalette(),
        expressive: ColorScheme? = null,
    ) = resolvePalette(DesignStyle.MODERN, preset, source, dark, amoled, level, custom, expressive) {
        error("Unexpected lookup of an existing theme")
    }

    @Test
    fun `new identifiers round trip without taking over existing or unknown choices`() {
        val ids = PalettePreset.entries.map { it.id } + PaletteSource.entries.map { it.id }
        assertEquals(25, ids.toSet().size)
        PalettePreset.entries.forEach { assertEquals(it, PalettePreset.fromId(it.id)) }
        PaletteSource.entries.forEach { assertEquals(it, PaletteSource.fromId(it.id)) }
        assertEquals(PaletteSource.MONOCHROME, PaletteSource.fromId("palette.monochrome"))
        val existing = MonochromeColorScheme.lightScheme
        val keys = ModernThemePreset.entries.map { it.name } +
            listOf("MONOCHROME", "DARK_BLUE", "HOT_PINK", "BLUE", "unknown", null)
        for (id in keys) {
            val preset = PalettePreset.fromId(id)
            assertNull(preset)
            assertEquals(PaletteSource.MATCH_THEME, PaletteSource.fromId(id))
            val result = resolvePalette(DesignStyle.MODERN, preset, PaletteSource.SKY, false, false) { existing }
            assertSame(existing, result.scheme)
            assertNull(result.effects)
        }
        val classic =
            resolvePalette(DesignStyle.CLASSIC, PalettePreset.CYAN, PaletteSource.SKY, false, false) { existing }
        assertSame(existing, classic.scheme)
        assertNull(classic.effects)
    }

    @Test
    fun `match theme uses the six approved seed triples and ignores amoled in light mode`() {
        val expected = mapOf(
            PalettePreset.LALAPO to Seeds(0x5B6CFF, 0x20C9E8, 0xFF5CC8),
            PalettePreset.SAKURA to Seeds(0xE85D9E, 0xF58AAB, 0xFFB38A),
            PalettePreset.VIOLET to Seeds(0x7C5CFF, 0xA56EFF, 0xD994FF),
            PalettePreset.CYAN to Seeds(0x16AFC4, 0x35CFE2, 0x42A5FF),
            PalettePreset.EMERALD to Seeds(0x2FA97D, 0x39C7A0, 0x72E6BB),
            PalettePreset.AMBER to Seeds(0xC47B1C, 0xE9A62A, 0xFFCC59),
        )
        for ((preset, seeds) in expected) {
            val scheme = modern(preset, dark = true).scheme
            assertEquals(seeds, Seeds(scheme.primary, scheme.secondary, scheme.tertiary))
            assertEquals(modern(preset).effects, modern(preset, amoled = true).effects)
        }
    }

    @Test
    fun `independent colors override image and manual seeds and unavailable Expressive falls back`() {
        val red = CustomPalette("#DD1122")
        val image = red.copy(image = Seeds(0xFEFEFE, 0x008833, 0x000000))
        val preset = PalettePreset.CUSTOM
        val manual = modern(preset, dark = true, custom = red)
        assertEquals(Color(0xFFDD1122), manual.scheme.primary)
        assertEquals(manual.effects, modern(preset, dark = true, custom = image.copy(sync = false)).effects)
        assertEquals(manual.effects, modern(preset, PaletteSource.EXPRESSIVE, true, custom = red).effects)
        assertEquals(modern().effects, modern(custom = image).effects)
        assertEquals(
            modern(source = PaletteSource.SKY).effects,
            modern(preset, PaletteSource.SKY, custom = image).effects,
        )
        val results = Intensity.entries.map {
            modern(preset, dark = true, custom = image.copy(intensity = it)).also { colors ->
                checkContrast(colors, it.name)
                val primary = colors.scheme.primary
                assertEquals(primary.red, primary.blue)
                assertEquals(primary.green, primary.blue)
            }.scheme.primary
        }
        assertEquals(3, results.distinct().size)
        assertEquals(modern(preset).effects, modern(preset, custom = CustomPalette("invalid")).effects)
    }

    @Test
    fun `red and emerald recolor controls fixed roles and effects`() {
        val eclipse = modern(source = PaletteSource.BLOOD_ECLIPSE, dark = true)
        val emerald = modern(PalettePreset.EMERALD, dark = true)
        assertEquals(Color(0xFFFF5363), eclipse.scheme.primary)
        assertEquals(Color(0xFFFFB36B), eclipse.scheme.error)
        assertEquals(Color(0xFF2FA97D), emerald.scheme.primary)
        assertEquals(Color(0xFF39C7A0), emerald.scheme.secondary)
        assertEquals(Color(0xFF72E6BB), emerald.scheme.tertiary)
        for (colors in listOf(eclipse, emerald)) {
            val fx = requireNotNull(colors.effects)
            val scheme = colors.scheme
            assertEquals(scheme.primary, fx.button)
            assertEquals(scheme.primaryContainer, fx.selectedSurface)
            assertEquals(scheme.secondaryContainer, fx.chip)
            assertEquals(scheme.outline, fx.border)
            assertEquals(scheme.primary, scheme.surfaceTint)
            for (color in listOf(scheme.primaryFixed, scheme.tertiaryContainer, fx.glow, fx.activeGradientStart)) {
                if (colors === eclipse) {
                    assertTrue(color.red > color.blue && color.red > color.green)
                } else {
                    assertTrue(color.green > color.red && color.green > color.blue)
                }
            }
        }
        val shana = modern(source = PaletteSource.SHANA, dark = true).scheme
        assertEquals(Color(0xFFFA1E4E), shana.primary)
        assertNotEquals(Color.White, shana.onPrimary)
    }

    @Test
    fun `precise stops round only once`() {
        val mono = modern(source = PaletteSource.MONOCHROME).effects!!
        val red = modern(source = PaletteSource.BLOOD_ECLIPSE, level = EffectLevel.FULL).effects!!
        val ocean = modern(source = PaletteSource.OCEAN_TRENCH, dark = true, level = EffectLevel.FULL).effects!!
        assertEquals(Color(0xFFDADADA), mono.surfaceGradientEnd)
        assertEquals(Color(0xFFD78B8A), red.iconGradientStart)
        assertEquals(Color(0xFFE2B5B5), red.iconGradientEnd)
        assertEquals(Color(0xFF80C9DB), ocean.accentGradientMiddle)
    }

    @Test
    fun `all presets and sources resolve in every mode and effect level`() {
        for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
            val dynamic = MonetCompatColorScheme.generateColorSchemeFromSeed(Color(0xFF187259), dark)
            for (source in PaletteSource.entries) {
                for (level in EffectLevel.entries) {
                    val reference =
                        modern(source = source, dark = dark, amoled = amoled, level = level, expressive = dynamic)
                    for (preset in PalettePreset.entries) {
                        val colors = modern(preset, source, dark, amoled, level, expressive = dynamic)
                        val label = "$preset $source dark=$dark amoled=$amoled $level"
                        val fx = requireNotNull(colors.effects)
                        assertEquals(level, fx.effectLevel)
                        if (source != PaletteSource.MATCH_THEME) assertEquals(reference.effects, fx, label)
                        if (source == PaletteSource.EXPRESSIVE) assertEquals(dynamic.primary, colors.scheme.primary)
                        if (source == PaletteSource.MONOCHROME) {
                            with(fx) {
                                listOf(
                                    button, chip, selectedSurface, border, glow, borderHighlight, iconGradientStart,
                                    iconGradientEnd, accentGradientMiddle, activeGradientEnd, surfaceGradientEnd,
                                ).forEach {
                                    assertEquals(it.red, it.green, label)
                                    assertEquals(it.red, it.blue, label)
                                }
                            }
                        }
                        if (amoled) {
                            with(colors.scheme) {
                                listOf(
                                    background, surface, surfaceDim, surfaceContainerLowest, surfaceContainerLow,
                                    surfaceContainer, fx.backgroundGradientStart, fx.backgroundGradientMiddle,
                                    fx.backgroundGradientEnd,
                                ).forEach { assertEquals(Color.Black, it, label) }
                                assertEquals(Color(0xFF080808), surfaceContainerHigh)
                                assertEquals(Color(0xFF101010), surfaceContainerHighest)
                                assertEquals(Color(0xFF181818), surfaceBright)
                            }
                        }
                        checkContrast(colors, label)
                    }
                }
            }
        }
    }

    private fun checkContrast(colors: PaletteColors, label: String) = with(colors.scheme) {
        val fx = requireNotNull(colors.effects)
        fun checkPair(ink: Color, fill: Color, minimum: Float = 4.5f) {
            assertEquals(1f, ink.alpha)
            assertEquals(1f, fill.alpha)
            val a = ink.luminance()
            val b = fill.luminance()
            val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            assertTrue(ratio >= minimum) { "$label: $ink on $fill = $ratio, expected $minimum" }
        }
        checkPair(onPrimary, primary)
        checkPair(onSecondary, secondary)
        checkPair(onTertiary, tertiary)
        checkPair(onPrimaryContainer, primaryContainer)
        checkPair(onSecondaryContainer, secondaryContainer)
        checkPair(onTertiaryContainer, tertiaryContainer)
        checkPair(onSurfaceVariant, surfaceVariant)
        checkPair(onError, error)
        checkPair(onErrorContainer, errorContainer)
        checkPair(inverseOnSurface, inverseSurface)
        checkPair(inversePrimary, inverseSurface, 3f)
        checkPair(outline, surface, 3f)
        fun fixed(light: Color, dim: Color, ink: Color, variant: Color) {
            for (fill in listOf(light, dim)) {
                checkPair(ink, fill)
                checkPair(variant, fill)
            }
        }
        fixed(primaryFixed, primaryFixedDim, onPrimaryFixed, onPrimaryFixedVariant)
        fixed(secondaryFixed, secondaryFixedDim, onSecondaryFixed, onSecondaryFixedVariant)
        fixed(tertiaryFixed, tertiaryFixedDim, onTertiaryFixed, onTertiaryFixedVariant)
        with(fx) {
            listOf(background, backgroundGradientStart, backgroundGradientMiddle, backgroundGradientEnd).forEach {
                checkPair(onBackground, it)
                checkPair(controlBorderOn(it), it, 3f)
            }
            listOf(
                surface, surfaceDim, surfaceBright, surfaceContainerLowest, surfaceContainerLow, surfaceContainer,
                surfaceContainerHigh, surfaceContainerHighest, surfaceGradientStart, surfaceGradientMiddle,
                surfaceGradientEnd,
            ).forEach {
                checkPair(onSurface, it)
                checkPair(controlBorderOn(it), it, 3f)
            }
            checkPair(onIconGradient, iconGradientStart)
            checkPair(onIconGradient, iconGradientEnd)
            listOf(
                button,
                accentGradientStart,
                accentGradientMiddle,
                accentGradientEnd,
                activeGradientStart,
                activeGradientEnd,
            ).forEach { checkPair(onButton, it) }
        }
    }
}
